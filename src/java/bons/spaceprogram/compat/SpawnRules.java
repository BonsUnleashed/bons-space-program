package bons.spaceprogram.compat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 1.4.0 fauna wave, spawn placement (specs: projects/ad_astra_sweep_build_20261013/fauna/NOTES.md section 4).
 *
 * <p>L7 (4.1) Wildfire: Friends &amp; Foes registers no placement for friendsandfoes:wildfire (javap: its six spawn
 * restrictions are crab, glare, iceologer, mauler, moobloom, rascal), so Planet Life's Venus entry ran as NO_RESTRICTIONS
 * and the one natural Wildfire of the census appeared in mid-air over the acid sea. Here it gets ON_GROUND with Monster's
 * any-light rule (REPLACE: no entry exists and nothing registers one later), and a NATURAL spawn must also be in
 * wildfire_natural_dimensions, the cooldown after the last natural Wildfire of that world must be over (NaturalSpawner
 * tries every chunk near a player every tick, a weight alone cannot make an elite rare) and no Wildfire may be near.
 *
 * <p>4.6 phantoms and 4.7 the light prefilter use Forge's SpawnPlacementCheck event (fired by
 * SpawnPlacements.checkSpawnRules right after the registered predicate, before NaturalSpawner builds the mob) and only
 * ever DENY, which is an AND with the registered rule. Not SpawnPlacementRegisterEvent: Forge fires it in
 * GameData.postRegisterEvents, before FMLCommonSetupEvent, where Ad Astra registers its placements with the vanilla
 * register (javap): an AND there finds no glacian ram entry (NPE), a REPLACE makes Ad Astra's own register throw
 * "Duplicate registration". The event also keeps both rules switchable at run time.
 *
 * <p>4.7 is exact, not a light test of its own: PathfinderMob.checkSpawnRules is getWalkTargetValue(blockPosition) >= 0
 * and NaturalSpawner calls it on the built mob at the same position (isValidPositionForMob -> Forge checkSpawnPosition).
 * Animal's value is "grass block below ? 10 : level.getPathfindingCostFromLightLevels(pos)", Monster's is "-cost" (javap,
 * tools/compat_javap_proofs.py checks both and that the listed mobs keep them). Testing that before the mob exists refuses exactly the mobs
 * that would have been refused after construction. The spec's Animal.isBrightEnoughToSpawn reads the raw sky light
 * without the time of day (getRawBrightness(pos, 0) > 8: true on any sky-lit block at midnight) and Monster's darkness
 * test is stricter than the walk target: the first would not stop the night-time ram waste, the second would also cut
 * blazes that spawn today.
 */
public final class SpawnRules {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    static final ResourceLocation WILDFIRE = new ResourceLocation("friendsandfoes", "wildfire");
    private static final Map<ResourceKey<Level>, Long> LAST_WILDFIRE = new ConcurrentHashMap<>();
    private static volatile EntityType<?> wildfire;
    private static volatile List<? extends String> prefilterSource;
    private static volatile Map<EntityType<?>, Rule> prefilter = Map.of();

    enum Rule { ANIMAL, MONSTER }

    private SpawnRules() {
    }

    // ---- 4.1 Wildfire

    static void registerPlacements(SpawnPlacementRegisterEvent event) {
        if (!ForgeRegistries.ENTITY_TYPES.containsKey(WILDFIRE)) {
            return;   // Friends & Foes not installed
        }
        // Forge fires this event in LOAD_REGISTRIES, before its CONFIG_LOAD state reads common configs (rig 2026-10-13:
        // "not loaded"), so the switch is read from the file itself; the elite limits follow the loaded config later
        boolean loaded = bons.spaceprogram.SpaceProgramConfig.COMMON.isLoaded();
        String source = loaded ? "config" : "config file";
        boolean on = loaded ? CompatConfig.wildfireSpawnRules() : startupSwitch("wildfire_spawn_rules", true);
        if (!on) {
            LOG.info("Bons Space Program [compat]: Wildfire spawn rules off (wildfire_spawn_rules = false in the {})", source);
            return;
        }
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(WILDFIRE);
        register(event, type);
        wildfire = type;
        LOG.info("Bons Space Program [compat]: friendsandfoes:wildfire spawns ON_GROUND; natural Wildfires are elites (switch read from the {})", source);
    }

