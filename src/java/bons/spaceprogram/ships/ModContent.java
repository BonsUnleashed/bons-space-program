package bons.spaceprogram.ships;

import bons.spaceprogram.ships.assembly.RocketAssemblerBlock;
import bons.spaceprogram.ships.assembly.RocketAssemblerBlockEntity;
import bons.spaceprogram.ships.block.DragInducerBlock;
import bons.spaceprogram.ships.block.DragInducerBlockEntity;
import bons.spaceprogram.ships.block.GravityInducerBlock;
import bons.spaceprogram.ships.block.GravityInducerBlockEntity;
import bons.spaceprogram.ships.block.GyroBlock;
import bons.spaceprogram.ships.block.GyroBlockEntity;
import bons.spaceprogram.ships.block.MagnetBlock;
import bons.spaceprogram.ships.block.MagnetBlockEntity;
import bons.spaceprogram.ships.block.SimpleShipBlocks;
import bons.spaceprogram.ships.block.ThrusterBlock;
import bons.spaceprogram.ships.block.ThrusterBlockEntity;
import bons.spaceprogram.ships.block.ThrusterKind;
import bons.spaceprogram.ships.block.BigThrusterBlock;
import bons.spaceprogram.ships.block.ThrusterPartBlock;
import bons.spaceprogram.ships.block.ThrusterPartBlockEntity;
import bons.spaceprogram.ships.item.BigThrusterItem;
import bons.spaceprogram.ships.item.MagnetBootItem;
import bons.spaceprogram.ships.item.WrenchItem;
import bons.spaceprogram.ships.ship.ShipForces;
import bons.spaceprogram.ships.ship.ShipTierRecord;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.apache.logging.log4j.Logger;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;

/**
 * Every ship registry entry. The paths are Starlance's block and item names, so its models, textures and translations
 * fit; the namespace is the mod's own.
 */
