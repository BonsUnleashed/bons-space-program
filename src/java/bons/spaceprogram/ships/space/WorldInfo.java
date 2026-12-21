package bons.spaceprogram.ships.space;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * One dimension as Cosmic Horizons describes it: its type ("space", "planet" or none), gravity (1 = Earth), friction
 * (air drag, 0..1), the world a ship rises into above {@code atmosphereY} ({@code upper}, null if none), and the planets
 * floating in it (star systems only). {@code universe} resolves other dimensions from the same Cosmic Horizons data.
 */
public final class WorldInfo {
    private final ResourceKey<Level> dimension;
    private final String type;
    private final double gravity;
    private final double friction;
    private final ResourceKey<Level> upper;
    private final double atmosphereY;
    private final List<Planet> planets;
    Map<ResourceKey<Level>, WorldInfo> universe = Map.of();

    WorldInfo(ResourceKey<Level> dimension, String type, double gravity, double friction, ResourceKey<Level> upper, double atmosphereY,
              List<Planet> planets) {
        this.dimension = dimension;
        this.type = type == null ? "" : type;
        this.gravity = gravity;
        this.friction = friction;
        this.upper = upper;
        this.atmosphereY = atmosphereY;
        this.planets = planets;
    }

    static WorldInfo empty(ResourceKey<Level> dimension) {
        return new WorldInfo(dimension, "", 1.0, 0.0, null, 0.0, List.of());
    }

    public ResourceKey<Level> dimension() {
        return dimension;
    }

    public String type() {
        return type;
    }

    public boolean isSpace() {
        return "space".equals(type);
    }

    public boolean isPlanet() {
        return "planet".equals(type);
    }

    public double gravity() {
        return gravity;
    }

    public double friction() {
        return friction;
    }

    public ResourceKey<Level> upper() {
        return upper;
    }

    public double atmosphereY() {
        return atmosphereY;
    }

    public List<Planet> planets() {
        return planets;
    }

    public boolean hasPlanets() {
        return !planets.isEmpty();
    }

    public Planet planet(ResourceKey<Level> dimension) {
        for (Planet p : planets) {
            if (p.dimension().equals(dimension)) {
                return p;
            }
        }
        return null;
    }

    /** Another dimension from the same Cosmic Horizons data (never null). */
    public WorldInfo world(ResourceKey<Level> other) {
        WorldInfo w = universe.get(other);
        return w != null ? w : empty(other);
    }

    /** The planet whose surface is nearest to (x, y, z), with that distance; null when this world has no planets. */
    public Nearest nearest(double x, double y, double z, boolean sphere) {
        Planet best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Planet p : planets) {
            double d = p.surfaceDistance(x, y, z, sphere);
            if (d < bestDistance) {
                best = p;
                bestDistance = d;
            }
        }
        return best == null ? null : new Nearest(best, bestDistance);
    }

    public record Nearest(Planet planet, double distance) {
    }
}
