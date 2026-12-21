package bons.spaceprogram.ships.api;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.Event;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.ServerShip;

/**
 * Posted on the Forge bus (server thread) for EVERY ship about to move between a planet and its star system, or (since
 * 2.1.0, {@link SpaceToSpace}) from one star system to another through Cosmic Horizons' planet selector, while it is
 * still in the old level: the ship that crossed the line (or carries the pilot) and each ship travelling with it (joined
 * or within 10 blocks). Same getters as Starlance's {@code PreShipTravelEvent}; {@link #setVelocity} / {@link #setOmega}
 * change the motion the ship arrives with. Not cancelable (as Starlance's).
 */
public class ShipTravelEvent extends Event {
    private final ServerShip ship;
    private final ResourceKey<Level> oldLevel;
    private final ResourceKey<Level> newLevel;
    private final Vector3dc position;
    private final Quaterniondc rotation;
    private final Vector3d velocity;
    private final Vector3d omega;

    protected ShipTravelEvent(ServerShip ship, ResourceKey<Level> oldLevel, ResourceKey<Level> newLevel, Vector3dc position,
                              Quaterniondc rotation, Vector3d velocity, Vector3d omega) {
        this.ship = ship;
        this.oldLevel = oldLevel;
        this.newLevel = newLevel;
        this.position = position;
        this.rotation = rotation;
        this.velocity = velocity;
        this.omega = omega;
    }

    public final ServerShip getShip() {
        return ship;
    }

    public final ResourceKey<Level> getOldLevel() {
        return oldLevel;
    }

    public final ResourceKey<Level> getNewLevel() {
        return newLevel;
    }

    /** Where the ship will be (world position of its transform origin in the new level). */
    public final Vector3dc getPosition() {
        return position;
    }

    /** Its orientation in the new level. */
    public final Quaterniondc getRotation() {
        return rotation;
    }

    public final Vector3dc getVelocity() {
        return velocity;
    }

    public final void setVelocity(Vector3dc v) {
        velocity.set(v);
    }

    public final Vector3dc getOmega() {
        return omega;
    }

    public final void setOmega(Vector3dc w) {
        omega.set(w);
    }

    /** A ship leaving a planet (or the overworld) for its star system. */
    public static class PlanetToSpace extends ShipTravelEvent {
        public PlanetToSpace(ServerShip ship, ResourceKey<Level> oldLevel, ResourceKey<Level> newLevel, Vector3dc position, Quaterniondc rotation,
                             Vector3d velocity, Vector3d omega) {
            super(ship, oldLevel, newLevel, position, rotation, velocity, omega);
        }

        public final ResourceKey<Level> getPlanet() {
            return getOldLevel();
        }

        public final ResourceKey<Level> getSpace() {
            return getNewLevel();
        }
    }

    /** A ship descending from a star system onto a planet (or back to the overworld). */
    public static class SpaceToPlanet extends ShipTravelEvent {
        public SpaceToPlanet(ServerShip ship, ResourceKey<Level> oldLevel, ResourceKey<Level> newLevel, Vector3dc position, Quaterniondc rotation,
                             Vector3d velocity, Vector3d omega) {
            super(ship, oldLevel, newLevel, position, rotation, velocity, omega);
        }

        public final ResourceKey<Level> getPlanet() {
            return getNewLevel();
        }

        public final ResourceKey<Level> getSpace() {
            return getOldLevel();
        }
    }

    /**
     * A ship jumping through Cosmic Horizons' planet selector (Travel or Origin) to a point in a star system, the same one or
     * another (2.1.0).
     */
    public static class SpaceToSpace extends ShipTravelEvent {
        public SpaceToSpace(ServerShip ship, ResourceKey<Level> oldLevel, ResourceKey<Level> newLevel, Vector3dc position, Quaterniondc rotation,
                            Vector3d velocity, Vector3d omega) {
            super(ship, oldLevel, newLevel, position, rotation, velocity, omega);
        }
    }
}
