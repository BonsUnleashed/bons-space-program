package bons.spaceprogram.landforms;

/**
 * Long lines (space sweep 7, A1 lineaments): ridges, troughs and one-sided cliffs that run for kilometres. One
 * candidate line per lattice cell: a straight segment or a circular arc with a random bearing, length and bend.
 * "distance" is the distance to the nearest line in blocks (capped at reach), "signed" the same with a sign
 * (positive on the left of the line's direction: a scarp is a step in it), "taper" 1 along the line and 0 at its two
 * ends, "along" the position along the line in -1..1, "weight" a number per line in 0.5..1. Pure maths.
 *
 * <p>A long line reaches many cells, so one point looks at up to 17 x 17 candidates. Two caches keep that cheap: the
 * line of each cell is computed once (a direct-mapped table per parameter set), and the five outputs of a point are
 * computed together and remembered per thread, so a recipe that reads distance, taper and weight pays once.
 */
public final class LineamentMath {
    private LineamentMath() {
    }

    public static final int DISTANCE = 0, SIGNED = 1, TAPER = 2, ALONG = 3, WEIGHT = 4;
    public static final String[] OUTPUTS = {"distance", "signed", "taper", "along", "weight"};

    /** The line of one lattice cell. */
    static final class Seg {
        final long seed, ix, iz;
        final boolean exists;
        final double cx, cz, tx, tz, half, k, weight;

        Seg(long seed, Params p, long ix, long iz) {
            this.seed = seed;
            this.ix = ix;
            this.iz = iz;
            this.exists = LfMath.u(seed, ix, iz, 0) < p.density;
            if (!exists) {
                cx = cz = tx = tz = half = k = weight = 0.0;
                return;
            }
            cx = (ix + LfMath.u(seed, ix, iz, 1)) * p.cell;
            cz = (iz + LfMath.u(seed, ix, iz, 2)) * p.cell;
            half = 0.5 * (p.lengthMin + LfMath.u(seed, ix, iz, 3) * (p.lengthMax - p.lengthMin));
            double az = Math.toRadians(p.azimuth + (2.0 * LfMath.u(seed, ix, iz, 4) - 1.0) * p.spread);
            tx = Math.sin(az);
            tz = -Math.cos(az);
            k = (2.0 * LfMath.u(seed, ix, iz, 5) - 1.0) * p.curvature;
            weight = 0.5 + 0.5 * LfMath.u(seed, ix, iz, 6);
        }
    }

    public static final class Params {
        public double cell = 1400.0, density = 0.7, lengthMin = 1500.0, lengthMax = 5000.0;
        /** Compass bearing in degrees (0 = north = -z, 90 = east = +x) and the spread around it (180 = any). */
        public double azimuth = 0.0, spread = 180.0;
        /** Largest bend, 1 / radius of curvature in blocks (0 = straight). */
        public double curvature = 0.0;
        public double reach = 200.0;
        /** Made on first use (2.6.18): the game builds many copies of a function that are never asked for a value. */
        private Seg[] cache;
        private long key;
        private boolean keyed;

        public int search() {
            int s = (int) Math.ceil((lengthMax * 0.5 + reach) / cell) + 1;
            return Math.min(Math.max(s, 1), 8);
        }

        long key() {
            if (!keyed) {
                long h = 0x51AFD7ED558CCDL;
                for (double v : new double[]{cell, density, lengthMin, lengthMax, azimuth, spread, curvature, reach}) {
                    h = LfMath.mix(h ^ Double.doubleToLongBits(v));
                }
                key = h;
                keyed = true;
            }
            return key;
        }

        Seg seg(long seed, long ix, long iz) {
            int slot = (int) (LfMath.mix(ix * 0x9E3779B97F4A7C15L + iz) & 4095L);
            Seg[] table = cache;
            if (table == null) {
                table = new Seg[4096];      // two threads may each make one: the loser's entries are recomputed, nothing more
                cache = table;
            }
            Seg s = table[slot];
            if (s == null || s.ix != ix || s.iz != iz || s.seed != seed) {
                s = new Seg(seed, this, ix, iz);   // every field of a Seg is final: safe to hand to another thread
                table[slot] = s;
            }
            return s;
        }
    }

    /** The five outputs of the last points this thread asked for. */
    private static final class Memo {
        static final int SIZE = 256;
        final long[] key = new long[SIZE * 3];
        final boolean[] used = new boolean[SIZE];
        final double[] value = new double[SIZE * 5];
    }

    private static final ThreadLocal<Memo> MEMO = ThreadLocal.withInitial(Memo::new);

