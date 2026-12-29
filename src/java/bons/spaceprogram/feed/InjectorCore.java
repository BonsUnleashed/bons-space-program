package bons.spaceprogram.feed;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;

/**
 * 2.8.4 (the owner 2026-12-19, "remove both dependencies"): the injector's fuel tank, energy store, burn, push, saved data and
 * goggle lines, shared by its two block entities: {@link FuelInjectorBlockEntity} (no Clockwork) and
 * {@link ClockworkInjectorBlockEntity} (with Clockwork: also a node of its gas network). Moved unchanged from 2.8.3's
 * FuelInjectorBlockEntity; the same NBT keys, so saved injectors keep their fuel and store.
 */
public final class InjectorCore {
    private final BlockEntity owner;
    final FluidTank tank;
    private final IFluidHandler fillOnly;
    final LazyOptional<IFluidHandler> fluidCap;
    int buffer;
    int lastOut;
    int lastHeatFe;
    private int syncCountdown;
    private int syncedOut = -1;
    private int syncedBuffer = -1;

    InjectorCore(BlockEntity owner) {
        this.owner = owner;
        this.tank = new FluidTank(4000, stack -> FeedConfig.fePerMb(stack) > 0) {
            @Override
            protected void onContentsChanged() {
                InjectorCore.this.owner.m_6596_();
            }
        };
        this.fillOnly = new IFluidHandler() {
            @Override
            public int getTanks() {
                return 1;
            }

            @Override
            public FluidStack getFluidInTank(int t) {
                return tank.getFluid();
            }

            @Override
            public int getTankCapacity(int t) {
                return tank.getCapacity();
            }

            @Override
            public boolean isFluidValid(int t, FluidStack stack) {
                return tank.isFluidValid(stack);
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                return tank.fill(resource, action);
            }

            @Override
            public FluidStack drain(FluidStack resource, FluidAction action) {
                return FluidStack.EMPTY;
            }

            @Override
            public FluidStack drain(int max, FluidAction action) {
                return FluidStack.EMPTY;
            }
        };
        this.fluidCap = LazyOptional.of(() -> fillOnly);
    }

    void burnFluid(int cap) {
        FluidStack fluid = tank.getFluid();
        if (fluid.isEmpty() || buffer >= cap) {
            return;
        }
        int fe = FeedConfig.fePerMb(fluid);
        if (fe <= 0) {
            return;
        }
        int mb = Math.min(Math.min(fluid.getAmount(), FeedConfig.maxFluidPerTick()), (Math.max(cap, fe) - buffer) / fe);   // 2.14.0: a small buffer_fe still takes one mB of a rich fuel
        if (mb > 0) {
            tank.drain(mb, IFluidHandler.FluidAction.EXECUTE);
            buffer += mb * fe;
        }
    }

    /**
     * Pushes stored energy into adjacent block entities that accept Forge Energy: first the space blocks (thrusters,
     * gyros, magnets, the rocket assembler of Bons Space Ships, or Starlance's), then, with power_any_neighbour on, every
     * other acceptor (Ad Astra's oxygen distributor, water pump, gravity normalizer, other mods' machines and cables), up
     * to max_output_fe_per_tick in all. The injector has no energy capability of its own, so nothing can push back into it.
     */
    int push(Level level, BlockPos self) {
        int out = 0;
        int max = FeedConfig.maxOutput();
        int passes = FeedConfig.powerAnyNeighbour() ? 2 : 1;
        for (int pass = 0; pass < passes; pass++) {
            for (Direction d : Direction.values()) {
                if (buffer <= 0 || out >= max) {
                    return out;
                }
                BlockEntity be = level.m_7702_(self.m_121945_(d));
                if (be == null || spaceBlock(be) != (pass == 0)
                        || (pass == 1 && FeedConfig.deniedNeighbour(be.m_58900_().m_60734_()))) {
                    continue;
                }
                IEnergyStorage es = be.getCapability(ForgeCapabilities.ENERGY, d.m_122424_()).orElse(null);
                if (es == null || !es.canReceive()) {
                    continue;
                }
                int given = es.receiveEnergy(Math.min(buffer, max - out), false);
                if (given > 0) {
                    buffer -= given;
                    out += given;
                }
            }
        }
        return out;
    }

    /** A block entity of the ships part (thrusters, gyro, drag and gravity inducers, magnet, rocket assembler). */
    private static boolean spaceBlock(BlockEntity be) {
        return be.getClass().getName().startsWith("bons.spaceprogram.ships.");
    }

    /** The 20-tick client sync: true when the shown output changed or the store moved by more than 64 FE. */
    boolean syncDue() {
        if (--syncCountdown <= 0) {
            syncCountdown = 20;
            if (lastOut != syncedOut || Math.abs(buffer - syncedBuffer) > 64) {
                syncedOut = lastOut;
                syncedBuffer = buffer;
                return true;
            }
        }
        return false;
    }

    void write(CompoundTag tag) {
        tag.m_128365_("FuelTank", tank.writeToNBT(new CompoundTag()));
        tag.m_128405_("BufferFE", buffer);
        tag.m_128405_("LastOutFE", lastOut);
        tag.m_128405_("LastHeatFE", lastHeatFe);
    }

    void read(CompoundTag tag) {
        tank.readFromNBT(tag.m_128469_("FuelTank"));
        buffer = tag.m_128451_("BufferFE");
        lastOut = tag.m_128451_("LastOutFE");
        lastHeatFe = tag.m_128451_("LastHeatFE");
    }

    void goggleLines(List<Component> lines) {
        FluidStack fluid = tank.getFluid();
        // 2.6.12 (space sweep 6 B12): translated lines (they were English text in the code), same wording and layout
        lines.add(Component.m_237113_("    ").m_7220_(Component.m_237115_("bons_space_program.goggles.fuel_injector")));
        lines.add(Component.m_237113_("    ").m_7220_(fluid.isEmpty()
                ? Component.m_237115_("bons_space_program.goggles.fuel_injector.fuel_empty")
                : Component.m_237110_("bons_space_program.goggles.fuel_injector.fuel", new Object[] {fluid.getAmount(), fluid.getDisplayName()})));
        lines.add(Component.m_237113_("    ").m_7220_(Component.m_237110_("bons_space_program.goggles.fuel_injector.stored",
                new Object[] {buffer, lastOut})));
        if (lastHeatFe > 0) {
            lines.add(Component.m_237113_("    ").m_7220_(Component.m_237110_("bons_space_program.goggles.fuel_injector.heat",
                    new Object[] {lastHeatFe})));
        }
    }
}
