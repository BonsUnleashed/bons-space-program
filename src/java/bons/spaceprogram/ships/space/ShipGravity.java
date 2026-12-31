package bons.spaceprogram.ships.space;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Valkyrien Skies' gravity and air for each dimension, from Cosmic Horizons' gravity_data (1 = Earth, VS gravity
 * -10 x g) and friction_data (0 = normal air, 1 = vacuum: VS atmosphere height -1, else a falloff height between y 62 and
 * 962), exactly the values Starlance set on every level load. Re-applied by itself when Cosmic Horizons' data changes
 * (Starlance needed /starlance reloadgravity after a data-pack reload) and by /spaceprogram ships reloadgravity.
 */
public final class ShipGravity {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final Map<ServerLevel, double[]> APPLIED = new WeakHashMap<>();

    private ShipGravity() {
    }

    /** Apply to {@code level} if its values differ from what was applied last (always when {@code force}). */
    public static boolean update(ServerLevel level, boolean force) {
        WorldInfo info = SpaceWorlds.of(level);
        double gravity = -10.0 * info.gravity();
        Double atmosphere = atmosphereHeight(info.friction());
        double[] now = {gravity, atmosphere == null ? Double.NaN : atmosphere};
        double[] before = APPLIED.get(level);
        if (!force && before != null && Double.compare(before[0], now[0]) == 0 && Double.compare(before[1], now[1]) == 0) {
            return false;
        }
        String dim = level.m_46472_().m_135782_().toString();
        try {
            VSGameUtilsKt.getShipObjectWorld(level).updateDimension(VSGameUtilsKt.getDimensionId(level), new Vector3d(0.0, gravity, 0.0), null,
                    atmosphere);
        } catch (RuntimeException e) {
            LOG.error("Bons Space Program [ships]: could not set ship gravity for {}", dim, e);
            return false;
        }
        APPLIED.put(level, now);
        OpenSpace.set(level, info.isSpace() && gravity == 0.0);   // 2.21.0
        if (before == null ? info.gravity() != 1.0 || atmosphere != null : true) {
            LOG.info("Bons Space Program [ships]: ship gravity in {} = {} (air {})", dim, gravity,
                    atmosphere == null ? "normal" : atmosphere < 0 ? "none" : "up to y " + Math.round(atmosphere));
        }
        return true;
    }

    public static void forget(ServerLevel level) {
        APPLIED.remove(level);
        OpenSpace.forget(level);
    }

    /** Starlance's mapping from Cosmic Horizons' friction to Valkyrien Skies' atmosphere height. */
    static Double atmosphereHeight(double friction) {
        double air = 1.0 - friction;
        if (air == 1.0) {
            return null;
        }
        if (air == 0.0) {
            return -1.0;
        }
        return air * (962.0 - 62.0) + 62.0;
    }
}
