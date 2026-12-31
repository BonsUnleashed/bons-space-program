package bons.spaceprogram.logistics;

import bons.spaceprogram.lifesupport.Air;
import bons.spaceprogram.logistics.advancement.SpaceProgressEvents;
import bons.spaceprogram.logistics.advancement.SpaceTriggers;
import bons.spaceprogram.logistics.cargo.CargoLanders;
import bons.spaceprogram.logistics.cargo.CargoLedger;
import bons.spaceprogram.logistics.cargo.CargoPadBlock;
import bons.spaceprogram.logistics.cargo.CargoPadBlockEntity;
import bons.spaceprogram.logistics.cargo.CargoTickets;
import bons.spaceprogram.logistics.cargo.FlightCardItem;
import bons.spaceprogram.logistics.fluid.GasFluids;
import bons.spaceprogram.logistics.scoop.GasScoopBlock;
import bons.spaceprogram.logistics.scoop.GasScoopBlockEntity;
import bons.spaceprogram.logistics.scoop.ScoopYields;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.apache.logging.log4j.Logger;

/**
 * The logistics part of Bons Space Program (was Bons Space Program 1.1.0): Ad Astra space stations in Cosmic Horizons'
 * star systems (sweep P5 + F13), cargo rockets with flight cards and cargo pads (P8), the gas scoop and liquefied gases
 * with Create recipes (T11 + P3), and the "Space Program" advancement tab (P12).
 */
public final class Logistics {
    public static final String MOD_ID = bons.spaceprogram.BonsSpaceProgram.MOD_ID;
    public static final Logger LOG = bons.spaceprogram.BonsSpaceProgram.LOG;

    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);
    static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(ForgeRegistries.FLUIDS, MOD_ID);
    static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, MOD_ID);

    public static final RegistryObject<GasScoopBlock> GAS_SCOOP = BLOCKS.register("gas_scoop",
            () -> new GasScoopBlock(BlockBehaviour.Properties.m_284310_().m_284180_(MapColor.f_283906_).m_60913_(3.5F, 6.0F)
                    .m_60918_(SoundType.f_56743_).m_60999_()));
    public static final RegistryObject<Item> GAS_SCOOP_ITEM = ITEMS.register("gas_scoop", () -> new BlockItem(GAS_SCOOP.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<GasScoopBlockEntity>> GAS_SCOOP_BE = BLOCK_ENTITIES.register("gas_scoop",
            () -> BlockEntityType.Builder.m_155273_(GasScoopBlockEntity::new, GAS_SCOOP.get()).m_58966_(null));

    public static final RegistryObject<CargoPadBlock> CARGO_PAD = BLOCKS.register("cargo_pad",
            () -> new CargoPadBlock(BlockBehaviour.Properties.m_284310_().m_284180_(MapColor.f_283832_).m_60913_(3.0F, 6.0F)
                    .m_60918_(SoundType.f_56743_).m_60999_()));
    public static final RegistryObject<Item> CARGO_PAD_ITEM = ITEMS.register("cargo_pad", () -> new BlockItem(CARGO_PAD.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<CargoPadBlockEntity>> CARGO_PAD_BE = BLOCK_ENTITIES.register("cargo_pad",
            () -> BlockEntityType.Builder.m_155273_(CargoPadBlockEntity::new, CARGO_PAD.get()).m_58966_(null));

    public static final RegistryObject<FlightCardItem> FLIGHT_CARD = ITEMS.register("flight_card",
            () -> new FlightCardItem(new Item.Properties().m_41487_(16)));

    private Logistics() {
    }

    public static void init(IEventBus bus) {
        GasFluids.register(FLUID_TYPES, FLUIDS, BLOCKS, ITEMS);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        FLUIDS.register(bus);
        FLUID_TYPES.register(bus);
        bus.addListener(Logistics::setup);
        MinecraftForge.EVENT_BUS.addListener(Logistics::serverTick);
        MinecraftForge.EVENT_BUS.addListener(Logistics::serverStopping);
        MinecraftForge.EVENT_BUS.addListener(Logistics::serverStopped);
        MinecraftForge.EVENT_BUS.addListener(Logistics::tagsUpdated);
        MinecraftForge.EVENT_BUS.addListener(Logistics::playerLogin);
        MinecraftForge.EVENT_BUS.addListener(Logistics::entityLeave);
        MinecraftForge.EVENT_BUS.addListener(Logistics::levelSaved);   // 2.6.8 (W3): delivered shipments' tickets end here
        // 2.6.12 (space sweep 6 LG5): who rides an unmanned cargo rocket; LOWEST and not cancelled = the mount that happened
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, false,
                net.minecraftforge.event.entity.EntityMountEvent.class, Logistics::entityMount);
        bons.spaceprogram.logistics.compat.SpaceShipsEvents.register();
    }

    /** 2.6.12 (LG5): a player getting into or out of an unmanned cargo rocket (CargoRockets.boarding). */
    private static void entityMount(net.minecraftforge.event.entity.EntityMountEvent event) {
        if (!event.getLevel().m_5776_() && SpaceConfig.cargo()) {
            bons.spaceprogram.logistics.cargo.CargoRockets.boarding(event.getEntityMounting(), event.getEntityBeingMounted(), event.isMounting());
        }
    }

    private static void levelSaved(net.minecraftforge.event.level.LevelEvent.Save event) {
        if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            CargoTickets.saved(level);
        }
    }

    /** The logistics part of the mod's creative tab: gas scoop, cargo pad, flight card, the liquefied gases' buckets. */
    public static void tabItems(CreativeModeTab.Output out) {
        out.m_246326_(GAS_SCOOP_ITEM.get());
        if (Air.AD_ASTRA) {   // 2.21.0: both are about Ad Astra's rockets
            out.m_246326_(CARGO_PAD_ITEM.get());
            out.m_246326_(FLIGHT_CARD.get());
        }
        for (GasFluids.Entry e : GasFluids.ENTRIES.values()) {
            out.m_246326_(e.bucket.get());
        }
    }

    private static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            SpaceTriggers.register();
            ForgeChunkManager.setForcedChunkLoadingCallback(MOD_ID, CargoTickets::validate);
        });
    }

    private static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            CargoTickets.tick(event.getServer());
            SpaceProgressEvents.tick(event.getServer());
        }
    }

    /** Before the final save: no cargo stays in the sky across a restart (landers settle, climbing rockets deliver). */
    private static void serverStopping(ServerStoppingEvent event) {
        if (SpaceConfig.cargo()) {
            CargoLanders.finishBeforeStop(event.getServer());
        }
    }

    private static void serverStopped(ServerStoppedEvent event) {
        CargoTickets.clear();
        SpaceProgressEvents.clear();
    }

    private static void tagsUpdated(TagsUpdatedEvent event) {
        ScoopYields.invalidate();
    }

    /** 2.6.0 (space sweep 4 R2): a destroyed cargo rocket or lander closes its shipment (CargoLanders.removed). */
    private static void entityLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().m_5776_() && SpaceConfig.cargo()) {
            CargoLanders.removed(event.getEntity());
        }
    }

    /** Cargo news that came while the sender was offline (CargoLedger keeps the last line of each shipment). */
    private static void playerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.m_20194_() != null) {
            CargoLedger.get(player.m_20194_()).welcome(player);
        }
    }
}
