package bons.spaceprogram.planets.client;

import bons.spaceprogram.planets.RoundConfig;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * One of Cosmic Horizons' immediate-mode shape builders (RenderMINTProcedure for the space view, TexturedcubeProcedure,
 * TexturedCubeCuratedProcedure and CubeProcedure for menus, skies and holograms) between its begin() and end().
 *
 * <p>Cosmic Horizons draws every planet as cube faces: begin(QUADS), add() per corner, end() uploads a new buffer, and
 * it does that again every frame. CubeBatchMixin feeds every add() here. At end(), when every quad is a face of a cube
 * centred on the origin (one shell, or several nested shells as for atmospheres and sun glow), the batch is replaced
 * by a sphere through the same face corners: each face is subdivided on an equal-angle grid, its points are pushed out
 * to the radius of the face centre (half the cube edge), texture coordinates are interpolated across the flat face as
 * before (the cube texture projected from the centre, so painted continents stay where they were) and colours come
 * from {@link #shadeCode}. Anything else (rings, beams, a quad off the cube) passes through untouched. Finished
 * spheres are cached by content, so the cost is one build per planet and level of detail, not per frame.
 */
public final class SphereBatch {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final int[] LEVELS = {4, 6, 8, 12, 16, 24, 32, 48, 64, 96};
    private static final int BILINEAR = 0;
    private static final int FACE_BLEND = 1;
    private static final int LIT = 2;
    private static BufferBuilder builder;
    private static boolean warned;
    private static int logged;

    private final String name;
    private final boolean space;
    private boolean collecting;
    private boolean poisoned;
    private boolean textured;
    private VertexFormat.Mode mode;
    private double[] pos = new double[3 * 256];
    private float[] uv = new float[2 * 256];
    private int[] col = new int[256];
    private int n;

    // per finish()
    private double[] half;
    private int[] face;
    private int[] shellOf;
    private double[] shellH;
    private int shading;
    private int litMode;
    private Lighting light;
    private int[][] faceColors;
    private int built;
    private boolean ring;

    private SphereBatch(String name) {
        this.name = name;
        this.space = name.equals("RenderMINTProcedure");
    }

    public static SphereBatch forTarget(Class<?> target) {
        return new SphereBatch(target.getSimpleName());
    }

    public void start(VertexFormat.Mode m, boolean tex) {
        collecting = RoundConfig.round();
        poisoned = false;
        n = 0;
        mode = m;
        textured = tex;
    }

    public void add(double x, double y, double z, float u, float v, int c) {
        if (!collecting) {
            return;
        }
        if (n == col.length) {
            int cap = n * 2;
            pos = java.util.Arrays.copyOf(pos, cap * 3);
            uv = java.util.Arrays.copyOf(uv, cap * 2);
            col = java.util.Arrays.copyOf(col, cap);
        }
        pos[3 * n] = x;
        pos[3 * n + 1] = y;
        pos[3 * n + 2] = z;
        uv[2 * n] = u;
        uv[2 * n + 1] = v;
        col[n] = c;
        n++;
    }

    /** The template's add(size, color) overload writes a whole cube we do not see: leave such a batch alone. */
    public void poison() {
        if (collecting) {
            poisoned = true;
        }
    }

    /**
     * At Cosmic Horizons' end(): the sphere buffer to use instead of the flat batch, or null to let the batch through.
     * On a sphere the flat batch still sitting in Cosmic Horizons' (shared) builder is finished and discarded here.
     */
    public VertexBuffer finish(BufferBuilder chBuilder) {
        if (!collecting) {
            return null;
        }
        collecting = false;
        if (poisoned || n < 4 || (n & 3) != 0 || mode != VertexFormat.Mode.QUADS || chBuilder == null || !chBuilder.m_85732_()) {
            return null;
        }
        // Cosmic Horizons records the same batches every frame. Classifying a batch (cube, nested shells or ring) and
        // hashing every vertex was 9.3 % of the render thread at the Earth view (JFR 2026-10-12), so both are kept per
        // batch: looked up by a cheap key (count, sampled corners, every colour), verified by a strided probe, redone
        // only when something new has to be decided or built.
        long memoKey = lightKey();
        long probe = probe();
        Memo mm = MEMO.get(memoKey);
        classified = false;
        if (mm == null || mm.n() != n || mm.probe() != probe) {
            ring = false;
            byte kind = 0;
            if (classify()) {
                kind = 1;
            } else if (classifyRing()) {
                kind = 2;
                ring = true;
            }
            classified = kind != 0;
            mm = new Memo(kind, classified ? shellH.clone() : null, classified ? vertexHash() : 0L, n, probe);
            MEMO.put(memoKey, mm);
        } else {
            ring = mm.kind() == 2;
            shellH = mm.shellH();
        }
        if (mm.kind() == 0) {
            return null;
        }
        try {
            PlanetContext.Snapshot ctx = space ? PlanetContext.current() : null;
            int segs = segments(ctx);
            // the shading decision depends only on what Cosmic Horizons recorded (and the planet), so it is made once
            // per distinct batch: re-checking its lighting formula on every lit layer every frame was half of this
            // method's cost in a JFR recording of the Sun view (2026-10-11)
            long raw = rawKey(segs, ctx, mm.vhash());
            Decision d = DECISIONS.get(raw);
            if (d == null) {
                if (!ensureClassified()) {
                    MEMO.remove(memoKey);
                    return null;
                }
                decideShading(ctx);
                DECISIONS.put(raw, new Decision(shading, litMode, light, faceColors));
            } else {
                shading = d.shading;
                litMode = d.litMode;
                light = d.light;
                faceColors = d.faceColors;
            }
            long key = key(raw);
            VertexBuffer vbo = SphereCache.get(key);
            if (vbo == null) {
                if (!ensureClassified()) {
                    MEMO.remove(memoKey);
                    return null;
                }
                long t0 = System.nanoTime();
                vbo = build(segs);
                SphereCache.put(key, vbo, built);
                if (logged < 60) {
                    logged++;
                    LOG.info("Bons Space Program [planets]: sphere for {}: {} quads, {} shell(s), {} segments, {}, {} vertices, {} ms{}",
                            name, n >> 2, shellH.length, segs, describeShading(), built,
                            String.format(java.util.Locale.ROOT, "%.1f", (System.nanoTime() - t0) / 1e6),
                            ctx == null ? "" : String.format(java.util.Locale.ROOT, " (planet size %.0f at %.0f %.0f %.0f)",
                                    ctx.size(), ctx.pos().f_82479_, ctx.pos().f_82480_, ctx.pos().f_82481_));
                }
            }
            BufferBuilder.RenderedBuffer flat = chBuilder.m_231175_();
            flat.m_231200_();
            return vbo;
        } catch (Throwable t) {
            if (builder != null && builder.m_85732_()) {
                builder.m_231175_().m_231200_();
            }
            if (!warned) {
                warned = true;
                LOG.error("Bons Space Program [planets]: could not build a sphere for {}; drawing Cosmic Horizons' cube instead", name, t);
            }
            return null;
        }
    }

    /** True when every quad is a face of a cube centred on the origin (degenerate zero-size quads allowed). */
    private boolean classify() {
        int quads = n >> 2;
        half = new double[quads];
        face = new int[quads];
        shellOf = new int[quads];
        double[] shells = new double[8];
        int shellCount = 0;
        boolean any = false;
        for (int q = 0; q < quads; q++) {
            int b = q * 4;
            double h = maxAbs(b);
            double eps = 1e-4 * h + 1e-6;
            for (int v = 1; v < 4; v++) {
                if (Math.abs(maxAbs(b + v) - h) > eps) {
                    return false;
                }
            }
            if (h < 1e-6) {
                face[q] = -1;
                continue;
            }
            int f = -1;
            for (int a = 0; a < 3 && f < 0; a++) {
                double c0 = pos[3 * b + a];
                if (Math.abs(Math.abs(c0) - h) > eps) {
                    continue;
                }
                boolean same = true;
                for (int v = 1; v < 4; v++) {
                    same &= Math.abs(pos[3 * (b + v) + a] - c0) <= eps;
                }
                if (same) {
                    f = a * 2 + (c0 > 0 ? 1 : 0);
                }
            }
            if (f < 0) {
                return false;
            }
            for (int v = 0; v < 4; v++) {
                for (int a = 0; a < 3; a++) {
                    if (a != f / 2 && Math.abs(Math.abs(pos[3 * (b + v) + a]) - h) > eps) {
                        return false;
                    }
                }
            }
            half[q] = h;
            face[q] = f;
            any = true;
            int s = 0;
            while (s < shellCount && Math.abs(shells[s] - h) > eps) {
                s++;
            }
            if (s == shellCount) {
                if (shellCount == shells.length) {
                    shells = java.util.Arrays.copyOf(shells, shellCount * 2);
                }
                shells[shellCount++] = h;
            }
            shellOf[q] = s;
        }
        shellH = java.util.Arrays.copyOf(shells, shellCount);
        return any;
    }

    /**
     * A ring: every vertex lies in the local y = 0 plane (Cosmic Horizons draws rings as a square frame of trapezoids,
     * corner to corner, outer edge v = 0, inner edge v = 1, both windings). Each quad is subdivided and every point is
     * pushed out along its own direction until its square distance becomes its round distance, so the frame's edges
     * become circles and neighbouring pieces still meet.
     */
    private boolean classifyRing() {
        int quads = n >> 2;
        double extent = 0;
        for (int v = 0; v < n; v++) {
            extent = Math.max(extent, Math.max(Math.abs(pos[3 * v]), Math.abs(pos[3 * v + 2])));
        }
        if (extent < 1e-6) {
            return false;
        }
        double eps = 1e-4 * extent;
        for (int v = 0; v < n; v++) {
            if (Math.abs(pos[3 * v + 1]) > eps) {
                return false;
            }
        }
        half = new double[quads];
        face = new int[quads];
        shellOf = new int[quads];
        java.util.Arrays.fill(half, extent);
        java.util.Arrays.fill(face, 6);       // 6 = ring quad
        shellH = new double[] {extent};
        return true;
    }

    private double maxAbs(int v) {
        return Math.max(Math.abs(pos[3 * v]), Math.max(Math.abs(pos[3 * v + 1]), Math.abs(pos[3 * v + 2])));
    }

    /** Subdivisions per face edge: from the planet's size on screen in space, fixed elsewhere; nested shells get half. */
    private int segments(PlanetContext.Snapshot ctx) {
        if (ring) {
            return RoundConfig.ringSegments();
        }
        int max = RoundConfig.maxSegments();
        int segs;
        if (ctx != null) {
            double outer = 0;
            for (double h : shellH) {
                outer = Math.max(outer, h);
            }
            double r = ctx.size() * outer;
            Minecraft mc = Minecraft.m_91087_();
            Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
            double d = cam.m_82554_(ctx.pos());
            double pixels;
            if (d <= r * 1.02) {
                pixels = 1e7;
            } else {
                double ang = Math.asin(Math.min(1.0, r / d));
                pixels = Math.tan(ang) / Math.tan(Math.toRadians(35.0)) * (mc.m_91268_().m_85442_() / 2.0);
            }
            // 3 x sqrt(on-screen radius): about 40 at 200 px, 64 at 450 px, 96 when the planet fills the screen; the
            // shader lights each flat triangle on its own, so close planets need fine triangles to look smooth
            segs = (int) Math.ceil(3.0 * Math.sqrt(Math.max(pixels, 1.0)));
        } else {
            segs = RoundConfig.staticSegments();
        }
        segs = Math.max(4, Math.min(segs, max));
        if (shellH.length > 1) {
            // nested soft shells (10 for an atmosphere, 49-65 for a sun's glow) need far less detail than the body:
            // the sun's 65 shells at 12 took 36 ms to build once; an atmosphere at 32 was 246k vertices drawn every
            // frame for a faint glow (client run 2), 16 keeps its edge within a pixel of round at any size we saw
            int cap = shellH.length > 32 ? 8 : shellH.length > 16 ? 12 : 16;
            segs = Math.max(4, Math.min(segs / 2, cap));
        }
        for (int level : LEVELS) {
            if (level >= segs) {
                return level;
            }
        }
        return LEVELS[LEVELS.length - 1];
    }

    private void decideShading(PlanetContext.Snapshot ctx) {
        int quads = n >> 2;
        light = null;
        litMode = Lighting.NONE;
        faceColors = null;
        if (ring) {
            shading = BILINEAR;     // rings keep Cosmic Horizons' own corner colours (the planet's shadow on them)
            return;
        }
        boolean faceConstant = true;
        for (int q = 0; q < quads && faceConstant; q++) {
            if (face[q] >= 0) {
                int b = q * 4;
                faceConstant = col[b] == col[b + 1] && col[b] == col[b + 2] && col[b] == col[b + 3];
            }
        }
        light = null;
        litMode = Lighting.NONE;
        faceColors = null;
        if (faceConstant) {
            int[][] table = new int[shellH.length][6];
            boolean[][] seen = new boolean[shellH.length][6];
            for (int q = 0; q < quads; q++) {
                if (face[q] >= 0) {
                    table[shellOf[q]][face[q]] = col[q * 4];
                    seen[shellOf[q]][face[q]] = true;
                }
            }
            boolean complete = true;
            for (boolean[] row : seen) {
                for (boolean b : row) {
                    complete &= b;
                }
            }
            if (complete) {
                faceColors = table;
                shading = FACE_BLEND;
                return;
            }
            shading = BILINEAR;
            return;
        }
        if (ctx != null && RoundConfig.trueLighting()) {
            Lighting l = Lighting.of(ctx);
            if (l != null) {
                for (int m : new int[] {Lighting.COLOR, Lighting.ALPHA, Lighting.I_ALPHA}) {
                    if (matches(l, m)) {
                        light = l;
                        litMode = m;
                        shading = LIT;
                        return;
                    }
                }
            }
        }
        shading = BILINEAR;
    }

    /** Does Cosmic Horizons' formula in this variant reproduce every recorded corner colour (within rounding)? */
    private boolean matches(Lighting l, int m) {
        for (int v = 0; v < n; v++) {
            if (face[v >> 2] < 0) {
                continue;
            }
            double x = pos[3 * v];
            double y = pos[3 * v + 1];
            double z = pos[3 * v + 2];
            double len = Math.sqrt(x * x + y * y + z * z);
            int want = l.color(m, x / len, y / len, z / len);
            int got = col[v];
            for (int shift = 0; shift < 32; shift += 8) {
                if (Math.abs(((want >>> shift) & 0xFF) - ((got >>> shift) & 0xFF)) > 2) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Everything the shading decision and the sphere depend on, before the decision: the recorded batch (its vertex
     *  hash), the level of detail, ring or cube, the lighting switch and the planet (position, rotation, size, world). */
    private long rawKey(int segs, PlanetContext.Snapshot ctx, long vhash) {
        long h = 0xCBF29CE484222325L;
        h = mix(h, segs * 31L + (textured ? 1000 : 0) + (ring ? 2000 : 0) + (RoundConfig.trueLighting() ? 4000 : 0));
        h = mix(h, vhash);
        if (ctx != null) {
            h = mix(h, ctx.hash());
        }
        return h;
    }

    /** Every recorded corner: position, texture coordinate, colour (computed once per distinct batch). */
    private long vertexHash() {
        long h = mix(0xCBF29CE484222325L, n);
        for (int i = 0; i < n * 3; i++) {
            h = mix(h, Float.floatToIntBits((float) pos[i]));
        }
        for (int i = 0; i < n * 2; i++) {
            h = mix(h, Float.floatToIntBits(uv[i]));
        }
        for (int i = 0; i < n; i++) {
            h = mix(h, col[i]);
        }
        return h;
    }

    /** Cheap identity of a batch: count, mode, texturing, first / middle / last corner and EVERY colour (colours are what
     *  Cosmic Horizons changes from frame to frame: lighting, day and night). */
    private long lightKey() {
        long h = mix(0x84222325CBF29CE4L, n * 8L + mode.ordinal() * 2L + (textured ? 1 : 0));
        h = corner(h, 0);
        h = corner(h, n >> 1);
        h = corner(h, n - 1);
        for (int i = 0; i < n; i++) {
            h = mix(h, col[i]);
        }
        return h;
    }

    private long corner(long h, int v) {
        h = mix(h, Float.floatToIntBits((float) pos[3 * v]));
        h = mix(h, Float.floatToIntBits((float) pos[3 * v + 1]));
        h = mix(h, Float.floatToIntBits((float) pos[3 * v + 2]));
        return mix(h, Float.floatToIntBits(uv[2 * v]) * 31L + Float.floatToIntBits(uv[2 * v + 1]));
    }

    /** About 16 corners spread over the batch (position and texture coordinate), to tell apart batches the key cannot. */
    private long probe() {
        long h = 0x9E3779B97F4A7C15L;
        int step = Math.max(1, n / 16);
        for (int v = 0; v < n; v += step) {
            h = corner(h, v);
        }
        return h;
    }

    /** The per-quad tables decideShading() and build() need, when the memo let finish() skip classifying. */
    private boolean ensureClassified() {
        if (!classified) {
            classified = ring ? classifyRing() : classify();
        }
        return classified;
    }

    /** What classify() / classifyRing() and the vertex hash found for one recorded batch (kind 0 = not ours). */
    private record Memo(byte kind, double[] shellH, long vhash, int n, long probe) {
    }

    private static final java.util.Map<Long, Memo> MEMO = new java.util.LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, Memo> eldest) {
            return size() > 8192;
        }
    };

    private boolean classified;

    private long key(long raw) {
        long h = mix(raw, shading * 7L + litMode);
        if (shading == LIT && light != null) {
            h = mix(h, light.hash);
        }
        return h;
    }

    /** The shading decision for one distinct batch (see finish). */
    private record Decision(int shading, int litMode, Lighting light, int[][] faceColors) {
    }

    private static final java.util.Map<Long, Decision> DECISIONS = new java.util.LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, Decision> eldest) {
            return size() > 4096;
        }
    };

    /** At logout, with the sphere cache. */
    public static void clearDecisions() {
        DECISIONS.clear();
        MEMO.clear();
    }

    private String describeShading() {
        if (ring) {
            return "ring, corner colours blended";
        }
        if (shading == LIT) {
            return litMode == Lighting.COLOR ? "sunlit (Cosmic Horizons formula, day side)"
                    : litMode == Lighting.ALPHA ? "sunlit (Cosmic Horizons formula, atmosphere glow)"
                    : "sunlit (Cosmic Horizons formula, night side)";
        }
        return shading == FACE_BLEND ? "face colours blended" : "corner colours blended";
    }

    private static long mix(long h, long v) {
        return (h ^ v) * 0x100000001B3L;
    }

    private VertexBuffer build(int segs) {
        VertexFormat fmt = textured ? DefaultVertexFormat.f_85819_ : DefaultVertexFormat.f_85815_;
        if (builder == null) {
            builder = new BufferBuilder(1 << 18);
        }
        builder.m_166779_(VertexFormat.Mode.QUADS, fmt);
        double[] t = new double[segs + 1];
        for (int k = 0; k <= segs; k++) {
            t[k] = ring ? (double) k / segs : 0.5 + 0.5 * Math.tan(((double) k / segs - 0.5) * (Math.PI / 2.0));
        }
        double[] one = {0.0, 1.0};
        int g = segs + 1;
        float[] gx = new float[g * g];
        float[] gy = new float[g * g];
        float[] gz = new float[g * g];
        float[] gu = new float[g * g];
        float[] gv = new float[g * g];
        int[] gc = new int[g * g];
        int emitted = 0;
        int quads = n >> 2;
        for (int q = 0; q < quads; q++) {
            int b = q * 4;
            if (face[q] < 0) {
                for (int v = 0; v < 4; v++) {
                    vertex(pos[3 * (b + v)], pos[3 * (b + v) + 1], pos[3 * (b + v) + 2], uv[2 * (b + v)], uv[2 * (b + v) + 1], col[b + v]);
                }
                emitted += 4;
                continue;
            }
            double h = half[q];
            // a ring trapezoid needs subdividing only along the ring: across it (the edge that points at the centre)
            // the square-to-circle map is linear, so one row is exact and 48 rows were 36,864 wasted vertices a layer
            double[] ts = t;
            double[] tt0 = t;
            if (ring) {
                // only a frame trapezoid has edges that point at the centre; a whole textured square keeps the grid
                double e01 = radialEdge(b, b + 1);
                double e03 = radialEdge(b, b + 3);
                if (Math.min(e01, e03) < 0.02) {
                    if (e01 <= e03) {
                        tt0 = one;
                    } else {
                        ts = one;
                    }
                }
            }
            int ns = ts.length - 1;
            int nt = tt0.length - 1;
            for (int i = 0; i <= ns; i++) {
                double s = ts[i];
                for (int j = 0; j <= nt; j++) {
                    double tt = tt0[j];
                    double w0 = (1 - s) * (1 - tt);
                    double w1 = (1 - s) * tt;
                    double w2 = s * tt;
                    double w3 = s * (1 - tt);
                    double px = w0 * pos[3 * b] + w1 * pos[3 * (b + 1)] + w2 * pos[3 * (b + 2)] + w3 * pos[3 * (b + 3)];
                    double py = w0 * pos[3 * b + 1] + w1 * pos[3 * (b + 1) + 1] + w2 * pos[3 * (b + 2) + 1] + w3 * pos[3 * (b + 3) + 1];
                    double pz = w0 * pos[3 * b + 2] + w1 * pos[3 * (b + 1) + 2] + w2 * pos[3 * (b + 2) + 2] + w3 * pos[3 * (b + 3) + 2];
                    int k = i * g + j;
                    double dx;
                    double dy;
                    double dz;
                    if (ring) {
                        // square distance -> round distance along the point's own direction
                        double cheb = Math.max(Math.abs(px), Math.abs(pz));
                        double r = Math.sqrt(px * px + pz * pz);
                        double f = r > 1e-12 ? cheb / r : 1.0;
                        gx[k] = (float) (px * f);
                        gy[k] = (float) py;
                        gz[k] = (float) (pz * f);
                        dx = 0;
                        dy = 1;
                        dz = 0;
                    } else {
                        double len = Math.sqrt(px * px + py * py + pz * pz);
                        dx = px / len;
                        dy = py / len;
                        dz = pz / len;
                        gx[k] = (float) (dx * h);
                        gy[k] = (float) (dy * h);
                        gz[k] = (float) (dz * h);
                    }
                    gu[k] = (float) (w0 * uv[2 * b] + w1 * uv[2 * (b + 1)] + w2 * uv[2 * (b + 2)] + w3 * uv[2 * (b + 3)]);
                    gv[k] = (float) (w0 * uv[2 * b + 1] + w1 * uv[2 * (b + 1) + 1] + w2 * uv[2 * (b + 2) + 1] + w3 * uv[2 * (b + 3) + 1]);
                    gc[k] = shadeCode(q, b, w0, w1, w2, w3, dx, dy, dz);
                }
            }
            for (int i = 0; i < ns; i++) {
                for (int j = 0; j < nt; j++) {
                    int k00 = i * g + j;
                    int k01 = i * g + j + 1;
                    int k11 = (i + 1) * g + j + 1;
                    int k10 = (i + 1) * g + j;
                    vertex(gx[k00], gy[k00], gz[k00], gu[k00], gv[k00], gc[k00]);
                    vertex(gx[k01], gy[k01], gz[k01], gu[k01], gv[k01], gc[k01]);
                    vertex(gx[k11], gy[k11], gz[k11], gu[k11], gv[k11], gc[k11]);
                    vertex(gx[k10], gy[k10], gz[k10], gu[k10], gv[k10], gc[k10]);
                }
            }
            emitted += 4 * ns * nt;
        }
        BufferBuilder.RenderedBuffer rendered = builder.m_231175_();
        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vbo.m_85921_();
        vbo.m_231221_(rendered);
        VertexBuffer.m_85931_();
        built = emitted;
        return vbo;
    }

    /** How far the edge a-b is from pointing at the ring's centre (|cross| in the ring plane, scaled by length). */
    private double radialEdge(int a, int b) {
        double ax = pos[3 * a];
        double az = pos[3 * a + 2];
        double bx = pos[3 * b];
        double bz = pos[3 * b + 2];
        double cross = Math.abs(ax * bz - az * bx);
        double len = Math.hypot(bx - ax, bz - az) * Math.hypot(ax, az);
        return len > 1e-12 ? cross / len : 0.0;
    }

    private void vertex(double x, double y, double z, float u, float v, int c) {
        if (textured) {
            builder.m_5483_(x, y, z).m_7421_(u, v).m_193479_(c).m_5752_();
        } else {
            builder.m_5483_(x, y, z).m_193479_(c).m_5752_();
        }
    }

    /**
     * Colour of a sphere point. FACE_BLEND (a cube shaded per face, the menu and sky cubes): weights d_a^2 sum to one,
     * so face centres keep their colour and the seams between faces disappear. LIT: Cosmic Horizons' own formula at
     * this normal. BILINEAR: the four corner colours of this face, as Cosmic Horizons blends them across a flat face.
     */
    private int shadeCode(int q, int b, double w0, double w1, double w2, double w3, double dx, double dy, double dz) {
        if (shading == LIT) {
            return light.color(litMode, dx, dy, dz);
        }
        if (shading == FACE_BLEND) {
            int[] row = faceColors[shellOf[q]];
            double xx = dx * dx;
            double yy = dy * dy;
            double zz = dz * dz;
            return blend(row[dx > 0 ? 1 : 0], xx, row[dy > 0 ? 3 : 2], yy, row[dz > 0 ? 5 : 4], zz, 0, 0);
        }
        return blend(col[b], w0, col[b + 1], w1, col[b + 2], w2, col[b + 3], w3);
    }

    private static int blend(int c0, double w0, int c1, double w1, int c2, double w2, int c3, double w3) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            double v = ((c0 >>> shift) & 0xFF) * w0 + ((c1 >>> shift) & 0xFF) * w1 + ((c2 >>> shift) & 0xFF) * w2 + ((c3 >>> shift) & 0xFF) * w3;
            int iv = (int) Math.round(v);
            out |= Math.max(0, Math.min(255, iv)) << shift;
        }
        return out;
    }
}
