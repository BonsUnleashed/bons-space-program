package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ship.ForceSource;
import bons.spaceprogram.ships.ship.ShipForces;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Base of every block entity that pushes its ship: keeps its {@link ForceSource} registered with the ship it sits on
 * (re-checked every server tick: one ship lookup when unchanged, and it heals itself after a jump or reload, which give
 * the block a new ship object) and takes it off again when removed or unloaded. Only the block entity itself ever removes
 * its source, so it is put once per ship object instead of every tick. Client sync goes through {@link #syncTag} /
 * {@link #readSync}, sent only when asked.
 */
public abstract class ShipBlockEntity extends BlockEntity {
    private LoadedServerShip registeredShip;
    private ShipForces registeredWith;
    /** Set by a computer thread after it changed a volatile setting; the next server tick saves and syncs it. */
    private volatile boolean computerChanged;

    protected ShipBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Any thread: a setting changed; the server tick takes it up (Starlance saved and synced from the computer thread). */
    protected final void computerChanged() {
        computerChanged = true;
    }

    protected final boolean computerPending() {
        return computerChanged;
    }

    /** Server thread: true once per computer change. */
    protected final boolean takeComputerChange() {
        if (!computerChanged) {
            return false;
        }
        computerChanged = false;
        return true;
    }

    /**
     * Mark the chunk unsaved after a stock change (energy, fuel), every tick while a ship flies: setChanged's neighbour
     * notifications are for comparators, and none of these blocks gives a comparator signal.
     */
    public final void markUnsaved() {
        if (f_58857_ != null) {
            f_58857_.m_151543_(f_58858_);
        }
    }

    /** The force source of this block (null if it never pushes). */
    protected abstract ForceSource source();

    /** Register with the ship this block is on; returns that ship's forces, or null when not on a ship. */
    protected final ShipForces keepRegistered(ServerLevel level) {
        return keepRegistered(VSGameUtilsKt.getLoadedShipManagingPos(level, f_58858_));
    }

    /** As {@link #keepRegistered(ServerLevel)} for a caller that has just looked up the ship of this block. */
    protected final ShipForces keepRegistered(LoadedServerShip ship) {
        if (ship == registeredShip && (ship == null) == (registeredWith == null)) {
            return registeredWith;
        }
        ShipForces forces = ship == null ? null : ShipForces.of(ship);
        ForceSource source = source();
        if (forces != registeredWith && registeredWith != null && source != null) {
            registeredWith.remove(f_58858_, source);
        }
        registeredShip = ship;
        registeredWith = forces;
        if (forces != null && source != null) {
            forces.put(f_58858_, source);
        }
        return forces;
    }

    protected final boolean onShip() {
        return registeredWith != null;
    }

    /**
     * 2.6.12 (space sweep 6 B3): this block's force source was replaced (a thruster turned in place): put the new one on
     * the ship in place of the old (the ship holds one source per block position, and keepRegistered only puts again when
     * the ship object changes).
     */
    protected final void sourceReplaced() {
        ForceSource s = source();
        if (registeredWith != null && s != null) {
            registeredWith.put(f_58858_, s);
        }
    }

    private void unregister() {
        if (registeredWith != null && source() != null) {
            registeredWith.remove(f_58858_, source());
        }
        registeredWith = null;
        registeredShip = null;
    }

    @Override
    public void m_7651_() {
        super.m_7651_();
        unregister();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unregister();
    }

    /** What the client needs (empty by default). */
    protected void syncTag(CompoundTag tag) {
    }

    /** Apply what {@link #syncTag} wrote (client). */
    protected void readSync(CompoundTag tag) {
    }

    @Override
    public CompoundTag m_5995_() {
        CompoundTag tag = new CompoundTag();
        syncTag(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> m_58483_() {
        return ClientboundBlockEntityDataPacket.m_195640_(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        readSync(tag);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt) {
        CompoundTag tag = pkt.m_131708_();
        if (tag != null) {
            readSync(tag);
        }
    }

    /** Send {@link #syncTag} to the players tracking this block (server side). */
    protected final void sendSync() {
        if (f_58857_ != null && !f_58857_.f_46443_) {
            f_58857_.m_7260_(f_58858_, m_58900_(), m_58900_(), 2);
        }
    }
}
