package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.reactor.GasPort;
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
 * to output coolant, or any pressurized tube, feeds it. 2.15.0 (the closed cycle): the Steam Regulator uses it too, and an
 * engine gives its spent steam to a tube that leads back to one; any other tube set to pull draws it out. Loaded only through bons.spaceprogram.ships.block.SteamPort and
 * ships.reactor.ReactorPort, which check that Mekanism is installed first.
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

    public static LazyOptional<?> handler(GasPort port) {
        return LazyOptional.of(() -> new Handler(port));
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

    /** 2.15.0: give live steam to whatever takes gas at that side of {@code be}; returns what it took. */
    public static long push(net.minecraft.world.level.block.entity.BlockEntity be, net.minecraft.core.Direction side, long amount, boolean simulate) {
        IGasHandler h = amount <= 0L ? null : be.getCapability(GAS, side).orElse(null);
        Gas g = h == null ? null : steam();
        return g == null ? 0L : amount - h.insertChemical(new GasStack(g, amount), Action.get(!simulate)).getAmount();
    }

    /** 2.15.0: give spent steam to the tube {@code be} at its side; returns what it took. */
    public static long pushSpent(net.minecraft.world.level.block.entity.BlockEntity be, net.minecraft.core.Direction side, long amount) {
        IGasHandler h = amount <= 0L ? null : be.getCapability(GAS, side).orElse(null);
        return h == null ? 0L : amount - h.insertChemical(new GasStack(MekanismGases.SPENT_STEAM.get(), amount), Action.EXECUTE).getAmount();
    }

    /** Tank 0: live steam, in only. Tank 1: spent steam, in at the Steam Regulator, out at an engine. */
    record Handler(GasPort port) implements IGasHandler {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public GasStack getChemicalInTank(int tank) {
            long n = tank == 0 ? port.steam() : tank == 1 ? port.spent() : 0L;
            Gas g = n <= 0L ? null : tank == 0 ? steam() : MekanismGases.SPENT_STEAM.get();
            return g == null ? GasStack.EMPTY : new GasStack(g, n);
        }

        @Override
        public void setChemicalInTank(int tank, GasStack stack) {
        }

        @Override
        public long getTankCapacity(int tank) {
            return tank == 0 ? port.steamCapacity() : tank == 1 ? port.spentCapacity() : 0L;
        }

        @Override
        public boolean isValid(int tank, GasStack stack) {
            return tank == 0 ? isSteam(stack) : tank == 1 && port.takesSpent() && isSpent(stack);
        }

        @Override
        public GasStack insertChemical(int tank, GasStack stack, Action action) {
            if (stack.isEmpty() || !isValid(tank, stack) || port.gone()) {
                return stack;
            }
            long took = tank == 0 ? port.takeSteam(stack.getAmount(), action.simulate()) : port.takeSpent(stack.getAmount(), action.simulate());
            if (took <= 0) {
                return stack;
            }
            return took >= stack.getAmount() ? GasStack.EMPTY : new GasStack(stack, stack.getAmount() - took);
        }

        @Override
        public GasStack extractChemical(int tank, long amount, Action action) {
            long gave = tank != 1 || amount <= 0L || port.gone() ? 0L : port.giveSpent(amount, action.simulate());
            return gave <= 0L ? GasStack.EMPTY : new GasStack(MekanismGases.SPENT_STEAM.get(), gave);
        }
    }

    private static boolean isSpent(GasStack stack) {
        return stack.getType() == MekanismGases.SPENT_STEAM.get();
    }
}
