package bons.spaceprogram.landforms;

/**
 * Polygons (space sweep 7, A1 cells): a jittered Voronoi tiling. "edge" is the true distance to the nearest cell
 * border in blocks (troughs between convection cells), "center" the distance to the cell's site in half cell sizes
 * (domes), "value" a number per cell in -1..1 (a raft's own height) and "tilt" a plane per cell in blocks (a raft's
 * own slope). Pure maths.
 */
public final class CellsMath {
    private CellsMath() {
    }

    public static final int EDGE = 0, CENTER = 1, VALUE = 2, TILT = 3;
    public static final String[] OUTPUTS = {"edge", "center", "value", "tilt"};

    public static final class Params {
        public double cell = 240.0, jitter = 0.85, tilt = 0.1;
    }

    public static double eval(Params p, long seed, double x, double z, int output) {
        double inv = 1.0 / p.cell;
        long cx0 = LfMath.floor(x * inv), cz0 = LfMath.floor(z * inv);
        double[] sx = new double[25], sz = new double[25];
        double best = Double.MAX_VALUE;
        int bi = 0;
        long bix = 0, biz = 0;
        int n = 0;
        for (long iz = cz0 - 2; iz <= cz0 + 2; iz++) {
            for (long ix = cx0 - 2; ix <= cx0 + 2; ix++) {
                double px = (ix + 0.5 + (LfMath.u(seed, ix, iz, 0) - 0.5) * p.jitter) * p.cell;
                double pz = (iz + 0.5 + (LfMath.u(seed, ix, iz, 1) - 0.5) * p.jitter) * p.cell;
                sx[n] = px;
                sz[n] = pz;
                double dx = x - px, dz = z - pz;
                double d2 = dx * dx + dz * dz;
                if (d2 < best) {
                    best = d2;
                    bi = n;
                    bix = ix;
                    biz = iz;
                }
                n++;
            }
        }
        switch (output) {
            case CENTER:
                return Math.sqrt(best) / (0.5 * p.cell);
            case VALUE:
                return 2.0 * LfMath.u(seed, bix, biz, 2) - 1.0;
            case TILT: {
                double gx = p.tilt * (2.0 * LfMath.u(seed, bix, biz, 3) - 1.0);
                double gz = p.tilt * (2.0 * LfMath.u(seed, bix, biz, 4) - 1.0);
                return gx * (x - sx[bi]) + gz * (z - sz[bi]);
            }
            default: {
                double edge = Double.MAX_VALUE;
                double ax = sx[bi], az = sz[bi];
                for (int j = 0; j < 25; j++) {
                    if (j == bi) {
                        continue;
                    }
                    double ex = sx[j] - ax, ez = sz[j] - az;
                    double len = Math.sqrt(ex * ex + ez * ez);
                    if (len < 1.0e-9) {
                        continue;
                    }
                    double dx = x - sx[j], dz = z - sz[j];
                    double d = (dx * dx + dz * dz - best) / (2.0 * len);
                    if (d < edge) {
                        edge = d;
                    }
                }
                return edge;
            }
        }
    }

    public static double min(Params p, int output) {
        switch (output) {
            case VALUE:
                return -1.0;
            case TILT:
                return -Math.abs(p.tilt) * p.cell * 3.0;
            default:
                return 0.0;
        }
    }

    public static double max(Params p, int output) {
        switch (output) {
            case VALUE:
                return 1.0;
            case TILT:
                return Math.abs(p.tilt) * p.cell * 3.0;
            case CENTER:
                return 4.0;
            default:
                return p.cell * 2.0;
        }
    }
}
