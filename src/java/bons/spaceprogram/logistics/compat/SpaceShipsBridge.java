package bons.spaceprogram.logistics.compat;

import bons.spaceprogram.ships.api.SpaceBodies;
import bons.spaceprogram.ships.space.Planet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Cosmic Horizons' planets in a star system as Bons Space Ships sees them (SpaceBodies, from Cosmic Horizons' world
 * data; it replaced Starlance's LevelData in 1.1.0). Only touched when Bons Space Ships is installed.
 */
public final class SpaceShipsBridge {
    /** One planet: centre, edge of its cube (= sphere diameter), rotation. */
    public record Body(Vec3 position, double size, Quaterniondc rotation) {
        /**
         * The box distance Starlance measured ships by: max |local axis| - size / 2. Never more than the round-surface
         * distance, so a station clear of it is clear of either rule (and 1.0.0's station spots stay where they were).
         */
        public double distance(double x, double y, double z) {
            Vector3d rel = new Vector3d(x - position.f_82479_, y - position.f_82480_, z - position.f_82481_);
            rotation.transformInverse(rel);
            return Math.max(Math.abs(rel.x), Math.max(Math.abs(rel.y), Math.abs(rel.z))) - size / 2.0;
        }
    }

    public record Planets(Body target, List<Body> all) {
    }

    private SpaceShipsBridge() {
    }

    private static Body body(Planet p) {
        Vector3dc c = p.position();
        return new Body(new Vec3(c.x(), c.y(), c.z()), p.size(), p.rotation());
    }

    /** The planets of this star system and the one whose surface is planetDimension (null if none). */
    public static Planets planets(Level system, ResourceKey<Level> planetDimension) {
        Planet target = SpaceBodies.planet(system, planetDimension);
        if (target == null) {
            return null;
        }
        List<Body> all = new ArrayList<>();
        for (Planet p : SpaceBodies.planets(system)) {
            all.add(body(p));
        }
        return new Planets(body(target), all);
    }
}