    /**
     * A boolean of config/bons_space_program-common.toml read directly (default when the file or key is absent). Matches
     * the key on any line, so it must stay unique across the file's sections (it is: [compat] wildfire_spawn_rules).
     */
    static boolean startupSwitch(String key, boolean fallback) {
        Path file = FMLPaths.CONFIGDIR.get().resolve(bons.spaceprogram.BonsSpaceProgram.MOD_ID + "-common.toml");
        if (!Files.isRegularFile(file)) {
            return fallback;
        }
        Pattern line = Pattern.compile("^\\s*" + Pattern.quote(key) + "\\s*=\\s*(true|false)\\b");
        try {
            for (String text : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                Matcher m = line.matcher(text);
                if (m.find()) {
                    return Boolean.parseBoolean(m.group(1));
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Bons Space Program [compat]: could not read {} ({}); {} = {}", file, e.toString(), key, fallback);
        }
        return fallback;
    }

    private static <T extends Entity> void register(SpawnPlacementRegisterEvent event, EntityType<T> type) {
        event.register(type, SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, SpawnRules::wildfireRule,
                SpawnPlacementRegisterEvent.Operation.REPLACE);
    }

    @SuppressWarnings("unchecked")
    static <T extends Entity> boolean wildfireRule(EntityType<T> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos,
                                                   RandomSource random) {
        if (!Monster.m_219019_((EntityType<? extends Monster>) type, level, reason, pos, random)) {
            return false;
        }
        if (reason != MobSpawnType.NATURAL || !CompatConfig.wildfireSpawnRules()) {
            return true;
        }
        ServerLevel sl = level.m_6018_();
        ResourceKey<Level> dim = sl.m_46472_();
        if (!CompatConfig.wildfireNaturalDimensions().contains(dim.m_135782_().toString())) {
            return false;
        }
        Long last = LAST_WILDFIRE.get(dim);
        if (last != null && sl.m_46467_() - last < CompatConfig.wildfireNaturalCooldown()) {
            return false;
        }
        int spacing = CompatConfig.wildfireNaturalSpacing();
        return spacing <= 0 || sl.m_142425_(type, new AABB(pos).m_82400_(spacing), Entity::m_6084_).isEmpty();
    }

    /** Last natural Wildfire per world (LOWEST: after every listener that could still cancel the spawn). */
    static void finalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        EntityType<?> w = wildfire;
        if (w == null || event.getEntity().m_6095_() != w || event.getSpawnType() != MobSpawnType.NATURAL || event.isSpawnCancelled()) {
            return;
        }
        ServerLevel level = event.getLevel().m_6018_();
        LAST_WILDFIRE.put(level.m_46472_(), level.m_46467_());
    }

    /** "dimension last=<game time>|never" for /spacefauna spawnrules. */
    static String wildfireState(ServerLevel level) {
        Long last = LAST_WILDFIRE.get(level.m_46472_());
        return "wildfire " + level.m_46472_().m_135782_() + " registered=" + (wildfire != null) + " last="
                + (last == null ? "never" : (level.m_46467_() - last) + "_ticks_ago");
    }

    // ---- 4.6 phantoms, 4.7 light prefilter

    static void placementCheck(MobSpawnEvent.SpawnPlacementCheck event) {
        if (!event.getDefaultResult()) {
            return;   // the registered rule refused already
        }
        EntityType<?> type = event.getEntityType();
        MobSpawnType reason = event.getSpawnType();
        // 2.6.2: the Moon's surface is lifeless (the owner 2026-10-28); under a roof of rock the caves keep their monsters
        if ((reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) && CompatConfig.moonSurfaceLifeless()
                && openMoonSky(event.getLevel(), event.getPos())) {
            event.setResult(Event.Result.DENY);
            return;
        }
        if (type == EntityType.f_20509_) {
            if (reason == MobSpawnType.NATURAL && CompatConfig.phantomDayRule() && phantomWouldBurn(event.getLevel(), event.getPos())) {
                event.setResult(Event.Result.DENY);
            }
            return;
        }
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) {
            return;
        }
        Rule rule = prefilter().get(type);
        // 2.6.18 (space sweep 7, lane herds): an animal that may spawn in any light on a planet (fauna/PlanetRules.ANY_LIGHT,
        // Glacio's day animals at night) is not refused for the light its position check no longer asks for
        if (rule != null && type.m_204039_(bons.spaceprogram.fauna.PlanetRules.ANY_LIGHT)
                && bons.spaceprogram.fauna.PlanetRules.onPlanet(event.getLevel())) {
            return;
        }
        if (rule != null && CompatConfig.spawnLightPrefilter() && !walkTargetOk(rule, event.getLevel(), event.getPos())) {
            event.setResult(Event.Result.DENY);
        }
    }

