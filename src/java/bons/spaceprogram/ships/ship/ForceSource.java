package bons.spaceprogram.ships.ship;

import org.valkyrienskies.core.api.ships.PhysShip;

/** One block's push on its ship, applied on the Valkyrien Skies physics thread (see {@link ShipForces}). */
public interface ForceSource {
    /** Apply this source's force/torque for one physics step of {@code dt} seconds. Must only read its own state and the ship. */
    void apply(PhysShip ship, double dt);
}
