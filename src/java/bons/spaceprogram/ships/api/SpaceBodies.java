package bons.spaceprogram.ships.api;

import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.space.Planet;
import bons.spaceprogram.ships.space.SpaceWorlds;
import bons.spaceprogram.ships.space.WorldInfo;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Read-only view of Cosmic Horizons' worlds as ships see them (for other mods; replaces Starlance's LevelData /
 * PlanetData). Planets of a star system have a centre, a size (cube edge = sphere diameter) and a rotation;
 * {@link Planet#surfaceDistance} is the distance ships are measured by.
 */
public final class SpaceBodies {
    private SpaceBodies() {
    }

    /** The planets floating in {@code system} (empty if it is not a star system or Cosmic Horizons is absent). */
    public static List<Planet> planets(Level system) {
        return SpaceWorlds.of(system).planets();
    }

    /** The planet of {@code system} whose surface world is {@code planetDimension}, or null. */
    public static Planet planet(Level system, ResourceKey<Level> planetDimension) {
        return SpaceWorlds.of(system).planet(planetDimension);
    }

    /** Everything Cosmic Horizons says about {@code level}'s dimension (type, gravity, atmosphere height, upper world). */
    public static WorldInfo world(Level level) {
        return SpaceWorlds.of(level);
    }

    /** Whether ships measure planets as spheres (server config sphere_planet_collision). */
    public static boolean roundPlanets() {
        return ShipsConfig.on(ShipsConfig.SPHERE_PLANETS);
    }
}
