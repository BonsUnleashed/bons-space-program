package bons.spaceprogram.compat;

import bons.spaceprogram.lifesupport.Air;
import mekanism.api.Action;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.chemical.gas.IGasHandler;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * T5 (Ad Astra sweep): Mekanism gas pipes straight into Ad Astra's oxygen loader and oxygen distributor (the distributor
 * extends the loader). The fluid route already works: Mekanism's liquid oxygen (fluid mekanism:oxygen) is in
 * #forge:oxygen, which #ad_astra:oxygen includes, and the machines' oxygen_loading recipe turns it into ad_astra:oxygen.
 * This attaches Mekanism's gas capability (IGasHandler, looked up by type, so no Mekanism class is needed until
 * Mekanism is installed: registered only then) to both machines: one tank that accepts only mekanism:oxygen gas and
 * passes each mB on as 1 mB of mekanism:oxygen fluid through the machine's own Forge fluid capability of the same side
 * (the path a fluid pipe uses, Botarium's input-tank filter included). It never holds gas and gives none back.
 * 2.21.0: without Ad Astra our own oxygen distributor gets the same input (Air.takesGas says which machine it is).
 */
public final class MekanismOxygen {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    static final Capability<IGasHandler> GAS = CapabilityManager.get(new CapabilityToken<>() {
    });
    private static final ResourceLocation KEY = new ResourceLocation(BonsSpaceCompat.MOD_ID, "mekanism_oxygen_gas");
    private static final ResourceLocation OXYGEN = new ResourceLocation("mekanism", "oxygen");
    private static Fluid liquidOxygen;
    private static int attached;

    private MekanismOxygen() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addGenericListener(BlockEntity.class, MekanismOxygen::attach);
        LOG.info("Bons Space Program [compat]: Mekanism oxygen gas accepted by {} (T5)",
                Air.AD_ASTRA ? "Ad Astra oxygen loaders and distributors" : "oxygen distributors");
    }

    private static void attach(AttachCapabilitiesEvent<BlockEntity> event) {
        BlockEntity be = event.getObject();
        if (Air.it().takesGas(be) && CompatConfig.mekanismGasIntoAdAstra()) {
            Provider provider = new Provider(be);
            event.addCapability(KEY, provider);
            event.addListener(provider::invalidate);
            if (attached++ == 0) {
                LOG.info("Bons Space Program [compat]: first oxygen machine with a Mekanism gas input ({})", be.getClass().getSimpleName());
            }
        }
    }

    static Fluid liquidOxygen() {
        Fluid f = liquidOxygen;
        if (f == null) {
            f = ForgeRegistries.FLUIDS.getValue(OXYGEN);
            if (f == null) {
                f = Fluids.f_76191_;
            }
            liquidOxygen = f;
        }
        return f;
    }

    static boolean isOxygen(GasStack stack) {
        return stack != null && !stack.isEmpty() && OXYGEN.equals(stack.getTypeRegistryName());
    }

    /** One gas handler per side, so each passes oxygen through the machine's fluid capability of that same side. */
    static final class Provider implements ICapabilityProvider {
        private final BlockEntity be;
        private final java.util.List<LazyOptional<IGasHandler>> sides = new java.util.ArrayList<>(java.util.Collections.nCopies(7, null));

        Provider(BlockEntity be) {
            this.be = be;
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            if (cap != GAS) {
                return LazyOptional.empty();
            }
            int i = side == null ? 6 : side.ordinal();
            LazyOptional<IGasHandler> lazy = sides.get(i);
            if (lazy == null) {
                lazy = LazyOptional.of(() -> new Handler(be, side));
                sides.set(i, lazy);
            }
            return lazy.cast();
        }

        void invalidate() {
            for (int i = 0; i < sides.size(); i++) {
                if (sides.get(i) != null) {
                    sides.get(i).invalidate();
                    sides.set(i, null);
                }
            }
        }
    }

    static final class Handler implements IGasHandler {
        private final BlockEntity be;
        private final Direction side;

        Handler(BlockEntity be, Direction side) {
            this.be = be;
            this.side = side;
        }

        private IFluidHandler fluids() {
            return be.m_58901_() ? null : be.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public GasStack getChemicalInTank(int tank) {
            return GasStack.EMPTY;
        }

        @Override
        public void setChemicalInTank(int tank, GasStack stack) {
        }

        @Override
        public long getTankCapacity(int tank) {
            IFluidHandler f = fluids();
            return f == null || f.getTanks() == 0 ? 0L : f.getTankCapacity(0);
        }

        @Override
        public boolean isValid(int tank, GasStack stack) {
            return tank == 0 && isOxygen(stack);
        }

        @Override
        public GasStack insertChemical(int tank, GasStack stack, Action action) {
            if (tank != 0 || !isOxygen(stack) || !CompatConfig.mekanismGasIntoAdAstra()) {
                return stack;
            }
            Fluid fluid = liquidOxygen();
            IFluidHandler f = fluids();
            if (f == null || fluid == Fluids.f_76191_) {
                return stack;
            }
            int amount = (int) Math.min(stack.getAmount(), Integer.MAX_VALUE);
            int filled = f.fill(new FluidStack(fluid, amount), action.toFluidAction());
            if (filled <= 0) {
                return stack;
            }
            return filled >= stack.getAmount() ? GasStack.EMPTY : new GasStack(stack, stack.getAmount() - filled);
        }

        @Override
        public GasStack extractChemical(int tank, long amount, Action action) {
            return GasStack.EMPTY;
        }
    }
}
