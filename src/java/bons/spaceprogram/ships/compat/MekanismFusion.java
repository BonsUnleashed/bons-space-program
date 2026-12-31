package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.reactor.Reactor;
import java.util.UUID;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.util.HeatUtils;
import mekanism.generators.common.config.MekanismGeneratorsConfig;
import mekanism.generators.common.content.fusion.FusionReactorMultiblockData;
import mekanism.generators.common.tile.fusion.TileEntityFusionReactorPort;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

/**
 * 2.17.0 (EN9): Mekanism Generators' fusion reactor for the Steam Regulator, on the reactor's own tanks as
 * {@link MekanismReactor}. Its rate is the injection rate, in steps of two. Two things of Mekanism shape it: without injection
 * the plasma cools and goes out, so the least is two; and the tanks shrink with the injection rate, what no longer fits being
 * destroyed, so the rate never falls below what holds the water that is in there. Loaded only through ReactorPort.
 */
public record MekanismFusion(FusionReactorMultiblockData data) implements Reactor {
    private static final int LEAST = 2;

    /** Touches what this class needs of Mekanism once: throws a LinkageError if it changed shape. */
    public static boolean ready() {
        return HeatUtils.getWaterThermalEnthalpy() > 0.0 && MekanismGeneratorsConfig.generators.fusionWaterPerInjection != null
                && FusionReactorMultiblockData.MAX_INJECTION > LEAST && TileEntityFusionReactorPort.class != null;
    }

    public static Reactor of(BlockEntity be) {
        if (!(be instanceof TileEntityFusionReactorPort port)) {
            return null;
        }
        FusionReactorMultiblockData data = port.getMultiblock();
        return data != null && data.isFormed() && data.inventoryID != null ? new MekanismFusion(data) : null;
    }

    @Override
    public UUID id() {
        return data.inventoryID;
    }

    @Override
    public boolean gone() {
        return !data.isFormed() || data.inventoryID == null;
    }

    @Override
    public boolean fusion() {
        return true;
    }

    @Override
    public boolean boils() {
        return true;
    }

    @Override
    public long steam() {
        return data.steamTank.getStored();
    }

    @Override
    public long steamCapacity() {
        return data.steamTank.getCapacity();
    }

    @Override
    public long takeSteam(long most, boolean simulate) {
        return most <= 0L ? 0L : data.steamTank.extract(most, Action.get(!simulate), AutomationType.INTERNAL).getAmount();
    }

    @Override
    public int water() {
        return data.waterTank.getFluidAmount();
    }

    /** What the Regulator fills it to: what still fits when the rate comes down again (a quarter of the tank at a high rate). */
    @Override
    public int waterCapacity() {
        long each = MekanismGeneratorsConfig.generators.fusionWaterPerInjection.get();
        return (int) Math.min(data.waterTank.getCapacity(), Math.max(LEAST * each, data.getInjectionRate() * each / 4L));
    }

    @Override
    public int addWater(int most, boolean simulate) {
        int fits = Math.min(most, waterCapacity() - water());
        return fits <= 0 ? 0 : fits - data.waterTank.insert(new FluidStack(Fluids.f_76193_, fits), Action.get(!simulate), AutomationType.INTERNAL).getAmount();
    }

    @Override
    public double temperature() {
        return data.getCaseTemp();
    }

    @Override
    public double burned() {
        return data.isBurning() ? data.getInjectionRate() : 0.0;
    }

    @Override
    public double rate() {
        return data.getInjectionRate();
    }

    @Override
    public double mostRate() {
        return FusionReactorMultiblockData.MAX_INJECTION;
    }

    @Override
    public void rate(double mbPerTick) {
        int each = Math.max(1, MekanismGeneratorsConfig.generators.fusionWaterPerInjection.get());
        long steam = Math.max(1L, MekanismGeneratorsConfig.generators.fusionSteamPerInjection.get());
        long holds = Math.max((water() + each - 1L) / each, (steam() + steam - 1L) / steam);
        int now = data.getInjectionRate();
        long next = Math.max(LEAST, 2L * (long) Math.ceil(mbPerTick / 2.0 - 1.0E-6));
        if (next < now) {
            next = Math.min(now, Math.max(next, holds + (holds & 1L)));
        }
        next = Math.min(FusionReactorMultiblockData.MAX_INJECTION, next);
        if (next != now) {
            data.setInjectionRate((int) next);
        }
    }

    /** What the casing gives the water; the rest of its heat goes to the thermocouples. */
    @Override
    public double steamPerFuel() {
        double water = MekanismGeneratorsConfig.generators.fusionWaterHeatingRatio.get();
        double casing = MekanismGeneratorsConfig.generators.fusionCasingThermalConductivity.get();
        return MekanismGeneratorsConfig.generators.energyPerFusionFuel.get().doubleValue() * HeatUtils.getSteamEnergyEfficiency()
                / HeatUtils.getWaterThermalEnthalpy() * water / Math.max(1.0E-9, water + casing);
    }

    /** How full it is, whichever way it is fed: mixed fuel, or deuterium and tritium (what there is as much of from both). */
    @Override
    public long fuel() {
        double apart = Math.min(share(data.deuteriumTank), share(data.tritiumTank));
        return Math.min(fuelCapacity(), data.fuelTank.getStored() + Math.round(apart * fuelCapacity()));
    }

    private static double share(mekanism.api.chemical.gas.IGasTank tank) {
        return tank.getCapacity() <= 0L ? 0.0 : tank.getStored() / (double) tank.getCapacity();
    }

    @Override
    public long fuelCapacity() {
        return data.fuelTank.getCapacity();
    }

    @Override
    public double waste() {
        return 0.0;
    }

    @Override
    public double damage() {
        return 0.0;
    }

    @Override
    public boolean active() {
        return data.isBurning();
    }

    @Override
    public boolean locked() {
        return false;
    }

    @Override
    public void active(boolean on) {
    }
}
