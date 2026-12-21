package bons.spaceprogram.feed;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;

/**
 * The injector's block entity WITHOUT Clockwork. Burns configured liquid fuels into its energy store and pushes the energy
 * into adjacent acceptors, exactly as with Clockwork ({@link InjectorCore}); only the gas-heat path, which needs
 * Clockwork's ducts, is absent.
 *
 * <p>2.8.9 (the owner 2026-12-19, "remove the create dependency"): a vanilla block entity (2.8.4 extended Create's
 * SmartBlockEntity), so the injector works without Create. What Create gave it is here in vanilla terms: the server tick
 * ({@link FuelInjectorBlock}'s ticker), the client sync ({@link #sendData}, the update tag and packet: the same NBT keys) and,
 * with Create installed, the goggle lines through the subclass {@link GoggleInjectorBlockEntity}.
 */
public class FuelInjectorBlockEntity extends BlockEntity {
    protected final InjectorCore core;

    public FuelInjectorBlockEntity(BlockPos pos, BlockState state) {
        super(BonsThrusterFeed.INJECTOR_BE.get(), pos, state);
        this.core = new InjectorCore(this);
    }

    /** The server tick: burn fuel into the store, push it into neighbours, save and sync. Public: the test fixture calls it. */
    public void tick() {
        Level level = this.f_58857_;
        if (level == null || level.f_46443_) {
            return;
        }
        int cap = FeedConfig.bufferFe();
        int before = core.buffer;
        core.burnFluid(cap);
        core.lastHeatFe = 0;
        core.lastOut = core.push(level, this.f_58858_);
        if (core.buffer != before) {
            m_6596_();
        }
        if (core.syncDue()) {
            sendData();
        }
    }

    /** What Create's SyncedBlockEntity.sendData did: the clients get this block entity's update tag (flags 2 | 4 | 16). */
    protected void sendData() {
        Level level = this.f_58857_;
        if (level != null && !level.f_46443_) {
            level.m_7260_(this.f_58858_, m_58900_(), m_58900_(), 2 | 4 | 16);
        }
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
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        core.write(tag);
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        core.read(tag);
    }

    /** The client copy (goggles, Jade) carries the tank, the store and the last output, as with Create. */
    @Override
    public CompoundTag m_5995_() {
        return m_187482_();
    }

    @Override
    public Packet<ClientGamePacketListener> m_58483_() {
        return ClientboundBlockEntityDataPacket.m_195640_(this);
    }
}
