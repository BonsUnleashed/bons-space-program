package bons.spaceprogram.planets.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

/**
 * The object Cosmic Horizons' space renderer (RenderMINTProcedure) is drawing right now. Its per-planet loop stores
 * objPos, objRot (pitch, yaw, roll) and objScale before it builds that planet's batches; the planets mixin plugin
 * copies the three stores here (2.6.11; RenderMintContextMixin starts each pass). Each render pass starts invalid: the
 * sky pass never stores them, and the zero values the locals are declared with are rejected by the scale check.
 */
public final class PlanetContext {
    private static LevelAccessor world;
    private static String dimension;
    private static Vec3 pos;
    private static Vec3 rot;
    private static Vec3 scale;

    private PlanetContext() {
    }

    public static void reset(LevelAccessor level, Entity viewer) {
        world = level;
        dimension = viewer == null ? null : viewer.m_9236_().m_46472_().m_135782_().toString();
        pos = null;
        rot = null;
        scale = null;
    }

    /**
     * 2.6.17 (bug sweep D2): at logout. The stored world was the ClientLevel just left, held until the next world's first
     * space-render pass (in menus, or for a whole session on a world without Cosmic Horizons' sky).
     */
    public static void clear() {
        world = null;
        dimension = null;
        pos = null;
        rot = null;
        scale = null;
    }

    public static void pos(Vec3 v) {
        pos = v;
        rot = null;
        scale = null;
    }

    public static void rot(Vec3 v) {
        rot = v;
    }

    public static void scale(Vec3 v) {
        scale = v;
    }

    /** The current planet, or null outside the per-planet loop. */
    public static Snapshot current() {
        if (world == null || dimension == null || pos == null || rot == null || scale == null || !(scale.f_82479_ > 0.0)) {
            return null;
        }
        return new Snapshot(world, dimension, pos, rot, scale.f_82479_);
    }

    /** rot = (pitch, yaw, roll) exactly as Cosmic Horizons builds it; size = the cube's edge (scale). */
    public record Snapshot(LevelAccessor world, String dimension, Vec3 pos, Vec3 rot, double size) {
        long hash() {
            long h = 0x9E3779B97F4A7C15L;
            for (double d : new double[] {pos.f_82479_, pos.f_82480_, pos.f_82481_, rot.f_82479_, rot.f_82480_, rot.f_82481_, size}) {
                h = (h ^ Double.doubleToLongBits(d)) * 0x100000001B3L;
            }
            return h ^ dimension.hashCode();
        }
    }
}
