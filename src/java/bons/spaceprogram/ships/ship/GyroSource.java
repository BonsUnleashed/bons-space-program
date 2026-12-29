package bons.spaceprogram.ships.ship;

import bons.spaceprogram.ships.ShipsConfig;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.PhysShip;

/**
 * A gyroscope: a commanded torque about the ship's own axes (newton-metres, already scaled by gyro_strength and by the
 * energy it could pay for). With gyro_limit_speed, at or above gyro_max_speed (rad/s) only torque that slows the spin is
 * applied (Starlance applied none at all there, so a gyro could not brake a fast spin).
 *
 * <p>2.6.0 (C1): LEVEL mode. With no command, a levelling gyro turns the ship's up axis back to world up and stops its
 * pitch and roll spin (yaw stays free): angular acceleration = 4 x tilt - 4 x spin (critically damped, about 1.5 s),
 * times the ship's moment of inertia, at most {@link #setLevel} newton-metres.
 *
 * <p>2.6.8 (space sweep 5 review S7): the levelling gyros of one ship are summed (ShipForces -> {@link Leveller}): ONE
 * leveller per ship, its limit the sum of theirs. Each gyro computed the whole correction on its own, so N gyros corrected
 * N times as hard: no longer damped, and with very many on a light ship it overshot.
 */
public final class GyroSource implements ForceSource {
    private static final Vector3dc NONE = new Vector3d();
    private static final Vector3dc UP = new Vector3d(0.0, 1.0, 0.0);
    private static final double LEVEL_KP = 4.0;
    private static final double LEVEL_KD = 4.0;
    private volatile Vector3dc torque = NONE;
    private volatile double levelStrength;
    /** 2.10.0: the torque (N m, each axis) it lends to the helm's hold on the ship ({@link ShipForces#hand}). */
    private volatile double led;
    private final Vector3d world = new Vector3d();
    // physics thread scratch (LEVEL)
    private final Vector3d up = new Vector3d();
    private final Vector3d err = new Vector3d();
    private final Vector3d alpha = new Vector3d();
    private final Vector3d body = new Vector3d();

    /** The body-frame torque to apply from now on (an immutable copy is kept; nothing is replaced while it stays the same). */
    public void setTorque(double x, double y, double z) {
        Vector3dc t = torque;
        if (x == 0.0 && y == 0.0 && z == 0.0) {
            torque = NONE;
        } else if (t == NONE || !t.equals(x, y, z)) {
            torque = new Vector3d(x, y, z);
        }
    }

    public Vector3dc torque() {
        return torque;
    }

    /** LEVEL mode: the most torque (N m) it may use to hold the ship upright while it has no command; 0 = off. */
    public void setLevel(double strength) {
        levelStrength = Math.max(0.0, strength);
    }

    public void setLed(double strength) {
        led = Math.max(0.0, strength);
    }

    public double led() {
        return led;
    }

    /** With gyro_limit_speed: a ship that turns this fast is only ever slowed by its gyros. */
    static boolean tooFast(Vector3dc w) {
        return ShipsConfig.on(ShipsConfig.GYRO_LIMIT_SPEED) && w.length() >= ShipsConfig.get(ShipsConfig.GYRO_MAX_SPEED);
    }

    /** 2.6.8 (S7), ShipForces: a commanded torque is applied at once; without one, the LEVEL limit joins the ship's leveller. */
    public void addTo(Leveller leveller, PhysShip ship, double dt) {
        if (torque == NONE) {
            leveller.cap += levelStrength;
            return;
        }
        apply(ship, dt);
    }

    /** The levelling gyros of one ship together (physics thread; ShipForces resets it every step). */
    public static final class Leveller {
        private double cap;
        private final Vector3d up = new Vector3d();
        private final Vector3d err = new Vector3d();
        private final Vector3d alpha = new Vector3d();
        private final Vector3d body = new Vector3d();

        public void reset() {
            cap = 0.0;
        }

        public void apply(PhysShip ship) {
            if (cap > 0.0) {
                level(ship, cap, up, err, alpha, body);
            }
        }
    }

    @Override
    public void apply(PhysShip ship, double dt) {
        Vector3dc t = torque;
        if (t == NONE) {
            double cap = levelStrength;
            if (cap > 0.0) {
                level(ship, cap, up, err, alpha, body);
            }
            return;
        }
        Vector3dc w = ship.getAngularVelocity();
        if (tooFast(w)) {
            ship.getTransform().getShipToWorldRotation().transform(t, world);
            if (world.dot(w) >= 0.0) {
                return;
            }
        }
        ship.applyBodyTorque(t);
    }

    private static void level(PhysShip ship, double cap, Vector3d up, Vector3d err, Vector3d alpha, Vector3d body) {
        Quaterniondc q = ship.getTransform().getShipToWorldRotation();
        q.transform(UP, up);
        up.cross(UP, err);   // the axis that turns up toward world up, length sin(tilt)
        if (up.y < 0.0) {
            // more than 90 degrees over: turn back at full rate about the tilt axis
            if (err.lengthSquared() < 1.0E-12) {
                err.set(1.0, 0.0, 0.0);
            }
            err.normalize();
        }
        Vector3dc w = ship.getAngularVelocity();
        alpha.set(err).mul(LEVEL_KP).sub(w.x() * LEVEL_KD, 0.0, w.z() * LEVEL_KD);
        q.transformInverse(alpha, body);
        ship.getMomentOfInertia().transform(body);
        double len = body.length();
        if (len <= 0.0) {
            return;
        }
        if (len > cap) {
            body.mul(cap / len);
        }
        ship.applyBodyTorque(body);
    }
}
