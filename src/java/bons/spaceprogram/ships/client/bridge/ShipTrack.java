package bons.spaceprogram.ships.client.bridge;

import bons.spaceprogram.ships.client.EnginePlumes;
import bons.spaceprogram.ships.space.SpaceWorlds;
import bons.spaceprogram.ships.space.WorldInfo;
import java.util.ArrayDeque;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.8.10 (B8): where a console or table is and how it moves, worked out from the drawn frames alone: its place in the
 * world, its speed (over at least four ticks, smoothed; a jump between worlds starts over), its ship's attitude and the
 * way it has come. Works the same on the ground, where everything stands still.
 */
final class ShipTrack {
    private static final double SAMPLE_TICKS = 4.0;
    private static final double JUMP = 3000.0;   // blocks a second: faster than any ship, so it was a jump
    private static final int TRAIL = 90;
    private static final double TRAIL_STEP = 60.0;
    final Vector3d pos = new Vector3d();
    final Vector3d vel = new Vector3d();
    /** Ship to world. */
    final Quaterniond rot = new Quaterniond();
    final ArrayDeque<Vector3d> trail = new ArrayDeque<>();
    boolean onShip;
    WorldInfo info;
    /** 2.19.0 (DS6): the bearings this ship's crew (or this base's) has taken, null = none, and the world they count in. */
    bons.spaceprogram.frontier.bearing.Plot plot;
    String space;
    /** Game time with the part of the tick, in ticks. */
    double time;
    private final Vector3d sampled = new Vector3d();
    private double sampledAt = Double.NaN;
    private ResourceKey<Level> world;

    void update(ClientLevel level, BlockPos at, double x, double y, double z, float partial) {
        pos.set(at.m_123341_() + x, at.m_123342_() + y, at.m_123343_() + z);
        ClientShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, at);
        onShip = ship != null;
        if (ship != null) {
            ship.getRenderTransform().getShipToWorld().transformPosition(pos);
            rot.set(ship.getRenderTransform().getShipToWorldRotation());
        } else {
            rot.identity();
        }
        info = SpaceWorlds.of(level);
        space = level.m_46472_().m_135782_().toString();
        plot = info.hasPlanets() ? bons.spaceprogram.frontier.bearing.Plots.of(level, ship == null ? -1L : ship.getId(), at) : null;
        time = level.m_46467_() + partial;
        if (!level.m_46472_().equals(world)) {
            world = level.m_46472_();
            trail.clear();
            sampledAt = Double.NaN;
        }
        double clock = EnginePlumes.ticks() + partial;   // a server behind its time sets the game's own clock back every second
        double ticks = clock - sampledAt;
        if (Double.isNaN(sampledAt) || Math.abs(ticks) > 60.0) {
            sampled.set(pos);
            sampledAt = clock;
            vel.zero();
            trail.clear();
        } else if (ticks >= SAMPLE_TICKS) {
            Vector3d v = new Vector3d(pos).sub(sampled).mul(20.0 / ticks);
            sampled.set(pos);
            sampledAt = clock;
            if (v.length() > JUMP) {
                vel.zero();
                trail.clear();
            } else {
                vel.lerp(v, 0.45);
            }
            if (trail.isEmpty() || trail.peekLast().distance(pos) > TRAIL_STEP) {
                trail.addLast(new Vector3d(pos));
                if (trail.size() > TRAIL) {
                    trail.removeFirst();
                }
            }
        }
    }

    double speed() {
        double s = vel.length();
        return s < 0.05 ? 0.0 : s;
    }
}
