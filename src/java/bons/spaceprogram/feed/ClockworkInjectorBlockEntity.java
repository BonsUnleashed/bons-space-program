package bons.spaceprogram.feed;

import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import org.valkyrienskies.clockwork.ClockworkMod;
import org.valkyrienskies.clockwork.util.kelvin.KNodeBlockEntity;
import org.valkyrienskies.kelvin.api.DuctNetwork;
import org.valkyrienskies.kelvin.api.DuctNodePos;

/**
 * The injector's block entity WITH Clockwork (2.8.4: was FuelInjectorBlockEntity; only {@link ClockworkFeed} names it, and
 * only when vs_clockwork is loaded). Burns configured liquid fuels and harvests Kelvin heat into an internal energy
 * buffer, and pushes that energy into adjacent energy acceptors (see {@link InjectorCore}). Extends Clockwork's
 * KNodeBlockEntity so the Kelvin node is saved, restored after a restart and shown on Create's goggles like Clockwork's own
 * machines. Behaviour, tick order and saved data are those of 2.8.3's FuelInjectorBlockEntity.
 */
public class ClockworkInjectorBlockEntity extends KNodeBlockEntity {
    private final InjectorCore core;
    /**
     * 2.5.1 (space sweep 4 review): after Kelvin failed, the game time from which it is asked again. 2.4.x latched a flag
     * instead, so one failure stopped the heat for good, silently, until the block was reloaded.
     */
    private long kelvinRetryAt;
    private static final int KELVIN_RETRY_TICKS = 200;
    private static boolean kelvinFailureLogged;

    public ClockworkInjectorBlockEntity(BlockPos pos, BlockState state) {
        super(BonsThrusterFeed.INJECTOR_BE.get(), pos, state);
        this.core = new InjectorCore(this);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    @Override
    public void tick() {
        super.tick();
        Level level = this.f_58857_;
        if (level == null || level.f_46443_) {
            return;
        }
        int cap = FeedConfig.bufferFe();
        int before = core.buffer;
        core.burnFluid(cap);
        core.lastHeatFe = FeedConfig.kelvin() && level.m_46467_() >= kelvinRetryAt ? harvestHeat(cap) : 0;
        core.lastOut = core.push(level, this.f_58858_);
        // 2.6.17 (bug sweep 2026-11-22, hardening): heat and the push change the buffer too; Clockwork's lazy tick marks the
        // chunk every 10 ticks only while the Kelvin node exists, so mark it here as well (no change in practice otherwise)
        if (core.buffer != before) {
            m_6596_();
        }
        if (core.syncDue()) {
            sendData();
        }
    }

    /** Clockwork's gas engine model: take heat from this node's gas, more the hotter it is, never below min_temperature. */
    private int harvestHeat(int cap) {
        try {
            return harvestHeatFrom(ClockworkMod.getKelvin(this.f_58857_), cap);
        } catch (RuntimeException e) {
            // 2.5.1: the whole exchange with Kelvin is guarded and tried again in 10 s; the first failure is logged once
            kelvinRetryAt = this.f_58857_.m_46467_() + KELVIN_RETRY_TICKS;
            if (!kelvinFailureLogged) {
                kelvinFailureLogged = true;
                org.apache.logging.log4j.LogManager.getLogger("Bons Space Program").warn(
                        "Bons Space Program [feed]: Clockwork's gas network did not answer a fuel injector ({}); it tries again every {} s",
                        e.toString(), KELVIN_RETRY_TICKS / 20);
            }
            return 0;
        }
    }

    private int harvestHeatFrom(DuctNetwork<?> kelvin, int cap) {
        DuctNodePos pos = getDuctNodePosition();
        if (kelvin.getNodeAt(pos) == null) {
            return 0;
        }
        double t = kelvin.getTemperatureAt(pos);
        double lo = FeedConfig.kelvinMinTemperature();
        double hi = Math.max(lo + 1.0, FeedConfig.kelvinFullTemperature());
        double fePerJ = FeedConfig.kelvinFePerJoule();
        if (t <= lo || fePerJ <= 0) {
            return 0;
        }
        double efficiency = Math.min(1.0, (t - lo) / (hi - lo));
        double usable = kelvin.getHeatEnergy(pos) * (1.0 - lo / t);
        double joules = Math.min(Math.min(usable, FeedConfig.kelvinMaxDrain() * efficiency), (cap - core.buffer) / fePerJ);
        int fe = (int) Math.floor(joules * fePerJ);
        if (fe <= 0) {
            return 0;
        }
        kelvin.modHeatEnergy(pos, -fe / fePerJ);
        core.buffer += fe;
        return fe;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return core.fluidCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        core.fluidCap.invalidate();
    }

    @Override
    protected void write(CompoundTag tag, boolean clientPacket) {
        core.write(tag);
        super.write(tag, clientPacket);
    }

    @Override
    protected void read(CompoundTag tag, boolean clientPacket) {
        core.read(tag);
        super.read(tag, clientPacket);
    }

    // raw List: overrides both Create's IHaveGoggleInformation (List<Component>) and Clockwork's Kotlin override
    // (List<? extends Component>), which javac cannot reconcile with either parameterized form
    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public boolean addToGoggleTooltip(List tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        core.goggleLines((List<Component>) tooltip);
        return true;
    }
}
