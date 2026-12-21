package bons.spaceprogram.giants;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * bons_space_program:giant_clouds (2.6.18, space sweep 7 JU4 "cloud banks that look like cloud" and NE2 "jet streaks";
 * lane giants_deep; the owner 2026-11-22 "DO IT ALL!").
 *
 * <p>Placed once per chunk (an empty placement list: the origin is the chunk's corner) on the five gas giants, it fills
 * its own chunk, and only its own chunk, with the giant's existing cloud blocks from fields that are seeded functions of
 * the world position, so neighbouring chunks draw one continuous bank. The fields are density functions in router slots
 * the giants never use (aquifers and ore veins are off there; tools/giants_terrain.py writes them), read through the
 * world's RandomState, which wired them with the world's seed: {@code vein_toggle} = a band's sheet thickness in blocks
 * (2D; the band is chosen by the y it is read at), {@code vein_ridged} = the band's base height (2D), {@code barrier} =
 * billow (3D, blocks), {@code vein_gap} = Neptune's streak half width minus the distance to the streak's line (2D),
 * {@code erosion} = the A9 storm distance in radii (2D; 0 on a giant without a storm).
 *
 * <p>Cloud bands: thickness and base are read on a 2-block lattice (9 x 9 per chunk) and interpolated between its corners
 * (a 4-block lattice drew a tower's flanks as straight facets); the billow on a 4 x 4 x 4 lattice, interpolated in three
 * dimensions. A block of a band is cloud where
 * {@code min(y - base, base + thickness - y) + billow >= 0}: a sheet with a level-ish base and a rolling top, rising into
 * towers where the thickness grows, open where it is negative. Streak layers are read per column (a line a few blocks
 * wide would vanish between the lattice's corners) where the corners say a line is near: one block thick, two along the
 * line's core. Everything is written into air only, never over a deck, a tower or a site's block.
 *
 * <p>Clear zones (no unasked restriction: a bank must never enclose a site or the arrival column): nothing within
 * {@code clear_xz} blocks (thinning over {@code fade} more) of any structure piece box that reaches this chunk or its
 * eight neighbours, within {@code clear_y} blocks of the box's height; nothing within {@code clear_origin} of the world's
 * origin (the arrival column, where Cosmic Horizons lands a player who picks no spot); nothing inside the storms
 * ({@code storm_clear} / {@code streak_storm_clear} radii; 0 = no storm on this giant). The landing height (Cosmic
 * Horizons' 550, raised by CosmicLandingHold over MOTION_BLOCKING ground) never sees a cloud block: they have no
 * collision, so they are not in that heightmap.
 *
 * <p>Cost: 81 lattice reads (every 2 blocks) of two 2D slots per band, the billow only in the 4 x 4 cells a sheet can
 * reach, a streak layer per column only in cells next to a line; a read of the chunk's own section for each candidate
 * block (an all-air section answers at once), the chunk's setBlockState for each cloud block (look round of
 * 2026-11-23, cost task: no WorldGenRegion lookups; the same blocks: the region's setBlock adds only a POI check, block
 * entity and post-processing work, none of which a cloud block has). SRG names, no refmap (the pack's toolchain).
 *
 * <p>Threads: one instance serves every worker thread, so it holds nothing mutable (all state is local to a call); the
 * config, its layers and streaks are records (value identity, as the lead asked of anything that can be mentioned
 * twice). The router slots it reads hold no marker, so NoiseChunk builds no cache for them.
 */
public class GiantClouds extends Feature<GiantClouds.Config> {
    public GiantClouds(Codec<Config> codec) {
        super(codec);
    }

    /** A cloud band: thickness and base read at {@code sample_y}; blocks laid between {@code min_y} and {@code max_y}. */
    public record Layer(BlockState state, int sampleY, int minY, int maxY) {
        public static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.f_61039_.fieldOf("state").forGetter(Layer::state),
                Codec.intRange(-2048, 2048).fieldOf("sample_y").forGetter(Layer::sampleY),
                Codec.intRange(-2048, 2048).fieldOf("min_y").forGetter(Layer::minY),
                Codec.intRange(-2048, 2048).fieldOf("max_y").forGetter(Layer::maxY)
        ).apply(i, Layer::new));
    }

    /** A streak layer: the streak slot read at {@code sample_y}, laid at {@code y} (and y + 1 where it exceeds core). */
    public record Streak(BlockState state, int sampleY, int y, float core) {
        public static final Codec<Streak> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.f_61039_.fieldOf("state").forGetter(Streak::state),
                Codec.intRange(-2048, 2048).fieldOf("sample_y").forGetter(Streak::sampleY),
                Codec.intRange(-2048, 2048).fieldOf("y").forGetter(Streak::y),
                Codec.floatRange(0.0F, 64.0F).optionalFieldOf("core", 1.5F).forGetter(Streak::core)
        ).apply(i, Streak::new));
    }

    public record Config(List<Layer> layers, List<Streak> streaks, int clearXz, int clearY, int fade, int clearOrigin,
                         float stormClear, float streakStormClear) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Layer.CODEC.listOf().optionalFieldOf("layers", List.of()).forGetter(Config::layers),
                Streak.CODEC.listOf().optionalFieldOf("streaks", List.of()).forGetter(Config::streaks),
                Codec.intRange(0, 64).optionalFieldOf("clear_xz", 10).forGetter(Config::clearXz),
                Codec.intRange(0, 64).optionalFieldOf("clear_y", 10).forGetter(Config::clearY),
                Codec.intRange(1, 64).optionalFieldOf("fade", 10).forGetter(Config::fade),
                Codec.intRange(0, 256).optionalFieldOf("clear_origin", 24).forGetter(Config::clearOrigin),
                Codec.floatRange(0.0F, 2.0F).optionalFieldOf("storm_clear", 0.0F).forGetter(Config::stormClear),
                Codec.floatRange(0.0F, 2.0F).optionalFieldOf("streak_storm_clear", 0.0F).forGetter(Config::streakStormClear)
        ).apply(i, Config::new));
    }

    /** A structure's box near this chunk, with its clear factor per column (1 = untouched, 0 = clear). */
    private record Site(int minY, int maxY, float[] f) {
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.m_159774_();
        Config c = context.m_159778_();
        ServerLevel server = level.m_6018_();
        NoiseRouter router = server.m_7726_().m_214994_().m_224578_();
        BlockPos origin = context.m_159777_();
        int cx = origin.m_123341_() >> 4;
        int cz = origin.m_123343_() >> 4;
        int x0 = cx << 4;
        int z0 = cz << 4;
        // the clear factor of every column: the origin's disc and the storms (sites are per height, below)
        float[] open = new float[256];
        float[] openStreak = new float[256];
        boolean any = false;
        boolean anyStreak = false;
        double[][] storm = c.stormClear() > 0.0F || c.streakStormClear() > 0.0F ? corners(router.f_209387_(), x0, 0, z0) : null;
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = x0 + dx;
                int z = z0 + dz;
                float f = ramp((float) Math.sqrt((double) x * x + (double) z * z), c.clearOrigin(), c.fade());
                float g = f;
                if (storm != null) {
                    double s = bilerp(storm, dx, dz);
                    if (c.stormClear() > 0.0F) {
                        f = Math.min(f, (float) Math.max(0.0, Math.min(1.0, (s - c.stormClear()) / 0.04)));
                    }
                    if (c.streakStormClear() > 0.0F) {
                        g = Math.min(g, (float) Math.max(0.0, Math.min(1.0, (s - c.streakStormClear()) / 0.04)));
                    }
                }
                open[dz * 16 + dx] = f;
                openStreak[dz * 16 + dx] = g;
                any |= f > 0.0F;
                anyStreak |= g > 0.0F;
            }
        }
        if (!any && !anyStreak) {
            return false;
        }
        List<Site> sites = sites(level, c, cx, cz, x0, z0);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        ChunkAccess chunk = level.m_6325_(cx, cz);                 // this feature's own chunk: every read and write is in it
        int placed = 0;
        if (any) {
            for (Layer layer : c.layers()) {
                placed += band(chunk, router, c, layer, sites, open, x0, z0, pos);
            }
        }
        if (anyStreak) {
            for (Streak streak : c.streaks()) {
                placed += streak(chunk, router, streak, sites, openStreak, x0, z0, pos);
            }
        }
        return placed > 0;
    }

    /** The block at (x0 + dx, y, z0 + dz) of the feature's own chunk is air (read from its section; an all-air section
     *  answers without a palette read): the same answer as the region's getBlockState, without its chunk lookup. */
    private static boolean isAir(ChunkAccess chunk, int dx, int y, int dz) {
        LevelChunkSection s = chunk.m_183278_(chunk.m_151564_(y));
        return s.m_188008_() || s.m_62982_(dx, y & 15, dz).m_60795_();
    }

    // ------------------------------------------------------------------------------------------------ cloud bands

    private static int band(ChunkAccess chunk, NoiseRouter router, Config c, Layer layer, List<Site> sites, float[] open,
                            int x0, int z0, BlockPos.MutableBlockPos pos) {
        DensityFunction billowFn = router.f_209378_();
        double bmax = Math.max(Math.abs(billowFn.m_207402_()), Math.abs(billowFn.m_207401_()));
        // thickness and base on a 2-block lattice (9 x 9): towers rise steeply, and a 4-block lattice drew their flanks
        // as straight facets; bilinear between 2-block corners never exceeds the corners, so the cell gate stays exact
        double[][] thick = corners2(router.f_209392_(), x0, layer.sampleY(), z0);
        double[][] base = corners2(router.f_209393_(), x0, layer.sampleY(), z0);
        int minY = layer.minY();
        int rows = (layer.maxY() - minY) / 4 + 2;
        double[][][] billow = new double[5][5][];
        boolean noSites = sites.isEmpty();
        int placed = 0;
        for (int ci = 0; ci < 8; ci++) {
            for (int ck = 0; ck < 8; ck++) {
                double tmax = Math.max(Math.max(thick[ci][ck], thick[ci + 1][ck]), Math.max(thick[ci][ck + 1], thick[ci + 1][ck + 1]));
                if (tmax * 0.5 + bmax < 0.0) {
                    continue;                                   // no block of this cell can reach the sheet
                }
                for (int ddz = 0; ddz < 2; ddz++) {
                    for (int ddx = 0; ddx < 2; ddx++) {
                        int dx = ci * 2 + ddx;
                        int dz = ck * 2 + ddz;
                        float f = open[dz * 16 + dx];
                        if (f <= 0.0F) {
                            continue;
                        }
                        double t = bilerp2(thick, dx, dz);
                        double b = bilerp2(base, dx, dz);
                        int ylo = Math.max(minY, (int) Math.ceil(b - bmax));
                        int yhi = Math.min(layer.maxY(), (int) Math.floor(b + Math.max(t, 0.0) + bmax));
                        // the billow column (cost task, 2026-11-23): the eight lattice points of a 4-block row are looked
                        // up once per row, not once per block; the arithmetic is the per-block lookup's it replaced, step
                        // for step (y first: a + ty * (b - a), then x, then z), so every value is the same double
                        int i = dx >> 2;
                        int k = dz >> 2;
                        double tx = (dx & 3) * 0.25;
                        double tz = (dz & 3) * 0.25;
                        int rowAt = Integer.MIN_VALUE;
                        double a00 = 0.0, s00 = 0.0, a10 = 0.0, s10 = 0.0, a01 = 0.0, s01 = 0.0, a11 = 0.0, s11 = 0.0;
                        for (int y = ylo; y <= yhi; y++) {
                            float g = noSites ? f : Math.min(f, siteFactor(sites, dz * 16 + dx, y));
                            if (g <= 0.0F) {
                                continue;
                            }
                            double te = g >= 1.0F ? t : t * g - 6.0 * (1.0 - g);
                            int r = (y - minY) >> 2;
                            if (r != rowAt) {
                                rowAt = r;
                                double v000 = point(router, billow, minY, rows, x0, z0, i, k, r);
                                double v100 = point(router, billow, minY, rows, x0, z0, i + 1, k, r);
                                double v010 = point(router, billow, minY, rows, x0, z0, i, k, r + 1);
                                double v110 = point(router, billow, minY, rows, x0, z0, i + 1, k, r + 1);
                                double v001 = point(router, billow, minY, rows, x0, z0, i, k + 1, r);
                                double v101 = point(router, billow, minY, rows, x0, z0, i + 1, k + 1, r);
                                double v011 = point(router, billow, minY, rows, x0, z0, i, k + 1, r + 1);
                                double v111 = point(router, billow, minY, rows, x0, z0, i + 1, k + 1, r + 1);
                                a00 = v000;
                                s00 = v010 - v000;
                                a10 = v100;
                                s10 = v110 - v100;
                                a01 = v001;
                                s01 = v011 - v001;
                                a11 = v101;
                                s11 = v111 - v101;
                            }
                            double ty = ((y - minY) & 3) * 0.25;
                            double p00 = a00 + ty * s00;
                            double p10 = a10 + ty * s10;
                            double p01 = a01 + ty * s01;
                            double p11 = a11 + ty * s11;
                            double d = Math.min(y - b, b + te - y) + lerp(tz, lerp(tx, p00, p10), lerp(tx, p01, p11));
                            if (d < 0.0) {
                                continue;
                            }
                            if (isAir(chunk, dx, y, dz)) {
                                pos.m_122178_(x0 + dx, y, z0 + dz);
                                chunk.m_6978_(pos, layer.state(), false);
                                placed++;
                            }
                        }
                    }
                }
            }
        }
        return placed;
    }

    /** The billow lattice point (i, k, r) (every 4 blocks from x0, z0 and minY), read lazily once per chunk; the band loop
     *  interpolates between them y first (the plane at this height), then x, then z: the same order as the lane's twin
     *  (work/clouds_sim.py). */
    private static double point(NoiseRouter router, double[][][] lattice, int minY, int rows, int x0, int z0, int i, int k, int r) {
        double[] column = lattice[i][k];
        if (column == null) {
            column = new double[rows];
            java.util.Arrays.fill(column, Double.NaN);
            lattice[i][k] = column;
        }
        double v = column[r];
        if (Double.isNaN(v)) {
            v = router.f_209378_().m_207386_(new DensityFunction.SinglePointContext(x0 + i * 4, minY + r * 4, z0 + k * 4));
            column[r] = v;
        }
        return v;
    }

    // ------------------------------------------------------------------------------------------------ jet streaks

    private static int streak(ChunkAccess chunk, NoiseRouter router, Streak s, List<Site> sites, float[] open, int x0, int z0,
                              BlockPos.MutableBlockPos pos) {
        DensityFunction fn = router.f_209394_();
        double[][] near = corners(fn, x0, s.sampleY(), z0);
        int placed = 0;
        for (int ci = 0; ci < 4; ci++) {
            for (int ck = 0; ck < 4; ck++) {
                // the value is a half width minus a distance: it changes by at most one per block, and a column is at
                // most 2.83 blocks from a corner of its cell, so a cell whose corners are all below -3 holds no streak
                double vmax = Math.max(Math.max(near[ci][ck], near[ci + 1][ck]), Math.max(near[ci][ck + 1], near[ci + 1][ck + 1]));
                if (vmax < -3.0) {
                    continue;
                }
                for (int ddz = 0; ddz < 4; ddz++) {
                    for (int ddx = 0; ddx < 4; ddx++) {
                        int dx = ci * 4 + ddx;
                        int dz = ck * 4 + ddz;
                        int col = dz * 16 + dx;
                        if (open[col] <= 0.0F) {
                            continue;
                        }
                        double v = fn.m_207386_(new DensityFunction.SinglePointContext(x0 + dx, s.sampleY(), z0 + dz));
                        v = v * open[col] - 2.0 * (1.0 - open[col]);
                        if (v < 0.0) {
                            continue;
                        }
                        int top = v > s.core() ? s.y() + 1 : s.y();
                        for (int y = s.y(); y <= top; y++) {
                            if (siteFactor(sites, col, y) < 1.0F) {
                                continue;
                            }
                            if (isAir(chunk, dx, y, dz)) {
                                pos.m_122178_(x0 + dx, y, z0 + dz);
                                chunk.m_6978_(pos, s.state(), false);
                                placed++;
                            }
                        }
                    }
                }
            }
        }
        return placed;
    }

    // ------------------------------------------------------------------------------------------------ sites

    /**
     * Every structure whose pieces reach this chunk or one of its eight neighbours (their references, written at
     * STRUCTURE_REFERENCES), with a start inside the feature step's region (8 chunks): its whole bounding box, as a clear
     * factor per column of this chunk. A start outside the region is skipped (no structure on the giants is that large).
     */
    private static List<Site> sites(WorldGenLevel level, Config c, int cx, int cz, int x0, int z0) {
        List<Site> out = new ArrayList<>();
        Map<StructureStart, Boolean> seen = new IdentityHashMap<>();
        float reach = c.clearXz() + c.fade();
        for (int ox = -1; ox <= 1; ox++) {
            for (int oz = -1; oz <= 1; oz++) {
                ChunkAccess chunk = level.m_6522_(cx + ox, cz + oz, ChunkStatus.f_62315_, false);
                if (chunk == null) {
                    continue;
                }
                for (Map.Entry<Structure, LongSet> e : chunk.m_62769_().entrySet()) {
                    for (LongIterator it = e.getValue().iterator(); it.hasNext(); ) {
                        long at = it.nextLong();
                        int sx = ChunkPos.m_45592_(at);
                        int sz = ChunkPos.m_45602_(at);
                        if (Math.abs(sx - cx) > 8 || Math.abs(sz - cz) > 8) {
                            continue;
                        }
                        ChunkAccess startChunk = level.m_6522_(sx, sz, ChunkStatus.f_62315_, false);
                        StructureStart start = startChunk == null ? null : startChunk.m_213652_(e.getKey());
                        if (start == null || !start.m_73603_() || seen.put(start, Boolean.TRUE) != null) {
                            continue;
                        }
                        BoundingBox box = start.m_73601_();
                        float[] f = new float[256];
                        boolean near = false;
                        for (int dz = 0; dz < 16; dz++) {
                            for (int dx = 0; dx < 16; dx++) {
                                int x = x0 + dx;
                                int z = z0 + dz;
                                int bx = Math.max(0, Math.max(box.m_162395_() - x, x - box.m_162399_()));
                                int bz = Math.max(0, Math.max(box.m_162398_() - z, z - box.m_162401_()));
                                float dist = (float) Math.sqrt((double) bx * bx + (double) bz * bz);
                                f[dz * 16 + dx] = ramp(dist, c.clearXz(), c.fade());
                                near |= dist < reach;
                            }
                        }
                        if (near) {
                            out.add(new Site(box.m_162396_() - c.clearY(), box.m_162400_() + c.clearY(), f));
                        }
                    }
                }
            }
        }
        return out;
    }

    private static float siteFactor(List<Site> sites, int col, int y) {
        float f = 1.0F;
        for (int i = 0; i < sites.size(); i++) {
            Site s = sites.get(i);
            if (y >= s.minY() && y <= s.maxY()) {
                f = Math.min(f, s.f()[col]);
            }
        }
        return f;
    }

    // ------------------------------------------------------------------------------------------------ helpers

    /** 0 within {@code clear} blocks, rising to 1 over {@code fade} more. */
    private static float ramp(float dist, int clear, int fade) {
        return Math.max(0.0F, Math.min(1.0F, (dist - clear) / (float) fade));
    }

    /** A 2D function at the 5 x 5 corners (every 4 blocks) of the chunk at x0, z0, read at height y: [i][k] = x0 + 4i, z0 + 4k. */
    private static double[][] corners(DensityFunction fn, int x0, int y, int z0) {
        double[][] v = new double[5][5];
        for (int i = 0; i < 5; i++) {
            for (int k = 0; k < 5; k++) {
                v[i][k] = fn.m_207386_(new DensityFunction.SinglePointContext(x0 + i * 4, y, z0 + k * 4));
            }
        }
        return v;
    }

    /** The same on a 2-block lattice: 9 x 9 corners, [i][k] = x0 + 2i, z0 + 2k. */
    private static double[][] corners2(DensityFunction fn, int x0, int y, int z0) {
        double[][] v = new double[9][9];
        for (int i = 0; i < 9; i++) {
            for (int k = 0; k < 9; k++) {
                v[i][k] = fn.m_207386_(new DensityFunction.SinglePointContext(x0 + i * 2, y, z0 + k * 2));
            }
        }
        return v;
    }

    private static double bilerp2(double[][] v, int dx, int dz) {
        int i = dx >> 1;
        int k = dz >> 1;
        double tx = (dx & 1) * 0.5;
        double tz = (dz & 1) * 0.5;
        return lerp(tz, lerp(tx, v[i][k], v[i + 1][k]), lerp(tx, v[i][k + 1], v[i + 1][k + 1]));
    }

    private static double bilerp(double[][] v, int dx, int dz) {
        int i = dx >> 2;
        int k = dz >> 2;
        double tx = (dx & 3) * 0.25;
        double tz = (dz & 3) * 0.25;
        return lerp(tz, lerp(tx, v[i][k], v[i + 1][k]), lerp(tx, v[i][k + 1], v[i + 1][k + 1]));
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }
}
