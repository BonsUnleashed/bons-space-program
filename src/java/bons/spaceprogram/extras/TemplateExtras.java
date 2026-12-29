package bons.spaceprogram.extras;

import bons.spaceprogram.BonsSpaceProgram;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.Logger;

/**
 * Template extras: what this mod adds to or changes in a structure template of ANOTHER mod, applied when that template
 * is placed, so no copy of the template is shipped (data/bons_space_program/template_extras/*.json).
 *
 * <pre>
 * { "template": "ad_astra:dungeon/moon/chest_room",        the jigsaw template this applies to
 *   "if_mod": "ad_astra_more_structures",                  optional: the whole file is ignored while that mod is absent
 *   "entities": [{"id": "minecraft:shulker", "pos": [9.5, 2.0, 3.5], "nbt": "{Color:16b,...}"}],
 *   "block_entities": [{"pos": [5, 2, 1], "nbt": "{front_text:{...}}"}],   merged over the placed block entity
 *   "placed_entities": [{"type": "minecraft:blaze", "persistent": true},
 *                       {"type": "minecraft:iron_golem", "replace": "legendary_monsters:frostbitten_golem", "if_mod": "legendary_monsters"}],
 *   "attachments": [{"template": "bons_space_program:beacon/moon_dungeon_mast", "offset": [0, 10, 0]}],
 *   "ignore_waterlogging": true }                          optional (2.6.16): see below
 * </pre>
 * <p>2.6.16 (structures sweep 2): "ignore_waterlogging" places the template with StructurePlaceSettings.keepLiquids off
 * (SinglePoolElementMixin, at the end of SinglePoolElement.getSettings), the 1.20.1 equivalent of 1.21's pool-element
 * liquid_settings "ignore_waterlogging". With keepLiquids on (vanilla), every waterloggable block whose cell held water
 * when the piece was placed comes out waterlogged whatever the template saved, and acts as a water source: the Bons of
 * the Third Kind labs, placed inside an aquifer, flooded from their own slabs, chains and lanterns (rig 2026-11-19: one
 * Impact Receiving lab 932 water cells from 6 slabs). Off, every block keeps its saved state: a block saved waterlogged
 * stays wet, one saved dry stays dry (flowing water never waterlogs a block). Entries may carry only this flag.
 * Positions are template-relative, exactly as inside the template file; they are rotated the way the piece was rotated.
 * Jigsaw pieces are placed one chunk at a time, so every addition is applied by the pass whose chunk holds it, and the
 * placed-entity rules see each template entity once, when the template hands it to the world (the WorldGenRegion hook).
 * Added entities follow vanilla's own template-entity placement (same transform, same yaw arithmetic).
 *
 * <p>2.1.0 (DATA-08): "if_mod" also works on each "entities" entry, and an entry whose entity belongs to a mod that is not
 * installed (its id's namespace) is left out at load the same way, so a pack without that mod gets the template as its
 * own mod made it, with no warning at every placement. A replacement whose entity is not registered keeps the template's
 * own entity (the registry answers a pig for an unknown id, never null). Warnings about one template and id are logged
 * once.
 */
public final class TemplateExtras {
    private static final Logger LOG = BonsSpaceProgram.LOG;
    private static volatile Map<ResourceLocation, Entry> ENTRIES = Map.of();
    private static final ThreadLocal<Entry> CURRENT = new ThreadLocal<>();

    record EntityAdd(ResourceLocation id, Vec3 pos, CompoundTag nbt) {}
    /** 2.6.12 (L3-08): block = the block the patch was written for (optional "block" in the data); kind = see expected(). */
    record BlockEntityPatch(BlockPos pos, CompoundTag nbt, ResourceLocation block, String kind) {}
    record PlacedRule(ResourceLocation type, boolean persistent, ResourceLocation replace) {}
    record Attachment(ResourceLocation template, BlockPos offset) {}
    record Entry(ResourceLocation template, List<EntityAdd> entities, List<BlockEntityPatch> blockEntities,
                 List<PlacedRule> rules, List<Attachment> attachments, boolean ignoreWaterlogging) {}