    public static double eval(Params p, long seed, double x, double z, int output) {
        Memo m = MEMO.get();
        long xb = Double.doubleToRawLongBits(x), zb = Double.doubleToRawLongBits(z), pk = p.key() ^ seed;
        int slot = (int) (LfMath.mix(xb * 31L + zb * 17L + pk) & (Memo.SIZE - 1));
        int k = slot * 3, v = slot * 5;
        if (!(m.used[slot] && m.key[k] == xb && m.key[k + 1] == zb && m.key[k + 2] == pk)) {
            compute(p, seed, x, z, m.value, v);
            m.key[k] = xb;
            m.key[k + 1] = zb;
            m.key[k + 2] = pk;
            m.used[slot] = true;
        }
        return m.value[v + output];
    }

    static void compute(Params p, long seed, double x, double z, double[] out, int at) {
        double inv = 1.0 / p.cell;
        long cx0 = LfMath.floor(x * inv), cz0 = LfMath.floor(z * inv);
        int s = p.search();
        double best = p.reach, bestSigned = p.reach, bestTaper = 0.0, bestAlong = 0.0, bestWeight = 0.0;
        for (long iz = cz0 - s; iz <= cz0 + s; iz++) {
            for (long ix = cx0 - s; ix <= cx0 + s; ix++) {
                Seg g = p.seg(seed, ix, iz);
                if (!g.exists) {
                    continue;
                }
                double rx = x - g.cx, rz = z - g.cz;
                double half = g.half;
                double lim = half + p.reach;
                if (rx * rx + rz * rz >= lim * lim) {
                    continue;
                }
                double tx = g.tx, tz = g.tz;
                double nx = tz, nz = -tx;                               // left of the direction of travel
                double d, sd, along;
                if (Math.abs(g.k) < 1.0e-7) {
                    double a = rx * tx + rz * tz, perp = rx * nx + rz * nz;
                    if (Math.abs(perp) >= best) {
                        continue;
                    }
                    along = a / half;
                    if (Math.abs(a) <= half) {
                        d = Math.abs(perp);
                    } else {
                        double e = Math.abs(a) - half;
                        d = Math.sqrt(e * e + perp * perp);
                    }
                    sd = perp >= 0.0 ? d : -d;
                } else {
                    double sign = g.k > 0.0 ? 1.0 : -1.0;
                    double rho = 1.0 / Math.abs(g.k);
                    double halfArc = Math.min(half, 0.9 * Math.PI * rho);
                    double ox = g.cx + nx * sign * rho, oz = g.cz + nz * sign * rho;
                    double e0x = -nx * sign, e0z = -nz * sign;          // from the centre of curvature to the line's middle
                    double vx = x - ox, vz = z - oz;
                    double dist = Math.sqrt(vx * vx + vz * vz);
                    if (Math.abs(dist - rho) >= best) {
                        continue;
                    }
                    double phi = Math.atan2(vx * tx + vz * tz, vx * e0x + vz * e0z);
                    double arc = phi * rho;
                    along = arc / halfArc;
                    double side = (rho - dist) * sign;
                    if (Math.abs(arc) <= halfArc) {
                        d = Math.abs(dist - rho);
                    } else {
                        double ea = (arc > 0.0 ? halfArc : -halfArc) / rho;
                        double ex = ox + rho * (e0x * Math.cos(ea) + tx * Math.sin(ea));
                        double ez = oz + rho * (e0z * Math.cos(ea) + tz * Math.sin(ea));
                        double qx = x - ex, qz = z - ez;
                        d = Math.sqrt(qx * qx + qz * qz);
                    }
                    sd = side >= 0.0 ? d : -d;
                }
                if (d < best) {
                    best = d;
                    bestSigned = sd;
                    bestAlong = LfMath.clamp(along, -1.0, 1.0);
                    bestTaper = 1.0 - LfMath.smoothstep(0.7, 1.0, Math.abs(along));
                    bestWeight = g.weight;
                }
            }
        }
        out[at + DISTANCE] = best;
        out[at + SIGNED] = bestSigned;
        out[at + TAPER] = bestTaper;
        out[at + ALONG] = bestAlong;
        out[at + WEIGHT] = bestWeight;
    }

    public static double min(Params p, int output) {
        switch (output) {
            case SIGNED:
                return -p.reach;
            case ALONG:
                return -1.0;
            default:
                return 0.0;
        }
    }

    public static double max(Params p, int output) {
        switch (output) {
            case DISTANCE:
            case SIGNED:
                return p.reach;
            default:
                return 1.0;
        }
    }
}
