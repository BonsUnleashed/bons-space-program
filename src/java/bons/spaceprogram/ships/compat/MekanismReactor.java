package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.reactor.Reactor;
import java.util.UUID;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.util.HeatUtils;
import mekanism.generators.common.config.MekanismGeneratorsConfig;
import mekanism.generators.common.content.fission.FissionReactorMultiblockData;
import mekanism.generators.common.tile.fission.TileEntityFissionReactorPort;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

/**
 * 2.15.0: Mekanism Generators' fission reactor for the Steam Regulator. Works on the reactor's own tanks, so what the
 * Regulator moves is moved once and nothing is made or lost. Loaded only through ReactorPort.
 */
public record MekanismReactor(FissionReactorMultiblockData data) implements Reactor {
    /** Touches what this class needs of Mekanism once: throws a LinkageError if it changed shape. */
    public static boolean ready() {
        return HeatUtils.getWaterThermalEnthalpy() > 0.0 && MekanismGeneratorsConfig.generators != null
                && FissionReactorMultiblockData.MAX_DAMAGE > 0.0 && TileEntityFissionReactorPort.class != null;
    }

    public static Reactor of(BlockEntity be) {
        if (!(be instanceof TileEntityFissionReactorPort port)) {
            return null;
        }
        FissionReactorMultiblockData data = port.getMultiblock();
        return data != null && data.isFormed() && data.inventoryID != null ? new MekanismReactor(data) : null;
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
    public boolean boils() {
        return data.gasCoolantTank.isEmpty() && (data.heatedCoolantTank.isEmpty() || MekanismSteam.isSteam(data.heatedCoolantTank.getStack()));
    }

    @Override
    public long steam() {
        return data.heatedCoolantTank.getStored();
    }

    @Override
    public long steamCapacity() {
        return data.heatedCoolantTank.getCapacity();
    }

    @Override
    public long takeSteam(long most, boolean simulate) {
        return most <= 0L ? 0L : data.heatedCoolantTank.extract(most, Action.get(!simulate), AutomationType.INTERNAL).getAmount();
    }

    @Override
    public int water() {
        return data.fluidCoolantTank.getFluidAmount();
    }

    @Override
    public int waterCapacity() {
        return data.fluidCoolantTank.getCapacity();
    }

    @Override
    public int addWater(int most, boolean simulate) {
        return most <= 0 ? 0 : most - data.fluidCoolantTank.insert(new FluidStack(Fluids.f_76193_, most), Action.get(!simulate), AutomationType.INTERNAL).getAmount();
    }

    @Override
    public double temperature() {
        return data.heatCapacitor.getTemperature();
    }

    @Override
    public double burned() {
        return data.isActive() ? data.lastBurnRate : 0.0;
    }

    @Override
    public double rate() {
        return data.rateLimit;
    }

    @Override
    public double mostRate() {
        return data.getMaxBurnRate();
    }

    @Override
    public void rate(double mbPerTick) {
        data.setRateLimit(mbPerTick);
    }

    @Override
    public double steamPerFuel() {
        return MekanismGeneratorsConfig.generators.energyPerFissionFuel.get().doubleValue() * HeatUtils.getSteamEnergyEfficiency()
                / HeatUtils.getWaterThermalEnthalpy();
    }

    @Override
    public long fuel() {
        return data.fuelTank.getStored();
    }

    @Override
    public long fuelCapacity() {
        return data.fuelTank.getCapacity();
    }

    @Override
    public double waste() {
        return data.wasteTank.getCapacity() <= 0L ? 0.0 : data.wasteTank.getStored() / (double) data.wasteTank.getCapacity();
    }

    @Override
    public double damage() {
        return data.reactorDamage;
    }

    @Override
    public boolean active() {
        return data.isActive();
    }

    @Override
    public boolean locked() {
        return data.isForceDisabled();
    }

    @Override
    public void active(boolean on) {
        data.setActive(on);
    }
}