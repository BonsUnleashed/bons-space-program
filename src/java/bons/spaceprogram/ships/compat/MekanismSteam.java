package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.block.ThrusterBlockEntity;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.chemical.gas.IGasHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.util.LazyOptional;

/**
 * The nuclear thrusters' steam input (2.6.1, C8): Mekanism's gas capability (looked up by type, as MekanismOxygen does)
 * with one tank that takes only mekanism:steam into the thruster group's own steam store, so a fission reactor port set
 * to output coolant, or any pressurized tube, feeds it. It never gives steam back. Loaded only through
 * bons.spaceprogram.ships.block.SteamPort, which checks that Mekanism is installed first.
 */
public final class MekanismSteam {
    static final Capability<IGasHandler> GAS = CapabilityManager.get(new CapabilityToken<>() {
    });
    private static final ResourceLocation STEAM = new ResourceLocation("mekanism", "steam");
    private static Gas steam;

    private MekanismSteam() {
    }

    /** Touches the Mekanism API once (SteamPort's check): throws a LinkageError if it changed shape. */
    public static boolean ready() {
        return GAS != null && GasStack.EMPTY != null;
    }

    public static boolean isGas(Capability<?> cap) {
        return cap == GAS;
    }

    public static LazyOptional<?> handler(ThrusterBlockEntity be) {
        return LazyOptional.of(() -> new Handler(be));
    }

    static boolean isSteam(GasStack stack) {
        return stack != null && !stack.isEmpty() && STEAM.equals(stack.getTypeRegistryName());
    }

    private static Gas steam() {
        Gas g = steam;
        if (g == null) {
            g = MekanismAPI.gasRegistry().getValue(STEAM);
            steam = g;
        }
        return g;
    }

    static final class Handler implements IGasHandler {
        private final ThrusterBlockEntity be;

        Handler(ThrusterBlockEntity be) {
            this.be = be;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public GasStack getChemicalInTank(int tank) {
            long n = tank == 0 ? be.groupSteam() : 0L;
            Gas g = n > 0 ? steam() : null;
            return g == null ? GasStack.EMPTY : new GasStack(g, n);
        }

        @Override
        public void setChemicalInTank(int tank, GasStack stack) {
        }

        @Override
        public long getTankCapacity(int tank) {
            return tank == 0 ? be.groupSteamCapacity() : 0L;
        }

        @Override
        public boolean isValid(int tank, GasStack stack) {
            return tank == 0 && isSteam(stack);
        }

        @Override
        public GasStack insertChemical(int tank, GasStack stack, Action action) {
            if (tank != 0 || !isSteam(stack) || be.m_58901_()) {
                return stack;
            }
            long took = be.receiveSteam(stack.getAmount(), action.simulate());
            if (took <= 0) {
                return stack;
            }
            return took >= stack.getAmount() ? GasStack.EMPTY : new GasStack(stack, stack.getAmount() - took);
        }

        @Override
        public GasStack extractChemical(int tank, long amount, Action action) {
            return GasStack.EMPTY;
        }
    }
}
