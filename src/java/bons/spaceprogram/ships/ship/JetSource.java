package bons.spaceprogram.ships.ship;

import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.PhysShip;

/** 2.17.0 (EN2): the four jets of a maneuvering thruster, one source because a ship keeps one per block. */
public final class JetSource implements ForceSource {
    private final ThrusterSource[] jets;

    /** {@code ways}: unit pushes in ship axes; {@code at}: shipyard coordinates of the block centre. */
    public JetSource(Vector3dc[] ways, Vector3dc at) {
        jets = new ThrusterSource[ways.length];
        for (int i = 0; i < ways.length; i++) {
            jets[i] = new ThrusterSource(ways[i], at);
        }
    }

    public void set(int jet, double newtons) {
        jets[jet].set(newtons, false);
    }

    public double newtons(int jet) {
        return jets[jet].throttle();
    }

    @Override
    public void apply(PhysShip ship, double dt) {
        // summed through ThrusterSource.Total
    }

    void addTo(ThrusterSource.Total total, PhysShip ship) {
        for (ThrusterSource jet : jets) {
            jet.addTo(total, ship);
        }
    }
}