    static final ResourceLocation MOON = new ResourceLocation("cosmos", "earth_moon");

    /**
     * 2.6.2: a spot on Cosmic Horizons' Moon under the open sky: at or above the highest block of its column (the
     * WORLD_SURFACE heightmap). Not canSeeSky: with new chunks (CHUNK_GENERATION spawns) the sky light is not worked
     * out yet, and every surface spot would read as a cave.
     */
    static boolean openMoonSky(ServerLevelAccessor level, BlockPos pos) {
        return MOON.equals(level.m_6018_().m_46472_().m_135782_())
                && pos.m_123342_() >= level.m_6924_(Heightmap.Types.WORLD_SURFACE, pos.m_123341_(), pos.m_123343_());
    }

    /**
     * Spec 4.6, 1.4.1: a Cosmic Horizons world by day (isDay, the same test Phantom.isSunBurnTick starts with). 1.4.0
     * also required open sky at the spawn spot, as the spec wrote it; the gas-giant census (2026-10-13, Planet Life 1.2.1)
     * then counted 184-186 noon phantoms per 10 min on Jupiter and Saturn, spawned in the cloud decks' shade, 72 of them
     * burning as soon as they flew out. Night only, like the overworld's phantoms; storms that darken the day count as
     * night (isDay is false), as they do for the burning.
     */
    static boolean phantomWouldBurn(ServerLevelAccessor level, BlockPos pos) {
        ServerLevel sl = level.m_6018_();
        return "cosmos".equals(sl.m_46472_().m_135782_().m_135827_()) && sl.m_46461_();
    }

    /** PathfinderMob.checkSpawnRules for Animal / Monster without building the mob (see the class comment). */
    static boolean walkTargetOk(Rule rule, ServerLevelAccessor level, BlockPos pos) {
        if (rule == Rule.ANIMAL) {
            return level.m_8055_(pos.m_7495_()).m_60713_(Blocks.f_50440_) || level.m_220419_(pos) >= 0.0F;
        }
        return -level.m_220419_(pos) >= 0.0F;
    }

    /** Rebuilt only when the config list object changes; read from the server thread and chunk-generation workers. */
    static Map<EntityType<?>, Rule> prefilter() {
        List<? extends String> source = CompatConfig.spawnLightPrefilterEntities();
        if (source != prefilterSource) {
            Map<EntityType<?>, Rule> map = new IdentityHashMap<>();
            for (String entry : source) {
                int eq = entry.lastIndexOf('=');
                ResourceLocation id = eq > 0 ? ResourceLocation.m_135820_(entry.substring(0, eq)) : null;
                if (id != null && ForgeRegistries.ENTITY_TYPES.containsKey(id)) {
                    map.put(ForgeRegistries.ENTITY_TYPES.getValue(id), entry.endsWith("=animal") ? Rule.ANIMAL : Rule.MONSTER);
                }
            }
            prefilter = map;
            prefilterSource = source;
            LOG.info("Bons Space Program [compat]: spawn light prefilter for {} entity types", map.size());
        }
        return prefilter;
    }

    static void clear() {
        LAST_WILDFIRE.clear();
    }
}
