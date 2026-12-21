package bons.spaceprogram.ships.block;

import java.util.function.IntSupplier;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * Receive-only Forge Energy buffer whose capacity is a config value read live (Starlance read it once per block entity,
 * so a config change needed a chunk reload). Capacity = one tick of full use, as Starlance: a feeder must push every tick.
 */
public final class EnergyBuffer implements IEnergyStorage {
    private final IntSupplier capacity;
    private final Runnable onChange;
    private int stored;

    public EnergyBuffer(IntSupplier capacity, Runnable onChange) {
        this.capacity = capacity;
        this.onChange = onChange;
    }

    public int capacity() {
        return Math.max(0, capacity.getAsInt());
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        int room = capacity() - stored;
        int accepted = Math.max(0, Math.min(maxReceive, room));
        if (!simulate && accepted > 0) {
            stored += accepted;
            onChange.run();
        }
        return accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return 0;
    }

    @Override
    public int getEnergyStored() {
        return stored;
    }

    @Override
    public int getMaxEnergyStored() {
        return capacity();
    }

    @Override
    public boolean canExtract() {
        return false;
    }

    @Override
    public boolean canReceive() {
        return capacity() > 0;
    }

    public int stored() {
        return stored;
    }

    /** Set the stored amount (load / use), clamped to [0, capacity] once a capacity exists. */
    public void set(int value) {
        int cap = capacity();
        int v = Math.max(0, cap > 0 ? Math.min(value, cap) : value);
        if (v != stored) {
            stored = v;
            onChange.run();
        }
    }

    /**
     * Pay for {@code fraction} (0..1) of one tick at full use. Returns the share (0..1) of the request that was paid:
     * 1 when free (capacity 0) or fully paid, less when the buffer ran short (Starlance's rule: scale down, empty the buffer).
     */
    public double pay(double fraction) {
        int cap = capacity();
        if (cap <= 0 || fraction <= 0.0) {
            return 1.0;
        }
        double need = fraction * cap;
        if (stored <= 0) {
            return 0.0;
        }
        if (need > stored) {
            double share = stored / need;
            set(0);
            return share;
        }
        set((int) (stored - need));
        return 1.0;
    }
}
