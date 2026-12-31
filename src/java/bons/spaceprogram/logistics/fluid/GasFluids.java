package bons.spaceprogram.logistics.fluid;

import bons.spaceprogram.lifesupport.Air;
import bons.spaceprogram.logistics.Logistics;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * The liquefied gases the gas scoop makes from Cosmic Horizons' gas blocks (sweep T11/P3). None of them existed in the
 * pack (research: no methane, helium, ammonia, fluorine, nitrogen or argon fluid in 498 server jars). Each is a plain
 * Forge fluid with a source, a flowing form, a liquid block and a bucket; the textures are one grey still/flowing pair
 * tinted per gas. Hydrogen comes from the pack (#forge:hydrogen) and icy vapour condenses straight to water. Liquid
 * boron (2.1.0, STARS: one use for Cosmic Horizons' boron without extra mods) is molten boron at its melting point,
 * scooped at a quarter of the usual rate; the data part's steel_from_boron mixing recipe and #forge:boron use it.
 * 2.21.0: without Ad Astra, whose liquid oxygen and hydrogen the machines and engines use otherwise, both are ours.
 */
public final class GasFluids {
    /**
     * name, tint (ARGB), temperature (K, shown by mods that read it: the boiling point of a liquefied gas, the melting
     * point of molten boron), liquid density (kg/m3), viscosity (water 1000).
     */
    public record Gas(String name, int color, int temperature, int density, int viscosity) {
    }

    public static final List<Gas> GASES = gases(
            new Gas("methane", 0xFF7FC8A9, 111, 422, 120),
            new Gas("helium", 0xFFF3E7B0, 4, 125, 30),
            new Gas("ammonia", 0xFFB9C9E8, 240, 682, 270),
            new Gas("fluorine", 0xFFE8E070, 85, 1505, 250),
            new Gas("nitrogen", 0xFFB0D8F0, 77, 807, 160),
            new Gas("argon", 0xFFC7A8F0, 87, 1395, 280),
            new Gas("boron", 0xFF9DA889, 2349, 2080, 300));

    private static List<Gas> gases(Gas... always) {
        List<Gas> all = new ArrayList<>(List.of(always));
        if (!Air.AD_ASTRA) {
            all.add(new Gas("oxygen", 0xFF58C8EA, 90, 1141, 190));
            all.add(new Gas("hydrogen", 0xFFF2F6FF, 20, 71, 13));
        }
        return List.copyOf(all);
    }

    public static final ResourceLocation STILL = new ResourceLocation(Logistics.MOD_ID, "block/gas_still");
    public static final ResourceLocation FLOWING = new ResourceLocation(Logistics.MOD_ID, "block/gas_flow");

    public static final class Entry {
        public final Gas gas;
        public RegistryObject<FluidType> type;
        public RegistryObject<ForgeFlowingFluid.Source> source;
        public RegistryObject<ForgeFlowingFluid.Flowing> flowing;
        public RegistryObject<LiquidBlock> block;
        public RegistryObject<BucketItem> bucket;
        ForgeFlowingFluid.Properties properties;

        Entry(Gas gas) {
            this.gas = gas;
        }
    }

    public static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();

    private GasFluids() {
    }

    public static void register(DeferredRegister<FluidType> types, DeferredRegister<Fluid> fluids, DeferredRegister<Block> blocks,
                                DeferredRegister<Item> items) {
        for (Gas g : GASES) {
            Entry e = new Entry(g);
            e.type = types.register(g.name(), () -> new GasFluidType(g));
            e.source = fluids.register(g.name(), () -> new ForgeFlowingFluid.Source(e.properties));
            e.flowing = fluids.register("flowing_" + g.name(), () -> new ForgeFlowingFluid.Flowing(e.properties));
            e.block = blocks.register(g.name(), () -> new LiquidBlock(e.source, BlockBehaviour.Properties.m_284310_()
                    .m_284180_(MapColor.f_283869_).m_280170_().m_60910_().m_60978_(100.0F).m_278166_(PushReaction.DESTROY)
                    .m_222994_().m_278788_().m_60918_(SoundType.f_279557_)));
            e.bucket = items.register(g.name() + "_bucket", () -> new BucketItem(e.source,
                    new Item.Properties().m_41495_(Items.f_42446_).m_41487_(1)));
            e.properties = new ForgeFlowingFluid.Properties(e.type, e.source, e.flowing).bucket(e.bucket).block(e.block)
                    .slopeFindDistance(3).levelDecreasePerBlock(2).tickRate(5);
            ENTRIES.put(g.name(), e);
        }
    }

    static final class GasFluidType extends FluidType {
        private final int color;

        GasFluidType(Gas g) {
            super(FluidType.Properties.create().descriptionId("fluid_type." + Logistics.MOD_ID + "." + g.name())
                    .temperature(g.temperature()).density(g.density()).viscosity(g.viscosity()).canExtinguish(g.name().equals("nitrogen")).canHydrate(false)   // 2.12.0 (N4)
                    
                    .canConvertToSource(false).supportsBoating(false).sound(SoundActions.BUCKET_FILL, SoundEvents.f_11781_)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.f_11778_));
            this.color = g.color();
        }

        @Override
        public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
            consumer.accept(new IClientFluidTypeExtensions() {
                @Override
                public ResourceLocation getStillTexture() {
                    return STILL;
                }

                @Override
                public ResourceLocation getFlowingTexture() {
                    return FLOWING;
                }

                @Override
                public int getTintColor() {
                    return color;
                }
            });
        }
    }
}
