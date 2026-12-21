package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ship.DragSource;
import bons.spaceprogram.ships.ship.ForceSource;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Drag inducer: on while any neighbour powers it (or while a computer says so in peripheral mode). */
public class DragInducerBlockEntity extends ShipBlockEntity {
    private volatile boolean enabled;
    private volatile boolean peripheralMode;
    private boolean redstoneDirty = true;
    private final DragSource source = new DragSource();

    public DragInducerBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.DRAG_INDUCER_BE.get(), pos, state);
    }

    @Override
    protected ForceSource source() {
        return source;
    }

    void neighborChanged() {
        if (!peripheralMode) {
            redstoneDirty = true;
        }
    }

    void serverTick(ServerLevel level) {
        if (takeComputerChange()) {
            m_6596_();
            sendSync();
            if (!peripheralMode) {
                redstoneDirty = true;
            }
        }
        if (redstoneDirty) {
            redstoneDirty = false;
            if (!peripheralMode) {
                boolean on = level.m_277086_(f_58858_) > 0;
                if (on != enabled) {
                    enabled = on;
                    m_6596_();
                    sendSync();
                }
            }
        }
        source.setOn(enabled);
        keepRegistered(level);
    }

    public boolean enabled() {
        return enabled;
    }

    /** Any thread (computers); saved and synced on the next tick. */
    public void setEnabled(boolean on) {
        if (on != enabled) {
            enabled = on;
            computerChanged();
        }
    }

    public boolean peripheralMode() {
        return peripheralMode;
    }

    /** Any thread (computers); turning it off hands control back to redstone on the next tick. */
    public void setPeripheralMode(boolean on) {
        if (on != peripheralMode) {
            peripheralMode = on;
            computerChanged();
        }
    }

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128379_("Enabled", enabled);
        tag.m_128379_("PeripheralMode", peripheralMode);
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        enabled = tag.m_128471_("Enabled");
        peripheralMode = tag.m_128471_("PeripheralMode");
        source.setOn(enabled);
        redstoneDirty = true;
    }

    @Override
    protected void syncTag(CompoundTag tag) {
        tag.m_128379_("Enabled", enabled);
    }

    @Override
    protected void readSync(CompoundTag tag) {
        enabled = tag.m_128471_("Enabled");
    }
}
