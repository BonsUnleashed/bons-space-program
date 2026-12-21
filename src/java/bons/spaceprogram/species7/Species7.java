package bons.spaceprogram.species7;

import bons.spaceprogram.BonsSpaceProgram;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 2.6.18 (space sweep 7, lane models): new animals for the empty places (A13) and life on the horizon (A11 f).
 * <ul>
 *   <li>{@link RustKrill} (A13 a): Mars' brine sea, one entity = one school drawn as a cloud, WATER_AMBIENT (its own
 *       budget, outside the 20 creature places);</li>
 *   <li>{@link SporeDrift} (A13 b): the upper air of Mars' aeronos cathedrals, a dedicated swarm model with spore
 *       textures, AMBIENT (its own budget);</li>
 *   <li>{@link SkyLeviathan} (A13 c): Saturn and Neptune, one per 256 x 256 blocks kept by {@link LeviathanGrid}, MISC
 *       (no cap, no natural spawning), passive;</li>
 *   <li>{@link AcidSkimmer} (A13 d): Venus' acid sea, standing on Cosmic Horizons' sulphuric acid as a strider stands on
 *       lava, in threes;</li>
 *   <li>{@link HorizonRoster} (A11 f): the server tells each player which of its living world's species live in the land
 *       200-800 blocks around, the client draws them as cut-outs (species7.client.HorizonLife).</li>
 * </ul>
 * One line in BonsSpaceProgram calls {@link #init}; every registry, listener and config of this package starts here.
 */
public final class Species7 {
    public static final String ID = BonsSpaceProgram.MOD_ID;
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);

    // EntityType.Builder.of(factory, category).sized(w, h).clientTrackingRange(chunks).updateInterval(ticks).build(id)
    public static final RegistryObject<EntityType<RustKrill>> RUST_KRILL = ENTITIES.register("rust_krill",
            () -> EntityType.Builder.<RustKrill>m_20704_(RustKrill::new, MobCategory.WATER_AMBIENT).m_20699_(1.6F, 0.8F)
                    .m_20702_(6).m_20712_(ID + ":rust_krill"));
    public static final RegistryObject<EntityType<SporeDrift>> SPORE_DRIFT = ENTITIES.register("spore_drift",
            () -> EntityType.Builder.<SporeDrift>m_20704_(SporeDrift::new, MobCategory.AMBIENT).m_20699_(2.0F, 1.2F)
                    .m_20702_(8).m_20712_(ID + ":spore_drift"));
    public static final RegistryObject<EntityType<SkyLeviathan>> SKY_LEVIATHAN = ENTITIES.register("sky_leviathan",
            () -> EntityType.Builder.<SkyLeviathan>m_20704_(SkyLeviathan::new, MobCategory.MISC).m_20699_(6.0F, 4.0F)
                    .m_20702_(16).m_20717_(2).m_20719_().m_20712_(ID + ":sky_leviathan"));
    public static final RegistryObject<EntityType<AcidSkimmer>> ACID_SKIMMER = ENTITIES.register("acid_skimmer",
            () -> EntityType.Builder.<AcidSkimmer>m_20704_(AcidSkimmer::new, MobCategory.CREATURE).m_20699_(1.4F, 1.1F)
                    .m_20702_(10).m_20719_().m_20712_(ID + ":acid_skimmer"));

    public static final RegistryObject<Item> RUST_KRILL_EGG = egg("rust_krill", RUST_KRILL, 0x8a2e14, 0xe8d9b5);
    public static final RegistryObject<Item> SPORE_DRIFT_EGG = egg("spore_drift", SPORE_DRIFT, 0x3a2c52, 0x9fe7d8);
    public static final RegistryObject<Item> SKY_LEVIATHAN_EGG = egg("sky_leviathan", SKY_LEVIATHAN, 0x2c3e5a, 0xd8c79a);
    public static final RegistryObject<Item> ACID_SKIMMER_EGG = egg("acid_skimmer", ACID_SKIMMER, 0xe8e2c8, 0xb8c43a);

    private Species7() {
    }

    private static RegistryObject<Item> egg(String name, RegistryObject<? extends EntityType<? extends net.minecraft.world.entity.Mob>> type,
                                            int base, int spots) {
        return ITEMS.register(name + "_spawn_egg", () -> new ForgeSpawnEggItem(type, base, spots, new Item.Properties()));
    }

    public static void init(IEventBus mod) {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Species7Config.COMMON, ID + "-species7-common.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Species7Config.CLIENT, ID + "-species7-client.toml");
        ENTITIES.register(mod);
        ITEMS.register(mod);
        mod.addListener(Species7::attributes);
        mod.addListener(Species7::placements);
        mod.addListener(Species7::tabs);
        Species7Network.register();
        MinecraftForge.EVENT_BUS.addListener(LeviathanGrid::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerAboutToStartEvent e)->HorizonRoster.reset());
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerStoppedEvent e)->HorizonRoster.reset());
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.OnDatapackSyncEvent e)->{ if(e.getPlayer()==null)HorizonRoster.reset(); });
        MinecraftForge.EVENT_BUS.addListener(HorizonRoster::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener(HorizonRoster::onLogout);
        MinecraftForge.EVENT_BUS.addListener(HorizonRoster::onChangeDimension);
        MinecraftForge.EVENT_BUS.addListener(AcidSkimmer::onEffect);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> bons.spaceprogram.species7.client.Species7Client.init(mod));
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(RUST_KRILL.get(), RustKrill.attributes().m_22265_());
        event.put(SPORE_DRIFT.get(), SporeDrift.attributes().m_22265_());
        event.put(SKY_LEVIATHAN.get(), SkyLeviathan.attributes().m_22265_());
        event.put(ACID_SKIMMER.get(), AcidSkimmer.attributes().m_22265_());
    }

    private static void placements(SpawnPlacementRegisterEvent event) {
        var replace = SpawnPlacementRegisterEvent.Operation.REPLACE;
        event.register(RUST_KRILL.get(), SpawnPlacements.Type.IN_WATER, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, RustKrill::canSpawn, replace);
        event.register(SPORE_DRIFT.get(), SpawnPlacements.Type.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, SporeDrift::canSpawn, replace);
        event.register(ACID_SKIMMER.get(), SpawnPlacements.Type.NO_RESTRICTIONS, Heightmap.Types.MOTION_BLOCKING, AcidSkimmer::canSpawn, replace);
    }

    /** Spawn eggs go to vanilla's Spawn Eggs tab. */
    private static void tabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == net.minecraft.world.item.CreativeModeTabs.f_256731_) {   // SPAWN_EGGS
            event.accept(RUST_KRILL_EGG);
            event.accept(SPORE_DRIFT_EGG);
            event.accept(SKY_LEVIATHAN_EGG);
            event.accept(ACID_SKIMMER_EGG);
        }
    }
}
