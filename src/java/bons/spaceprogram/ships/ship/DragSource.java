package bons.spaceprogram.ships.ship;

import bons.spaceprogram.ships.ShipsConfig;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.PhysShip;

/**
 * A drag inducer while it is on: like Starlance, each inducer pulls the ship's motion toward zero with
 * F = -m v (at most max_drag x s^3 newtons, s = ship scale) at the centre of mass and torque T = -m s^2 w (each component at
 * most the same limit), and k inducers apply k times that. Summed per ship and limited to what stops the ship within one
 * physics step, so 60 or more inducers cannot overshoot and oscillate any more (Starlance applied them one by one).
 */
public final class DragSource implements ForceSource {
    private volatile boolean on;

    public void setOn(boolean on) {
        this.on = on;
    }

    public boolean isOn() {
        return on;
    }

    void addTo(Total total) {
        if (on) {
            total.count++;
        }
    }

    @Override
    public void apply(PhysShip ship, double dt) {
        // applied through Total (ShipForces sums the inducers of a ship first)
    }

    /** The per-ship sum, applied once per physics step. Physics thread only. */
    static final class Total {
        int count;
        private final Vector3d force = new Vector3d();
        private final Vector3d torque = new Vector3d();
        private final Vector3d zero = new Vector3d();

        void reset() {
            count = 0;
        }

        void apply(PhysShip ship, double dt) {
            if (count == 0) {
                return;
            }
            double m = ship.getMass();
            double s = ship.getTransform().getShipToWorldScaling().x();
            double limit = ShipsConfig.get(ShipsConfig.MAX_DRAG) * s * s * s;
            double k = Math.min(count, 1.0 / dt);
            Vector3dc v = ship.getVelocity();
            force.set(v).mul(-m);
            double len = force.length();
            if (len > limit) {
                force.mul(limit / len);
            }
            force.mul(k);
            Vector3dc w = ship.getAngularVelocity();
            torque.set(w).mul(-m * s * s);
            torque.set(clamp(torque.x, limit), clamp(torque.y, limit), clamp(torque.z, limit)).mul(k);
            if (force.lengthSquared() > 0.0) {
                ship.applyWorldForceToBodyPos(force, zero);
            }
            if (torque.lengthSquared() > 0.0) {
                ship.applyWorldTorque(torque);
            }
        }

        private static double clamp(double x, double limit) {
            return Math.max(-limit, Math.min(limit, x));
        }
    }
}