    private TemplateExtras() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new Loader()));
    }

    public static int count() {
        return ENTRIES.size();
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new Gson(), "template_extras");
        }

        @Override
        protected void m_5787_(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, Entry> map = new HashMap<>();
            int skipped = 0;
            for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
                try {
                    Entry entry = parse(file.getValue().getAsJsonObject());
                    if (entry == null) {
                        skipped++;
                        continue;
                    }
                    if (map.put(entry.template(), entry) != null) {
                        LOG.warn("Bons Space Program [extras]: {} defines extras for {} twice; the last one wins", file.getKey(), entry.template());
                    }
                } catch (RuntimeException | CommandSyntaxException ex) {
                    LOG.error("Bons Space Program [extras]: {} is not readable: {}", file.getKey(), ex.toString());
                }
            }
            ENTRIES = Map.copyOf(map);
            LOG.info("Bons Space Program [extras]: extras for {} templates ({} files skipped: their mod is absent)", map.size(), skipped);
        }
    }

    private static JsonArray array(JsonObject o, String key) {
        return o.has(key) ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static boolean loaded(JsonObject o) {
        return !o.has("if_mod") || ModList.get().isLoaded(o.get("if_mod").getAsString());
    }

    /** The mod an entity id belongs to is installed (its namespace; minecraft and this mod always are). */
    private static boolean present(ResourceLocation id) {
        String ns = id.m_135827_();
        return "minecraft".equals(ns) || BonsSpaceProgram.MOD_ID.equals(ns) || ModList.get().isLoaded(ns);
    }

    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** One warning per template and subject, not one per placement (pieces are placed chunk by chunk, many times). */
    private static void warnOnce(String key, String message, Object... args) {
        if (WARNED.add(key)) {
            LOG.warn(message, args);
        }
    }

    static Entry parse(JsonObject o) throws CommandSyntaxException {
        if (!loaded(o)) {
            return null;
        }
        ResourceLocation template = new ResourceLocation(o.get("template").getAsString());
        List<EntityAdd> entities = new ArrayList<>();
        for (JsonElement el : array(o, "entities")) {
            JsonObject x = el.getAsJsonObject();
            ResourceLocation id = new ResourceLocation(x.get("id").getAsString());
            if (!loaded(x) || !present(id)) {
                LOG.debug("Bons Space Program [extras]: {} adds no {} (its mod is not installed)", template, id);
                continue;
            }
            JsonArray p = x.getAsJsonArray("pos");
            CompoundTag nbt = x.has("nbt") ? TagParser.m_129359_(x.get("nbt").getAsString()) : new CompoundTag();
            entities.add(new EntityAdd(id, new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()), nbt));
        }
        List<BlockEntityPatch> blockEntities = new ArrayList<>();
        for (JsonElement el : array(o, "block_entities")) {
            JsonObject x = el.getAsJsonObject();
            JsonArray p = x.getAsJsonArray("pos");
            CompoundTag nbt = TagParser.m_129359_(x.get("nbt").getAsString());
            blockEntities.add(new BlockEntityPatch(new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt()), nbt,
                    x.has("block") ? new ResourceLocation(x.get("block").getAsString()) : null, expected(nbt)));
        }
        List<PlacedRule> rules = new ArrayList<>();
        for (JsonElement el : array(o, "placed_entities")) {
            JsonObject x = el.getAsJsonObject();
            if (!loaded(x)) {
                continue;
            }
            rules.add(new PlacedRule(new ResourceLocation(x.get("type").getAsString()),
                    x.has("persistent") && x.get("persistent").getAsBoolean(),
                    x.has("replace") ? new ResourceLocation(x.get("replace").getAsString()) : null));
        }
        List<Attachment> attachments = new ArrayList<>();
        for (JsonElement el : array(o, "attachments")) {
            JsonObject x = el.getAsJsonObject();
            JsonArray p = x.getAsJsonArray("offset");
            attachments.add(new Attachment(new ResourceLocation(x.get("template").getAsString()),
                    new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt())));
        }
        boolean ignoreWaterlogging = o.has("ignore_waterlogging") && o.get("ignore_waterlogging").getAsBoolean();
        return new Entry(template, List.copyOf(entities), List.copyOf(blockEntities), List.copyOf(rules), List.copyOf(attachments),
                ignoreWaterlogging);
    }

    /** 2.6.16: true when this template's extras ask for placement without waterlogging (null template = false). */
    public static boolean ignoresWaterlogging(ResourceLocation template) {
        if (template == null) {
            return false;
        }
        Entry entry = ENTRIES.get(template);
        return entry != null && entry.ignoreWaterlogging();
    }

    /** Called when a jigsaw element starts placing its template (null = no template id, nothing to do). */
    public static void begin(ResourceLocation template) {
        CURRENT.set(template == null ? null : ENTRIES.get(template));
    }

    /** Called when the element's placement returned; applies the extras of the chunk pass that just ran. */
    public static void end(boolean placed, StructureTemplateManager manager, WorldGenLevel level, BlockPos pos, Rotation rotation,
                           BoundingBox box, RandomSource random) {
        Entry entry = CURRENT.get();
        CURRENT.remove();
        if (entry == null || !placed) {
            return;
        }
        try {
            apply(entry, manager, level, pos, rotation, box, random);
        } catch (RuntimeException ex) {
            LOG.error("Bons Space Program [extras]: {} at {}: {}", entry.template(), pos, ex.toString());
        }
    }

    /**
     * 2.6.12 (space sweep 6 L3-08): the kind of block entity a patch was written for, from its keys (the data files name no
     * block): sign texts need a sign, spawner data a spawner, a loot table or items a container; null = any.
     */
    static String expected(CompoundTag nbt) {
        if (nbt.m_128441_("front_text") || nbt.m_128441_("back_text")) {
            return "sign";
        }
        if (nbt.m_128441_("SpawnData") || nbt.m_128441_("SpawnPotentials")) {
            return "spawner";
        }
        if (nbt.m_128441_("LootTable") || nbt.m_128441_("Items")) {
            return "container";
        }
        return null;
    }

    /** L3-08: the placed block (entity) is the one the patch was written for. */
    private static boolean fits(BlockEntityPatch patch, BlockEntity be, WorldGenLevel level, BlockPos at) {
        if (patch.block() != null && !patch.block().equals(ForgeRegistries.BLOCKS.getKey(level.m_8055_(at).m_60734_()))) {
            return false;
        }
        if (patch.kind() == null) {
            return true;
        }
        return switch (patch.kind()) {
            case "sign" -> be instanceof net.minecraft.world.level.block.entity.SignBlockEntity;
            case "spawner" -> be instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity;
            case "container" -> be instanceof net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
            default -> true;
        };
    }

    private static BlockPos world(BlockPos relative, Rotation rotation, BlockPos origin) {
        return StructureTemplate.m_74593_(relative, Mirror.NONE, rotation, BlockPos.f_121853_)
                .m_7918_(origin.m_123341_(), origin.m_123342_(), origin.m_123343_());
    }

    private static void apply(Entry entry, StructureTemplateManager manager, WorldGenLevel level, BlockPos pos, Rotation rotation,
                              BoundingBox box, RandomSource random) {
        for (BlockEntityPatch patch : entry.blockEntities()) {
            BlockPos at = world(patch.pos(), rotation, pos);
            if (!box.m_71051_(at)) {
                continue;
            }
            BlockEntity be = level.m_7702_(at);
            if (be == null) {
                // 2.6.7: Distant Horizons' own world generation (its WorldGenRegion, on DH-World Gen threads) keeps no
                // block entities: it builds LODs from the blocks and drops the chunk, so there is nothing to patch there
                // (10-20 warnings per Moon visit in the owner's 2026-10-30 logs). Anywhere else: logged once per offset.
                if (!level.getClass().getName().startsWith("com.seibel.distanthorizons.")) {
                    warnOnce(entry.template() + " be " + patch.pos(), "Bons Space Program [extras]: {} has no block entity at {} "
                            + "(template offset {}; logged once)", entry.template(), at, patch.pos());
                }
                continue;
            }
            // 2.6.12 (space sweep 6 L3-08): extras match their template by id and a fixed offset; a changed template of the
            // other mod may hold something else there, which gets no patch (2.6.11 merged sign or spawner data into it)
            if (!fits(patch, be, level, at)) {
                warnOnce(entry.template() + " fit " + patch.pos(), "Bons Space Program [extras]: {} holds {} at template offset {}, not the {} "
                        + "this patch was written for (the template changed?); left as it is (logged once)", entry.template(),
                        ForgeRegistries.BLOCKS.getKey(level.m_8055_(at).m_60734_()), patch.pos(),
                        patch.block() != null ? patch.block() : patch.kind());
                continue;
            }
            CompoundTag tag = be.m_187482_();
            tag.m_128391_(patch.nbt());
            be.m_142466_(tag);
            be.m_6596_();
        }
        for (EntityAdd add : entry.entities()) {
            Vec3 at = StructureTemplate.m_74578_(add.pos(), Mirror.NONE, rotation, BlockPos.f_121853_)
                    .m_82520_(pos.m_123341_(), pos.m_123342_(), pos.m_123343_());
            if (!box.m_260866_(Mth.m_14107_(at.f_82479_), Mth.m_14107_(at.f_82480_), Mth.m_14107_(at.f_82481_))) {
                continue;
            }
            // 2.6.12 (L3-08): an added entity goes only where the template still has room for it (a changed template would
            // put it inside a wall)
            BlockPos cell = new BlockPos(Mth.m_14107_(at.f_82479_), Mth.m_14107_(at.f_82480_), Mth.m_14107_(at.f_82481_));
            if (!level.m_8055_(cell).m_60812_(level, cell).m_83281_()) {
                warnOnce(entry.template() + " room " + add.id() + " " + add.pos(), "Bons Space Program [extras]: {} has no room for {} at "
                        + "template position {} (a solid block there: the template changed?); not added (logged once)", entry.template(),
                        add.id(), add.pos());
                continue;
            }
            CompoundTag tag = add.nbt().m_6426_();
            tag.m_128359_("id", add.id().toString());
            Entity entity = EntityType.m_20645_(tag, level.m_6018_(), e -> e);
            if (entity == null) {
                warnOnce(entry.template() + " " + add.id(), "Bons Space Program [extras]: {} cannot create {} (logged once)", entry.template(),
                        add.id());
                continue;
            }
            // vanilla StructureTemplate.placeEntities, so the entity faces as it would inside the template
            float yaw = entity.m_6961_(Mirror.NONE);
            yaw += entity.m_146908_() - entity.m_7890_(rotation);
            entity.m_19890_(at.f_82479_, at.f_82480_, at.f_82481_, yaw, entity.m_146909_());
            level.m_47205_(entity);
        }
        for (Attachment attachment : entry.attachments()) {
            StructureTemplate template = manager.m_230359_(attachment.template());
            BlockPos at = world(attachment.offset(), rotation, pos);
            StructurePlaceSettings settings = new StructurePlaceSettings().m_74379_(rotation).m_74377_(Mirror.NONE)
                    .m_74381_(box).m_74402_(true);
            template.m_230328_(level, at, at, settings, random, 18);
        }
    }

    /**
     * A template entity about to enter the world while one of our entries is active: made persistent or replaced as the
     * entry's placed-entity rules say. Returns the entity to add (the same one, or its replacement).
     */
    public static Entity onTemplateEntity(Entity entity, WorldGenLevel level) {
        Entry entry = CURRENT.get();
        if (entry == null || entry.rules().isEmpty()) {
            return entity;
        }
        ResourceLocation type = ForgeRegistries.ENTITY_TYPES.getKey(entity.m_6095_());
        for (PlacedRule rule : entry.rules()) {
            if (!rule.type().equals(type)) {
                continue;
            }
            Entity target = entity;
            if (rule.replace() != null) {
                // DATA-08: getValue answers the registry default (a pig) for an unknown id, never null
                EntityType<?> replacement = ForgeRegistries.ENTITY_TYPES.containsKey(rule.replace())
                        ? ForgeRegistries.ENTITY_TYPES.getValue(rule.replace()) : null;
                Entity created = replacement == null ? null : replacement.m_20615_(level.m_6018_());
                if (created == null) {
                    warnOnce(entry.template() + " " + type + " " + rule.replace(),
                            "Bons Space Program [extras]: {} cannot replace {} with {} (not registered; the template's own entity stays; logged once)",
                            entry.template(), type, rule.replace());
                } else {
                    created.m_19890_(entity.m_20185_(), entity.m_20186_(), entity.m_20189_(), entity.m_146908_(), entity.m_146909_());
                    // Keep the replacement's own drops. Mark only the actual Glacio keeper for its frost tell.
                    if (entity instanceof Mob original && "ad_astra_more_structures:entities/glacio_boss".equals(String.valueOf(original.m_5743_())))   // null: no loot table
                        created.m_20049_("bsp_glacio_post");
                    target = created;
                }
            }
            if ((rule.persistent() || target != entity) && target instanceof Mob mob) {
                mob.m_21530_();
            }
            return target;
        }
        return entity;
    }
}
