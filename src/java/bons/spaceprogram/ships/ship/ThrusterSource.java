package bons.spaceprogram.ships.ship;

import bons.spaceprogram.ships.ShipsConfig;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.PhysShip;

/**
 * One thruster block: pushes along its facing (ship axes) with {@link #throttle} newtons, at the block (POSITION mode:
 * off-centre thrusters also turn the ship) or at the centre of mass (GLOBAL mode). The direction always turns with the
 * ship, as in Starlance. Thrusters of a ship are summed first ({@link Total}) so the speed limit is applied once per ship
 * (Starlance corrected the whole ship once per thruster, so many thrusters over-corrected).
 */
public final class ThrusterSource implements ForceSource {
    private final Vector3dc dir;
    private final Vector3dc blockCentre;
    private volatile double throttle;
    private volatile boolean global;

    /** {@code dir}: unit facing in ship axes; {@code blockCentre}: shipyard coordinates of the block centre. */
    public ThrusterSource(Vector3dc dir, Vector3dc blockCentre) {
        this.dir = new Vector3d(dir);
        this.blockCentre = new Vector3d(blockCentre);
    }

    public void set(double throttle, boolean global) {
        this.throttle = throttle;
        this.global = global;
    }

    public double throttle() {
        return throttle;
    }

    @Override
    public void apply(PhysShip ship, double dt) {
        // summed through Total
    }

    void addTo(Total total, PhysShip ship) {
        double t = throttle;
        if (t == 0.0) {
            return;
        }
        // 2.10.0: Valkyrien Skies keeps the vectors it is given until the end of the step, so every thruster needs its own (they
        // shared one before, and every thruster of a ship pushed like the last one: same direction, same place)
        Vector3d f = ship.getTransform().getShipToWorldRotation().transform(dir, new Vector3d()).mul(t);
        total.sum.add(f);
        if (global) {
            ship.applyWorldForceToBodyPos(f, total.zero);
        } else {
            Vector3dc com = ship.getTransform().getPositionInShip();
            Vector3dc s = ship.getTransform().getShipToWorldScaling();
            ship.applyWorldForceToBodyPos(f, new Vector3d((blockCentre.x() - com.x()) * s.x(), (blockCentre.y() - com.y()) * s.y(),
                    (blockCentre.z() - com.z()) * s.z()));
        }
        total.count++;
    }

    /** Per-ship thruster sum for one physics step (physics thread only). */
    static final class Total {
        final Vector3d sum = new Vector3d();
        final Vector3d zero = new Vector3d();
        private final Vector3d next = new Vector3d();
        int count;

        void reset() {
            sum.set(0.0, 0.0, 0.0);
            count = 0;
        }

        /**
         * limit_speed: thrust may not take the ship past max_speed (m/s). If the thrust of this step would leave the ship
         * faster than max(max_speed, current speed), a force at the centre of mass takes the excess back; thrust that
         * slows or turns the ship is never limited.
         */
        void limit(PhysShip ship, double dt) {
            if (count == 0 || !ShipsConfig.on(ShipsConfig.LIMIT_SPEED)) {
                return;
            }
            double max = ShipsConfig.get(ShipsConfig.MAX_SPEED);
            double m = ship.getMass();
            if (m <= 0.0) {
                return;
            }
            Vector3dc v = ship.getVelocity();
            next.set(sum).mul(dt / m).add(v);
            double speed = next.length();
            double cap = Math.max(max, v.length());
            if (speed > cap && sum.dot(v) > 0.0) {
                next.mul(cap / speed - 1.0).mul(m / dt);
                ship.applyWorldForceToBodyPos(next, zero);
            }
        }
    }
}
