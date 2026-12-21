package bons.spaceprogram.darkearth;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/**
 * Dark Earth's life (A19, step 4): three species built with the creature kit (Lumehorn, the herd grazer; Gloamstalker,
 * the pack hunter; Grovewalker, the colossus), their sounds (vanilla sounds re-pitched in sounds.json), spawn eggs, and
 * the Grovewalker's world-generation feature. Registered with RegisterEvent from this class alone, so the mod's main
 * class is not touched. Lumehorns and Gloamstalkers spawn from the Dark Earth biomes' own spawner lists
 * (tools/s7_darkearth_terrain.py); Grovewalkers come from the feature (one in sight of the arrival, about one per
 * 2.5 km2 elsewhere) and never despawn.
 */
@Mod.EventBusSubscriber(modid = DarkEarth.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DarkEarthLife {
    public static EntityType<Lumehorn> LUMEHORN;
    public static EntityType<Gloamstalker> GLOAMSTALKER;
    public static EntityType<Grovewalker> GROVEWALKER;
    public static Item LUMEHORN_EGG;
    public static Item GLOAMSTALKER_EGG;
    public static Item GROVEWALKER_EGG;

    public static SoundEvent LUMEHORN_AMBIENT, LUMEHORN_HURT, LUMEHORN_DEATH, LUMEHORN_STEP;
    public static SoundEvent GLOAMSTALKER_AMBIENT, GLOAMSTALKER_HURT, GLOAMSTALKER_DEATH, GLOAMSTALKER_GROWL, GLOAMSTALKER_STEP;
    public static SoundEvent GROVEWALKER_AMBIENT, GROVEWALKER_HURT, GROVEWALKER_DEATH, GROVEWALKER_STEP;

    private DarkEarthLife() {
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(DarkEarth.ID, path);
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ENTITY_TYPES, helper -> {
            // EntityType.Builder.of(factory, category).sized(w, h).clientTrackingRange(chunks).build(id)
            LUMEHORN = EntityType.Builder.<Lumehorn>m_20704_(Lumehorn::new, MobCategory.CREATURE)
                    .m_20699_(0.9F, 1.4F).m_20702_(10).m_20712_(DarkEarth.ID + ":dark_earth_lumehorn");
            GLOAMSTALKER = EntityType.Builder.<Gloamstalker>m_20704_(Gloamstalker::new, MobCategory.CREATURE)
                    .m_20699_(0.8F, 1.0F).m_20702_(10).m_20712_(DarkEarth.ID + ":dark_earth_gloamstalker");
            // the colossus stands 22 blocks; its box covers the legs (players reach them, the canopy stops it less)
            GROVEWALKER = EntityType.Builder.<Grovewalker>m_20704_(Grovewalker::new, MobCategory.CREATURE)
                    .m_20699_(3.5F, 9.0F).m_20702_(16).m_20712_(DarkEarth.ID + ":dark_earth_grovewalker");
            helper.register(id("dark_earth_lumehorn"), LUMEHORN);
            helper.register(id("dark_earth_gloamstalker"), GLOAMSTALKER);
            helper.register(id("dark_earth_grovewalker"), GROVEWALKER);
        });
        event.register(ForgeRegistries.Keys.SOUND_EVENTS, helper -> {
            LUMEHORN_AMBIENT = sound(helper, "entity.dark_earth_lumehorn.ambient");
            LUMEHORN_HURT = sound(helper, "entity.dark_earth_lumehorn.hurt");
            LUMEHORN_DEATH = sound(helper, "entity.dark_earth_lumehorn.death");
            LUMEHORN_STEP = sound(helper, "entity.dark_earth_lumehorn.step");
            GLOAMSTALKER_AMBIENT = sound(helper, "entity.dark_earth_gloamstalker.ambient");
            GLOAMSTALKER_HURT = sound(helper, "entity.dark_earth_gloamstalker.hurt");
            GLOAMSTALKER_DEATH = sound(helper, "entity.dark_earth_gloamstalker.death");
            GLOAMSTALKER_GROWL = sound(helper, "entity.dark_earth_gloamstalker.growl");
            GLOAMSTALKER_STEP = sound(helper, "entity.dark_earth_gloamstalker.step");
            GROVEWALKER_AMBIENT = sound(helper, "entity.dark_earth_grovewalker.ambient");
            GROVEWALKER_HURT = sound(helper, "entity.dark_earth_grovewalker.hurt");
            GROVEWALKER_DEATH = sound(helper, "entity.dark_earth_grovewalker.death");
            GROVEWALKER_STEP = sound(helper, "entity.dark_earth_grovewalker.step");
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            LUMEHORN_EGG = new ForgeSpawnEggItem(() -> LUMEHORN, 0x2E4A52, 0x7FF5E8, new Item.Properties());
            GLOAMSTALKER_EGG = new ForgeSpawnEggItem(() -> GLOAMSTALKER, 0x231A2E, 0xC9A6FF, new Item.Properties());
            GROVEWALKER_EGG = new ForgeSpawnEggItem(() -> GROVEWALKER, 0x2F4A2C, 0xB57CFF, new Item.Properties());
            helper.register(id("dark_earth_lumehorn_spawn_egg"), LUMEHORN_EGG);
            helper.register(id("dark_earth_gloamstalker_spawn_egg"), GLOAMSTALKER_EGG);
            helper.register(id("dark_earth_grovewalker_spawn_egg"), GROVEWALKER_EGG);
        });
        event.register(ForgeRegistries.Keys.FEATURES, helper ->
                helper.register(id("dark_earth_grovewalker"), new GrovewalkerFeature()));
    }

    private static SoundEvent sound(net.minecraftforge.registries.RegisterEvent.RegisterHelper<SoundEvent> helper, String path) {
        SoundEvent event = SoundEvent.m_262824_(id(path));        // createVariableRangeEvent
        helper.register(id(path), event);
        return event;
    }

    @SubscribeEvent
    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(LUMEHORN, Lumehorn.attributes().m_22265_());
        event.put(GLOAMSTALKER, Gloamstalker.attributes().m_22265_());
        event.put(GROVEWALKER, Grovewalker.attributes().m_22265_());
    }

    /** Lumehorns and Gloamstalkers stand on the Dark Earth ground blocks (the dirt tag: grass, podzol, moss, rooted and
     *  coarse dirt, mud), with no light rule: the world is dusk all day. The Grovewalker has no natural spawn (feature). */
    @SubscribeEvent
    public static void placements(SpawnPlacementRegisterEvent event) {
        SpawnPlacementRegisterEvent.Operation replace = SpawnPlacementRegisterEvent.Operation.REPLACE;
        event.register(LUMEHORN, SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, DarkEarthLife::onGround, replace);
        event.register(GLOAMSTALKER, SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, DarkEarthLife::onGround, replace);
    }

    static <T extends Entity> boolean onGround(EntityType<T> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason == MobSpawnType.SPAWNER) {
            return true;
        }
        return level.m_8055_(pos.m_7495_()).m_204336_(BlockTags.f_144274_);   // getBlockState(below).is(DIRT)
    }

    /** Spawn eggs in vanilla's Spawn Eggs tab. */
    @SubscribeEvent
    public static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        ResourceKey<CreativeModeTab> tab = event.getTabKey();
        if (tab == CreativeModeTabs.f_256731_) {                // SPAWN_EGGS
            event.m_246326_(LUMEHORN_EGG);
            event.m_246326_(GLOAMSTALKER_EGG);
            event.m_246326_(GROVEWALKER_EGG);
        }
    }
}
