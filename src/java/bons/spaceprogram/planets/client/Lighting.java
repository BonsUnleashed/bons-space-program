package bons.spaceprogram.planets.client;

import net.lointain.cosmos.network.CosmosModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;

/**
 * Cosmic Horizons' planet lighting, evaluated at any point of the sphere instead of only at the eight cube corners.
 *
 * <p>Cosmic Horizons computes it once per world load (InitialiseRenderSequenceProcedure -> BrightnessProviderProcedure):
 * every light source (a glowing planet_data object) contributes its eight cube corners; for a vertex with local
 * direction v the normal is v rotated by the planet's (pitch, yaw, roll) with the same Vec3 calls used here, and the
 * value is the largest clamp(dot(unit(corner - planet), normal) * m, 0, 1). Three variants feed three layers:
 * "color" (m = 2, grey 255*b: day side of the planet and its clouds), "alpha" (m = 1, white with alpha 255*b/2, none
 * below b = 0.25: the atmosphere glow) and "i_alpha" (the same as color but from the far side: the night texture).
 * The rotations go through Minecraft's Vec3 methods on purpose: their table-based sine makes the corner values here
 * equal Cosmic Horizons' own, which is how SphereBatch recognises which variant a batch carries.
 */
final class Lighting {
    static final int NONE = 0;
    static final int COLOR = 1;
    static final int ALPHA = 2;
    static final int I_ALPHA = 3;
    private static final double[][] CORNERS = {
            {-0.5, -0.5, -0.5}, {0.5, -0.5, -0.5}, {-0.5, 0.5, -0.5}, {0.5, 0.5, -0.5},
            {-0.5, -0.5, 0.5}, {0.5, -0.5, 0.5}, {-0.5, 0.5, 0.5}, {0.5, 0.5, 0.5}};

    private final double[] lx;
    private final double[] ly;
    private final double[] lz;
    private final Vec3 ex;
    private final Vec3 ey;
    private final Vec3 ez;
    final long hash;

    private Lighting(double[] lx, double[] ly, double[] lz, Vec3 ex, Vec3 ey, Vec3 ez, long hash) {
        this.lx = lx;
        this.ly = ly;
        this.lz = lz;
        this.ex = ex;
        this.ey = ey;
        this.ez = ez;
        this.hash = hash;
    }

    /** 2.1.0 (COMPAT-03): Cosmic Horizons' light sources were not readable once: spheres are drawn without sunlight. */
    private static boolean broken;

    /** Light directions for the planet in ctx, or null when its dimension has no light source. */
    static Lighting of(PlanetContext.Snapshot ctx) {
        CompoundTag sources;
        try {
            CosmosModVariables.WorldVariables vars = broken ? null : CosmosModVariables.WorldVariables.get(ctx.world());
            sources = vars == null ? null : vars.light_source_map;
        } catch (LinkageError | RuntimeException e) {
            broken = true;
            org.apache.logging.log4j.LogManager.getLogger("Bons Space Program").warn(
                    "Bons Space Program [planets]: Cosmic Horizons' light sources are not readable ({}); planets are drawn unlit", e.toString());
            return null;
        }
        if (sources == null) {
            return null;
        }
        ListTag lights = sources.m_128437_(ctx.dimension(), 10);
        if (lights.isEmpty()) {
            return null;
        }
        int n = lights.size() * CORNERS.length;
        double[] lx = new double[n];
        double[] ly = new double[n];
        double[] lz = new double[n];
        long hash = 0xCBF29CE484222325L;
        Vec3 p = ctx.pos();
        int k = 0;
        for (int i = 0; i < lights.size(); i++) {
            CompoundTag light = lights.m_128728_(i);
            double x = light.m_128459_("x");
            double y = light.m_128459_("y");
            double z = light.m_128459_("z");
            double pitch = light.m_128459_("pitch");
            double yaw = light.m_128459_("yaw");
            double roll = light.m_128459_("roll");
            double s = light.m_128459_("scale");
            for (double[] c : CORNERS) {
                Vec3 v = new Vec3(c[0], c[1], c[2])
                        .m_82535_((float) (-Math.PI / 180.0) * (float) (-roll))
                        .m_82496_((float) (-Math.PI / 180.0) * (float) pitch)
                        .m_82524_((float) (Math.PI / 180.0) * (float) (-yaw))
                        .m_82559_(new Vec3(s, s, s));
                Vec3 dir = new Vec3(x, y, z).m_82549_(v).m_82546_(p).m_82541_();
                lx[k] = dir.f_82479_;
                ly[k] = dir.f_82480_;
                lz[k] = dir.f_82481_;
                k++;
                hash = (hash ^ Double.doubleToLongBits(dir.f_82479_ + 3 * dir.f_82480_ + 7 * dir.f_82481_)) * 0x100000001B3L;
            }
        }
        Vec3 rot = ctx.rot();
        return new Lighting(lx, ly, lz, turn(new Vec3(1, 0, 0), rot), turn(new Vec3(0, 1, 0), rot), turn(new Vec3(0, 0, 1), rot), hash);
    }

    /** The planet rotation Cosmic Horizons applies to a vertex normal (rot = pitch, yaw, roll). */
    private static Vec3 turn(Vec3 v, Vec3 rot) {
        return v.m_82535_((float) (-Math.PI / 180.0) * (float) (-rot.f_82481_))
                .m_82496_((float) (-Math.PI / 180.0) * (float) rot.f_82479_)
                .m_82524_((float) (Math.PI / 180.0) * (float) (-rot.f_82480_));
    }

    /** The colour Cosmic Horizons would give a vertex with unit local direction (dx, dy, dz) in this variant. */
    int color(int mode, double dx, double dy, double dz) {
        double nx = dx * ex.f_82479_ + dy * ey.f_82479_ + dz * ez.f_82479_;
        double ny = dx * ex.f_82480_ + dy * ey.f_82480_ + dz * ez.f_82480_;
        double nz = dx * ex.f_82481_ + dy * ey.f_82481_ + dz * ez.f_82481_;
        double sign = mode == I_ALPHA ? -1.0 : 1.0;
        double mult = mode == ALPHA ? 1.0 : 2.0;
        double best = 0.0;
        for (int i = 0; i < lx.length; i++) {
            double b = (lx[i] * nx + ly[i] * ny + lz[i] * nz) * sign * mult;
            if (b > best) {
                best = b;
            }
        }
        if (best > 1.0) {
            best = 1.0;
        }
        if (mode == COLOR) {
            int g = (int) (255.0 * best);
            return 0xFF000000 | g << 16 | g << 8 | g;
        }
        int a = (int) (255.0 * (best < 0.25 ? 0.0 : best / 2.0));
        return a << 24 | 0xFFFFFF;
    }
}
