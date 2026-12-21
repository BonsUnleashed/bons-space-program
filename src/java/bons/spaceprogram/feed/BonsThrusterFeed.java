package bons.spaceprogram.feed;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The feed part of Bons Space Program (was Bons Thruster Feed 1.2.0): the Thruster Fuel Injector, one block that powers
 * the space thrusters and gyros it touches from fuels they cannot use directly.
 *
 * <p>In this pack the thrusters run on Forge Energy (thruster_energy_consume_rate), so any FE cable or generator feeds them.
 * The injector adds what no cable carries: liquid fuels piped or bucketed in (diesel, biodiesel, kerosene, gasoline,
 * ethanol, Ad Astra fuel, crude oil, hydrogen... by fluid tag, config fuels) and Clockwork's gas network. Connected to a
 * Clockwork duct it is a Kelvin node and harvests heat from hot gas the way Clockwork's gas engine does, so coal
 * burners, boilers and burning stellane/bog/phlogiston power thrusters through the same ducts that feed Clockwork's
 * jets. It pushes energy into adjacent space blocks first (one face of a thruster group feeds the whole group) and,
 * since 1.1.0, into any other adjacent energy acceptor after them (Ad Astra's oxygen distributor and pumps, other mods'
 * machines and cables): one tank runs a ship's thrusters, air and pumps. Config power_any_neighbour = false limits it to
 * the space blocks.
 *
 * <p>2.8.4 (the owner 2026-12-19, "remove both dependencies"): Clockwork is optional. Without it the injector is the same
 * block with the same fuels, store and push ({@link FuelInjectorBlock}, {@link FuelInjectorBlockEntity}); with it the
 * registered block and block entity are the Clockwork variants ({@link ClockworkFeed}), as in 2.8.3. Its recipe is one
 * forge:conditional recipe (a Clockwork duct with Clockwork, a Create mechanical pump without) and its textures are ours.
 *
 * <p>2.8.9 (the owner 2026-12-19, "remove the create dependency"): Create is optional too. The plain injector is a vanilla
 * block and block entity; with Create (and no Clockwork) the registered block entity is {@link GoggleInjectorBlockEntity}
 * (Create's goggle lines, through {@link CreateFeed}); with Clockwork it is the Clockwork variant as before. The injector
 * has three recipes: Ad Astra parts (always), Mekanism parts (with Mekanism) and the Create/Clockwork one of 2.8.4.
 */
public final class BonsThrusterFeed {
    public static final String MOD_ID = bons.spaceprogram.BonsSpaceProgram.MOD_ID;
    /** 2.8.4: Clockwork (vs_clockwork) loaded; decides once, at construction, which injector classes are registered. */
    public static final boolean CLOCKWORK = net.minecraftforge.fml.ModList.get().isLoaded("vs_clockwork");
    /** 2.8.9: Create loaded (Clockwork needs it, so CLOCKWORK implies CREATE); without Clockwork it adds the goggle lines. */
    public static final boolean CREATE = net.minecraftforge.fml.ModList.get().isLoaded("create");
    static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);

    public static final RegistryObject<FuelInjectorBlock> INJECTOR = BLOCKS.register("fuel_injector", BonsThrusterFeed::injectorBlock);
    public static final RegistryObject<Item> INJECTOR_ITEM = ITEMS.register("fuel_injector",
            () -> new BlockItem(INJECTOR.get(), new Item.Properties()));
    public static final RegistryObject<BlockEntityType<?>> INJECTOR_BE = BLOCK_ENTITIES.register("fuel_injector",
            BonsThrusterFeed::injectorType);

    private BonsThrusterFeed() {
    }

    private static FuelInjectorBlock injectorBlock() {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.m_284310_().m_60913_(3.0F, 6.0F).m_60918_(SoundType.f_56743_).m_60999_();
        return CLOCKWORK ? ClockworkFeed.block(properties) : new FuelInjectorBlock(properties);
    }

    private static BlockEntityType<?> injectorType() {
        if (CLOCKWORK) {
            return ClockworkFeed.blockEntityType(INJECTOR.get());
        }
        if (CREATE) {
            return CreateFeed.blockEntityType(INJECTOR.get());
        }
        return BlockEntityType.Builder.m_155273_(FuelInjectorBlockEntity::new, INJECTOR.get()).m_58966_(null);
    }

    public static void init(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
    }

    /** The feed part of the mod's creative tab. */
    public static void tabItems(CreativeModeTab.Output out) {
        out.m_246326_(INJECTOR_ITEM.get());
    }
}