public final class ModContent {
    public static final Logger LOG = BonsSpaceShips.LOG;
    private static final String ID = BonsSpaceShips.MOD_ID;
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, ID);

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.m_60926_(Blocks.f_50075_).m_60918_(SoundType.f_154663_).m_60978_(5.0F).m_60955_();
    }

    // blocks (each with a block item of the same id)
    public static final RegistryObject<Block> VENT = block("vent_block", () -> new SimpleShipBlocks.VentBlock(metal()));
    // 2.6.2 (the owner 2026-10-28): the thruster (thruster_block) is gone with the other thrusters that ran on electricity
    // alone, C8's large and heavy ones; RemovedThrusters lets worlds that held them load quietly
    public static final RegistryObject<Block> AIR_THRUSTER = block("air_thruster_block", () -> new ThrusterBlock(ThrusterKind.AIR, metal()));
    public static final RegistryObject<Block> POWERFUL_THRUSTER = block("powerful_thruster_block",
            () -> new ThrusterBlock(ThrusterKind.POWERFUL, metal()));
    public static final RegistryObject<Block> CREATIVE_THRUSTER = block("creative_thruster_block",
            () -> new ThrusterBlock(ThrusterKind.CREATIVE, metal()));
    // 2.6.1 (C8): the heavy nuclear thruster (3 x 3 x 3) is its core block (which has the item and draws the engine) plus
    // invisible part blocks that fill the rest. 2.15.0: its one-block sister (nuclear_thruster_block) is gone (RemovedThrusters)
    public static final RegistryObject<Block> HEAVY_NUCLEAR_THRUSTER = bigThruster("heavy_nuclear_thruster_block", ThrusterKind.HEAVY_NUCLEAR,
            () -> ModContent.HEAVY_NUCLEAR_THRUSTER_PART);
    public static final RegistryObject<Block> HEAVY_NUCLEAR_THRUSTER_PART = part("heavy_nuclear_thruster_part", ThrusterKind.HEAVY_NUCLEAR,
            () -> ModContent.HEAVY_NUCLEAR_THRUSTER);
    // 2.17.0 (EN1, EN4, EN5, EN6; the booster's casings and the maneuvering thruster are in engine.EngineContent)
    public static final RegistryObject<Block> JET_ENGINE = block("jet_engine", () -> new ThrusterBlock(ThrusterKind.JET, metal()));
    public static final RegistryObject<Block> LAUNCH_ENGINE = block("launch_engine", () -> new ThrusterBlock(ThrusterKind.LAUNCH, metal()));
    public static final RegistryObject<Block> SOLID_BOOSTER = block("solid_booster", () -> new ThrusterBlock(ThrusterKind.SOLID, metal()));
    public static final RegistryObject<Block> HEAVY_ROCKET_ENGINE = bigThruster("heavy_rocket_engine", ThrusterKind.HEAVY_ROCKET,
            () -> ModContent.HEAVY_ROCKET_ENGINE_PART);
    public static final RegistryObject<Block> HEAVY_ROCKET_ENGINE_PART = part("heavy_rocket_engine_part", ThrusterKind.HEAVY_ROCKET,
            () -> ModContent.HEAVY_ROCKET_ENGINE);
    public static final RegistryObject<Block> DRAG_INDUCER = block("drag_inducer_block", () -> new DragInducerBlock(metal()));
    public static final RegistryObject<Block> GRAVITY_INDUCER = block("gravity_inducer_block", () -> new GravityInducerBlock(metal()));
    public static final RegistryObject<Block> GYRO = block("gyro", () -> new GyroBlock(BlockBehaviour.Properties.m_60926_(Blocks.f_50075_)
            .m_60918_(SoundType.f_56749_).m_60913_(5.0F, 3.0F).m_60955_()));
    public static final RegistryObject<Block> ROCKET_ASSEMBLER = block("rocket_assembler", () -> new RocketAssemblerBlock(
            BlockBehaviour.Properties.m_60926_(Blocks.f_50074_).m_284180_(MapColor.f_283947_).m_60918_(SoundType.f_56749_).m_60978_(5.0F)
                    .m_60924_((state, level, pos) -> false)));
    // 2.1.0: Starlance's empty "docker" placeholder is gone (it never did anything; no world of this pack holds one)
    public static final RegistryObject<Block> MAGNET = block("magnet_block", () -> new MagnetBlock(metal()));
    public static final RegistryObject<Block> TIER_1 = tier(1);
    public static final RegistryObject<Block> TIER_2 = tier(2);
    public static final RegistryObject<Block> TIER_3 = tier(3);
    public static final RegistryObject<Block> TIER_4 = tier(4);
    public static final RegistryObject<Block> TIER_5 = tier(5);

    // items
    public static final RegistryObject<Item> WRENCH = ITEMS.register("wrench", () -> new WrenchItem(new Item.Properties()));
    public static final RegistryObject<Item> MAGNET_BOOT = ITEMS.register("magnet_boot", () -> new MagnetBootItem(new Item.Properties()));

    // block entities
    private static final Map<ThrusterKind, RegistryObject<BlockEntityType<ThrusterBlockEntity>>> THRUSTER_BES = new EnumMap<>(ThrusterKind.class);
    public static final RegistryObject<BlockEntityType<ThrusterBlockEntity>> AIR_THRUSTER_BE = thrusterBe(ThrusterKind.AIR, "air_thruster_block",
            AIR_THRUSTER);
    public static final RegistryObject<BlockEntityType<ThrusterBlockEntity>> POWERFUL_THRUSTER_BE = thrusterBe(ThrusterKind.POWERFUL,
            "powerful_thruster_block", POWERFUL_THRUSTER);
    public static final RegistryObject<BlockEntityType<ThrusterBlockEntity>> CREATIVE_THRUSTER_BE = thrusterBe(ThrusterKind.CREATIVE,
            "creative_thruster_block", CREATIVE_THRUSTER);
    public static final RegistryObject<BlockEntityType<ThrusterBlockEntity>> HEAVY_NUCLEAR_THRUSTER_BE = thrusterBe(ThrusterKind.HEAVY_NUCLEAR,
            "heavy_nuclear_thruster_block", HEAVY_NUCLEAR_THRUSTER);
    public static final RegistryObject<BlockEntityType<ThrusterBlockEntity>> JET_ENGINE_BE = thrusterBe(ThrusterKind.JET, "jet_engine", JET_ENGINE);
    public static final RegistryObject<BlockEntityType<ThrusterBlockEntity>> LAUNCH_ENGINE_BE = thrusterBe(ThrusterKind.LAUNCH, "launch_engine",
            LAUNCH_ENGINE);
    public static final RegistryObject<BlockEntityType<ThrusterBlockEntity>> SOLID_BOOSTER_BE = thrusterBe(ThrusterKind.SOLID, "solid_booster",
            SOLID_BOOSTER);
    public static final RegistryObject<BlockEntityType<ThrusterBlockEntity>> HEAVY_ROCKET_ENGINE_BE = thrusterBe(ThrusterKind.HEAVY_ROCKET,
            "heavy_rocket_engine", HEAVY_ROCKET_ENGINE);
    public static final RegistryObject<BlockEntityType<ThrusterPartBlockEntity>> THRUSTER_PART_BE = BLOCK_ENTITIES.register("thruster_part",
            () -> BlockEntityType.Builder.m_155273_(ThrusterPartBlockEntity::new, HEAVY_NUCLEAR_THRUSTER_PART.get(),
                    HEAVY_ROCKET_ENGINE_PART.get()).m_58966_(null));
    public static final RegistryObject<BlockEntityType<DragInducerBlockEntity>> DRAG_INDUCER_BE = BLOCK_ENTITIES.register("drag_inducer_block",
            () -> BlockEntityType.Builder.m_155273_(DragInducerBlockEntity::new, DRAG_INDUCER.get()).m_58966_(null));
    public static final RegistryObject<BlockEntityType<GravityInducerBlockEntity>> GRAVITY_INDUCER_BE = BLOCK_ENTITIES.register(
            "gravity_inducer_block", () -> BlockEntityType.Builder.m_155273_(GravityInducerBlockEntity::new, GRAVITY_INDUCER.get()).m_58966_(null));
    public static final RegistryObject<BlockEntityType<GyroBlockEntity>> GYRO_BE = BLOCK_ENTITIES.register("gyro",
            () -> BlockEntityType.Builder.m_155273_(GyroBlockEntity::new, GYRO.get()).m_58966_(null));
    public static final RegistryObject<BlockEntityType<RocketAssemblerBlockEntity>> ROCKET_ASSEMBLER_BE = BLOCK_ENTITIES.register("rocket_assembler",
            () -> BlockEntityType.Builder.m_155273_(RocketAssemblerBlockEntity::new, ROCKET_ASSEMBLER.get()).m_58966_(null));
    public static final RegistryObject<BlockEntityType<MagnetBlockEntity>> MAGNET_BE = BLOCK_ENTITIES.register("magnet_block",
            () -> BlockEntityType.Builder.m_155273_(MagnetBlockEntity::new, MAGNET.get()).m_58966_(null));

    // particles: NOT forced (SHIPS-04). ClientLevel.addParticle passes a type's override flag as "force", which skips the
    // 32-block range and the player's Particles setting; Starlance's and 2.0.0's types were forced, so distant exhaust
    // kept spawning on Minimal too
    public static final RegistryObject<SimpleParticleType> THRUST = PARTICLES.register("thrust", () -> new ExhaustParticle());
    public static final RegistryObject<SimpleParticleType> THRUST_BLUE = PARTICLES.register("thrust_blue", () -> new ExhaustParticle());
    public static final RegistryObject<SimpleParticleType> THRUST_SMOKE = PARTICLES.register("thrust_smoke", () -> new ExhaustParticle());
    public static final RegistryObject<SimpleParticleType> THRUST_AIR = PARTICLES.register("thrust_air", () -> new ExhaustParticle());
    /** 2.6.14: a grain of a Mars dust storm (compat/client/DustParticle; spawned by PlanetWeatherRenderer). */
    public static final RegistryObject<SimpleParticleType> MARS_DUST = PARTICLES.register("mars_dust", () -> new ExhaustParticle());

    private ModContent() {
    }

    /**
     * The ship part of the mod's creative tab (Output.accept); JEI lists what the tab holds. The magnet block, vent and
     * gravity inducer joined it in 2.1.0 (their survival recipes are data), the creative thruster for creative players.
     * The five rocket tier blocks stay registered but out of view (nothing reads a ship's tier any more).
     */
    public static void tabItems(CreativeModeTab.Output out) {
        out.m_246326_(AIR_THRUSTER.get());
        bons.spaceprogram.ships.engine.EngineContent.tabItems(out);   // 2.17.0
        out.m_246326_(POWERFUL_THRUSTER.get());
        out.m_246326_(HEAVY_ROCKET_ENGINE.get());
        out.m_246326_(HEAVY_NUCLEAR_THRUSTER.get());
        bons.spaceprogram.ships.reactor.ReactorContent.tabItems(out);   // 2.15.0
        out.m_246326_(CREATIVE_THRUSTER.get());
        out.m_246326_(VENT.get());
        out.m_246326_(DRAG_INDUCER.get());
        out.m_246326_(GYRO.get());
        out.m_246326_(MAGNET.get());
        out.m_246326_(GRAVITY_INDUCER.get());
        out.m_246326_(ROCKET_ASSEMBLER.get());
        bons.spaceprogram.ships.helm.HelmContent.tabItems(out);   // 2.10.0
        out.m_246326_(MAGNET_BOOT.get());
        out.m_246326_(WRENCH.get());
    }

    /** The exhaust particle types: drawn within 32 blocks and as the player's Particles setting says (constructor is protected). */
    public static final class ExhaustParticle extends SimpleParticleType {
        ExhaustParticle() {
            super(false);
        }
    }

    private static <T extends Block> RegistryObject<T> block(String name, Supplier<T> factory) {
        RegistryObject<T> b = BLOCKS.register(name, factory);
        ITEMS.register(name, () -> new BlockItem(b.get(), new Item.Properties()));
        return b;
    }

    /** A big thruster's core block and its item (which places a 3 x 3 x 3 engine centred one block out, see BigThrusterItem). */
    private static RegistryObject<Block> bigThruster(String name, ThrusterKind kind, Supplier<RegistryObject<Block>> part) {
        RegistryObject<Block> b = BLOCKS.register(name,
                () -> new BigThrusterBlock(kind, metal().m_278166_(PushReaction.BLOCK), () -> part.get().get()));
        ITEMS.register(name, () -> new BigThrusterItem(b.get(), kind.size(), new Item.Properties()));
        return b;
    }

    /** A big thruster's part block: no item, no loot (the core drops the engine), random ticks to clear itself if orphaned. */
    private static RegistryObject<Block> part(String name, ThrusterKind kind, Supplier<RegistryObject<Block>> core) {
        return BLOCKS.register(name, () -> new ThrusterPartBlock(kind, metal().m_278166_(PushReaction.BLOCK).m_222994_().m_60977_(),
                () -> core.get().get()));
    }

    private static RegistryObject<Block> tier(int tier) {
        return block("tier_" + tier, () -> new SimpleShipBlocks.TierBlock(tier, BlockBehaviour.Properties.m_60926_(Blocks.f_50075_)
                .m_284180_(MapColor.f_283947_).m_60918_(SoundType.f_154663_).m_60978_(5.0F)));
    }

    private static RegistryObject<BlockEntityType<ThrusterBlockEntity>> thrusterBe(ThrusterKind kind, String name, RegistryObject<Block> block) {
        RegistryObject<BlockEntityType<ThrusterBlockEntity>> type = BLOCK_ENTITIES.register(name,
                () -> BlockEntityType.Builder.m_155273_(ThrusterBlockEntity::new, block.get()).m_58966_(null));
        THRUSTER_BES.put(kind, type);
        return type;
    }

    public static BlockEntityType<ThrusterBlockEntity> thrusterType(ThrusterKind kind) {
        return THRUSTER_BES.get(kind).get();
    }

    public static boolean isThrusterType(BlockEntityType<?> type) {
        for (RegistryObject<BlockEntityType<ThrusterBlockEntity>> t : THRUSTER_BES.values()) {
            if (t.get() == type) {
                return true;
            }
        }
        return false;
    }

    static void register(IEventBus mod) {
        BLOCKS.register(mod);
        ITEMS.register(mod);
        BLOCK_ENTITIES.register(mod);
        PARTICLES.register(mod);
    }

    /** Common setup (enqueued): Valkyrien Skies records for the ship forces and the rocket tier. */
    static void commonSetup() {
        ValkyrienSkiesMod.getApi().registerAttachment(ShipForces.class, b -> {
            b.useTransientSerializer();
            return kotlin.Unit.INSTANCE;
        });
        ValkyrienSkiesMod.getApi().registerAttachment(ShipTierRecord.class, b -> {
            b.key(ShipTierRecord.KEY);
            return kotlin.Unit.INSTANCE;
        });
    }

    // ---- tooltips with the real costs (server configs reach the client, so these show the server's numbers) ------------

    public static Component energyTooltip(String what) {
        int fe = switch (what) {
            case "gyro" -> ShipsConfig.get(ShipsConfig.GYRO_ENERGY);
            case "assembler" -> ShipsConfig.get(ShipsConfig.ASSEMBLER_ENERGY);
            case "magnet" -> ShipsConfig.get(ShipsConfig.MAGNET_BLOCK_ENERGY);
            default -> 0;
        };
        MutableComponent c = fe > 0 ? Component.m_237110_("assembler".equals(what) ? "bons_space_program.tooltip.energy_per_use"
                : "bons_space_program.tooltip.energy", new Object[] {fe}) : Component.m_237115_("bons_space_program.tooltip.no_energy");
        return c.m_130944_(ChatFormatting.ITALIC, ChatFormatting.GRAY);
    }

    public static Component thrusterTooltip(ThrusterKind kind) {
        MutableComponent c = switch (kind) {
            case AIR -> Component.m_237110_("bons_space_program.tooltip.air_thruster",
                    new Object[] {String.format(java.util.Locale.ROOT, "%.1f", kind.strength() / 1000.0), kind.energyRate(),
                            ShipsConfig.get(ShipsConfig.AIR_THRUSTER_WATER)});
            case POWERFUL -> Component.m_237110_("bons_space_program.tooltip.powerful_thruster",
                    new Object[] {(long) kind.strength() / 1000, ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL),
                            2 * ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL)});
            case CREATIVE -> Component.m_237115_("bons_space_program.tooltip.creative_thruster");
            case HEAVY_NUCLEAR -> Component.m_237110_("bons_space_program.tooltip." + kind.id,
                    new Object[] {(long) kind.strength() / 1000, kind.steamRate()});
            case LAUNCH, HEAVY_ROCKET -> Component.m_237110_("bons_space_program.tooltip." + kind.id,
                    new Object[] {(long) kind.strength() / 1000, kind.fuelRate(), kind.oxygenRate()});
            case JET -> Component.m_237110_("bons_space_program.tooltip." + kind.id, new Object[] {(long) kind.strength() / 1000, kind.fuelRate()});
            case SOLID -> Component.m_237110_("bons_space_program.tooltip." + kind.id, new Object[] {(long) kind.strength() / 1000,
                    bons.spaceprogram.ships.engine.SolidBoosterSegmentBlock.FULL * ShipsConfig.get(ShipsConfig.SOLID_BOOSTER_GRAIN_TICKS) / 20});
            case MANEUVERING -> Component.m_237110_("bons_space_program.tooltip." + kind.id, new Object[] {(long) kind.strength() / 1000,
                    kind.energyRate(), ShipsConfig.get(ShipsConfig.MANEUVERING_THRUSTER_WATER)});
        };
        return c.m_130944_(ChatFormatting.ITALIC, ChatFormatting.GRAY);
    }
}
