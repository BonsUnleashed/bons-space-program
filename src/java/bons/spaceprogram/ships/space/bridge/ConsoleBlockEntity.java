package bons.spaceprogram.ships.space.bridge;

import bons.spaceprogram.ships.space.Bridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.8.10 (B8): a Bridge Console. Consoles side by side, facing the same way, are one display; the leftmost (as the crew
 * sees it) draws all of it. Almost everything on it is read on the client; the server adds {@link Bridge#instruments}
 * for a row of four or more while somebody is near. Nothing is saved with the chunk.
 */
public final class ConsoleBlockEntity extends BlockEntity {
    /** A longer row starts a second display. */
    public static final int LONGEST = 8;
    /** From this width on the row has a status cell. */
    public static final int STATUS_FROM = 4;
    private static final int EVERY = 60;
    /** 2.15.0 (ND2): a reactor aboard is looked at more often. */
    private static final int REACTOR_EVERY = 20;
    private static final double NEAR = 24.0;
    private CompoundTag status = new CompoundTag();
    private boolean placedBefore;
    /** The client renderer's own state for this block (never touched here). */
    public Object view;

    public ConsoleBlockEntity(BlockPos pos, BlockState state) {
        super(Bridge.ENTITY.get(), pos, state);
    }

    /** Made for a console from before 2.8.10: it has no front yet. */
    public void placedBefore() {
        placedBefore = true;
    }

    public CompoundTag status() {
        return status;
    }

    /** Toward the crew's left when they stand in front of the screen. */
    public static Direction left(Direction facing) {
        return facing.m_122427_();
    }

    /** Toward the crew's right. */
    public static Direction right(Direction facing) {
        return facing.m_122428_();
    }

    /**
     * How many consoles this one draws for: 0 when a console further left does, else the length of the row from here.
     * {@code at} holds a console.
     */
    public static int width(BlockGetter level, BlockPos at, BlockState state) {
        Direction facing = state.m_61143_(Bridge.FACING);
        int before = 0;
        while (before < 64 && same(level, at.m_5484_(left(facing), before + 1), facing)) {
            before++;
        }
        if (before % LONGEST != 0) {
            return 0;
        }
        int width = 1;
        while (width < LONGEST && same(level, at.m_5484_(right(facing), width), facing)) {
            width++;
        }
        return width;
    }

    private static boolean same(BlockGetter level, BlockPos pos, Direction facing) {
        if (level instanceof Level l && !l.m_46749_(pos)) {
            return false;   // never load a chunk for this
        }
        BlockState s = level.m_8055_(pos);
        return s.m_60713_(Bridge.BLOCK.get()) && s.m_61143_(Bridge.FACING) == facing;
    }

    public void serverTick(ServerLevel level) {
        if (placedBefore) {
            placedBefore = false;
            findFront(level);
            return;
        }
        long turn = Math.floorMod(level.m_46467_() + f_58858_.m_121878_(), EVERY);
        if (turn != 0 && (turn % REACTOR_EVERY != 0 || !status.m_128441_("reactor"))) {
            return;
        }
        if (width(level, f_58858_, m_58900_()) < STATUS_FROM || !somebodyNear(level)) {
            return;
        }
        CompoundTag now = turn == 0 ? Bridge.instruments(level, f_58858_) : Bridge.withReactor(status.m_6426_(), level, f_58858_);
        if (!now.equals(status)) {
            status = now;
            level.m_7260_(f_58858_, m_58900_(), m_58900_(), 2);
        }
    }

    /** An old console faces north by default; when that side is walled in, take the first open side instead. */
    private void findFront(ServerLevel level) {
        BlockState state = m_58900_();
        if (state.m_61143_(Bridge.FACING) != Direction.NORTH || open(level, Direction.NORTH)) {
            return;
        }
        for (Direction d : new Direction[] {Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            if (open(level, d)) {
                level.m_7731_(f_58858_, state.m_61124_(Bridge.FACING, d), 3);
                return;
            }
        }
    }

    private boolean open(ServerLevel level, Direction d) {
        BlockPos p = f_58858_.m_121945_(d);
        return level.m_46749_(p) && level.m_8055_(p).m_60812_(level, p).m_83281_();
    }

    private boolean somebodyNear(ServerLevel level) {
        Vector3d at = new Vector3d(f_58858_.m_123341_() + 0.5, f_58858_.m_123342_() + 0.5, f_58858_.m_123343_() + 0.5);
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, f_58858_);
        if (ship != null) {
            ship.getTransform().getShipToWorld().transformPosition(at);
        }
        for (ServerPlayer p : level.m_6907_()) {
            if (p.m_20275_(at.x, at.y, at.z) < NEAR * NEAR) {
                return true;
            }
        }
        return false;
    }

    @Override
    public CompoundTag m_5995_() {
        CompoundTag tag = new CompoundTag();
        tag.m_128365_("status", status.m_6426_());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> m_58483_() {
        return ClientboundBlockEntityDataPacket.m_195640_(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        status = tag.m_128469_("status");
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet) {
        if (packet.m_131708_() != null) {
            handleUpdateTag(packet.m_131708_());
        }
    }

    /** Room for the row and the globe above it. */
    @Override
    public AABB getRenderBoundingBox() {
        double r = LONGEST;
        return new AABB(f_58858_.m_123341_() - r, f_58858_.m_123342_(), f_58858_.m_123343_() - r,
                f_58858_.m_123341_() + 1 + r, f_58858_.m_123342_() + 2.0, f_58858_.m_123343_() + 1 + r);
    }
}
