package bons.spaceprogram.ships.space.bridge;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** 2.8.10 (B8): the star map table's one setting (whole system, or the neighbourhood of the nearest planet) and its group. */
public final class StarMapBlockEntity extends BlockEntity {
    /** The largest projection is that of three by three tables. */
    public static final double LARGEST = 3.0;
    private static final int MOST = 64;
    private boolean near;
    /** The client renderer's own state for this block (never touched here). */
    public Object view;

    public StarMapBlockEntity(BlockPos pos, BlockState state) {
        super(StarMapTable.ENTITY.get(), pos, state);
    }

    public boolean near() {
        return near;
    }

    boolean toggle() {
        near = !near;
        m_6596_();
        f_58857_.m_7260_(f_58858_, m_58900_(), m_58900_(), 2);
        return near;
    }

    /**
     * Tables side by side: the one that draws (lowest z, then x), the middle of their bounding box, and the edge of a
     * square with as many tables (at most {@link #LARGEST}).
     */
    public record Cluster(BlockPos first, double x, double z, double side) {
    }

    public static Cluster cluster(Level level, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        seen.add(from);
        next.add(from);
        BlockPos first = from;
        int x0 = from.m_123341_();
        int x1 = x0;
        int z0 = from.m_123343_();
        int z1 = z0;
        while (!next.isEmpty() && seen.size() < MOST) {
            BlockPos p = next.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = p.m_121945_(d);
                if (seen.contains(q) || !level.m_46749_(q) || !level.m_8055_(q).m_60713_(StarMapTable.BLOCK.get())) {
                    continue;
                }
                seen.add(q);
                next.add(q);
                if (q.m_123343_() < first.m_123343_() || q.m_123343_() == first.m_123343_() && q.m_123341_() < first.m_123341_()) {
                    first = q;
                }
                x0 = Math.min(x0, q.m_123341_());
                x1 = Math.max(x1, q.m_123341_());
                z0 = Math.min(z0, q.m_123343_());
                z1 = Math.max(z1, q.m_123343_());
            }
        }
        return new Cluster(first, (x0 + x1 + 1) / 2.0, (z0 + z1 + 1) / 2.0, Math.min(LARGEST, Math.sqrt(seen.size())));
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        near = tag.m_128471_("near");
    }

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128379_("near", near);
    }

    @Override
    public CompoundTag m_5995_() {
        CompoundTag tag = new CompoundTag();
        tag.m_128379_("near", near);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> m_58483_() {
        return ClientboundBlockEntityDataPacket.m_195640_(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        near = tag.m_128471_("near");
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet) {
        if (packet.m_131708_() != null) {
            handleUpdateTag(packet.m_131708_());
        }
    }

    /** Room for the projection over a group of tables. */
    @Override
    public AABB getRenderBoundingBox() {
        double r = 5.0;
        return new AABB(f_58858_.m_123341_() - r, f_58858_.m_123342_(), f_58858_.m_123343_() - r,
                f_58858_.m_123341_() + 1 + r, f_58858_.m_123342_() + 4.0, f_58858_.m_123343_() + 1 + r);
    }
}
