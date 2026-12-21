package bons.spaceprogram.ships.api;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.Event;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Posted on the Forge bus (server thread) once per departing group, BEFORE its ships are collected, with the target the
 * leading ship is headed for. Listeners may move the target ({@link #setNewPosition}) or change the relative rotation the
 * whole group is turned by ({@link #setRelativeRotation}). Same getters as Starlance's {@code PreTravelEvent}.
 */
public class TravelEvent extends Event {
    private final ResourceKey<Level> oldLevel;
    private final Vector3dc oldPos;
    private final ResourceKey<Level> newLevel;
    private final Vector3d newPos;
    private final Quaterniond rotation;

    protected TravelEvent(ResourceKey<Level> oldLevel, Vector3dc oldPos, ResourceKey<Level> newLevel, Vector3d newPos, Quaterniond rotation) {
        this.oldLevel = oldLevel;
        this.oldPos = oldPos;
        this.newLevel = newLevel;
        this.newPos = newPos;
        this.rotation = rotation;
    }

    public final ResourceKey<Level> getOldLevel() {
        return oldLevel;
    }

    public final Vector3dc getOldPosition() {
        return oldPos;
    }

    public final ResourceKey<Level> getNewLevel() {
        return newLevel;
    }

    public final Vector3dc getNewPosition() {
        return newPos;
    }

    public final void setNewPosition(Vector3dc pos) {
        newPos.set(pos);
    }

    public final Quaterniondc getRelativeRotation() {
        return rotation;
    }

    public final void setRelativeRotation(Quaterniondc q) {
        rotation.set(q);
    }

    public static class PlanetToSpace extends TravelEvent {
        public PlanetToSpace(ResourceKey<Level> oldLevel, Vector3dc oldPos, ResourceKey<Level> newLevel, Vector3d newPos, Quaterniond rotation) {
            super(oldLevel, oldPos, newLevel, newPos, rotation);
        }

        public final ResourceKey<Level> getPlanet() {
            return getOldLevel();
        }

        public final ResourceKey<Level> getSpace() {
            return getNewLevel();
        }
    }

    public static class SpaceToPlanet extends TravelEvent {
        public SpaceToPlanet(ResourceKey<Level> oldLevel, Vector3dc oldPos, ResourceKey<Level> newLevel, Vector3d newPos, Quaterniond rotation) {
            super(oldLevel, oldPos, newLevel, newPos, rotation);
        }

        public final ResourceKey<Level> getPlanet() {
            return getNewLevel();
        }

        public final ResourceKey<Level> getSpace() {
            return getOldLevel();
        }
    }

    /** A pilot sends the ship to a star-system point with Cosmic Horizons' planet selector (Travel or Origin; 2.1.0). */
    public static class SpaceToSpace extends TravelEvent {
        public SpaceToSpace(ResourceKey<Level> oldLevel, Vector3dc oldPos, ResourceKey<Level> newLevel, Vector3d newPos, Quaterniond rotation) {
            super(oldLevel, oldPos, newLevel, newPos, rotation);
        }
    }
}
