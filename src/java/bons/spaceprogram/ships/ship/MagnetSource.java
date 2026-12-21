package bons.spaceprogram.ships.ship;

import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.PhysShip;

/** A magnet's two pole forces (world frame) and where they act (relative to the centre of mass, ship axes). */
public final class MagnetSource implements ForceSource {
    private record Forces(Vector3dc front, Vector3dc frontPos, Vector3dc back, Vector3dc backPos) {
    }

    private volatile Forces forces;

    /** Server thread: publish new forces (an immutable copy; nothing is replaced while they stay the same). */
    public void set(Vector3dc front, Vector3dc frontPos, Vector3dc back, Vector3dc backPos) {
        Forces f = forces;
        if (f != null && f.front.equals(front.x(), front.y(), front.z()) && f.frontPos.equals(frontPos.x(), frontPos.y(), frontPos.z())
                && f.back.equals(back.x(), back.y(), back.z()) && f.backPos.equals(backPos.x(), backPos.y(), backPos.z())) {
            return;
        }
        forces = new Forces(new Vector3d(front), new Vector3d(frontPos), new Vector3d(back), new Vector3d(backPos));
    }

    public void clear() {
        forces = null;
    }

    @Override
    public void apply(PhysShip ship, double dt) {
        Forces f = forces;
        if (f == null) {
            return;
        }
        if (f.front.lengthSquared() > 0.0) {
            ship.applyWorldForceToBodyPos(f.front, f.frontPos);
        }
        if (f.back.lengthSquared() > 0.0) {
            ship.applyWorldForceToBodyPos(f.back, f.backPos);
        }
    }
}
