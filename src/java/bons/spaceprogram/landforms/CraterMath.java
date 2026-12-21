package bons.spaceprogram.landforms;

/**
 * Craters of any size (space sweep 7, A1 crater_field). One candidate crater per cell of a square lattice, with a
 * power-law radius (far more small than large); every output is a sum or an extreme over the craters whose reach
 * covers the point. Pure maths: see LfMath.
 */
public final class CraterMath {
    private CraterMath() {
    }

    public static final int HEIGHT = 0, DISTANCE = 1, RADIUS = 2, INTERIOR = 3, RAYS = 4, AGE = 5;
    public static final String[] OUTPUTS = {"height", "distance", "radius", "interior", "rays", "age"};

    public static final class Params {
        public double cell = 512.0, density = 0.5, radiusMin = 20.0, radiusMax = 120.0, sizeExponent = 1.8, jitter = 1.0;
        public int search = 1;
        // the profile of one crater, in units of its radius R (depth and rim grow slower than R above complexAt)
        public double depth = 0.40, depthExp = 0.30, rim = 0.085, rimExp = 0.45, complexAt = 28.0, floor = 0.55;
        public int terraces = 4;
        public double terraceMix = 0.35, peak = 0.42, peakWidth = 0.13, ejectaPower = 3.0, reach = 3.2;
        // rays of the young craters
        public double rayFraction = 0.0, rayLength = 6.0, raySharpness = 6.0;
        public int rayMin = 9, rayMax = 16;

        /** The largest radius whose blanket still lies inside the search window. */
        public double radiusCap() {
            return Math.min(radiusMax, search * cell / reach);
        }

        public double depthOf(double r) {
            return r < complexAt ? depth * r : depth * complexAt * Math.pow(r / complexAt, depthExp);
        }

        public double rimOf(double r) {
            return r < complexAt ? rim * r : rim * complexAt * Math.pow(r / complexAt, rimExp);
        }
    }

    static double radius(Params p, double u, double cap) {
        double lo = Math.min(p.radiusMin, cap);
        if (cap <= lo) {
            return lo;
        }
        double s = p.sizeExponent;
        double a = Math.pow(lo, -s), b = Math.pow(cap, -s);
        return Math.pow(a + u * (b - a), -1.0 / s);
    }

    /** Height of one crater of radius r at the normalised distance x = distance / r. */
    public static double profile(Params p, double x, double r) {
        double depth = p.depthOf(r), rim = p.rimOf(r);
        if (x < 1.0) {
            if (r < p.complexAt) {
                double x2 = x * x;
                return -depth * (1.0 - x2) + rim * x2 * x2 * x2;
            }
            double wall = LfMath.clamp((x - p.floor) / (1.0 - p.floor), 0.0, 1.0);
            double terr = wall;
            if (p.terraces > 0) {
                terr = Math.floor(wall * p.terraces) / p.terraces * p.terraceMix + wall * (1.0 - p.terraceMix);
            }
            double q = x / p.peakWidth;
            return -depth * (1.0 - terr) + rim * wall * wall * wall + p.peak * depth * Math.exp(-q * q);
        }
        if (x >= p.reach) {
            return 0.0;
        }
        return rim * Math.pow(x, -p.ejectaPower) * (1.0 - LfMath.smoothstep(0.75 * p.reach, p.reach, x));
    }

    public static double eval(Params p, long seed, double x, double z, int output, LfMath.Field2 mask) {
        double inv = 1.0 / p.cell;
        long cx0 = LfMath.floor(x * inv), cz0 = LfMath.floor(z * inv);
        int s = p.search;
        double cap = p.radiusCap();
        double window = s * p.cell;
        double sum = 0.0, best = p.reach, bestR = 0.0, bestAge = 0.0, interior = 0.0, rays = 0.0;
        for (long iz = cz0 - s; iz <= cz0 + s; iz++) {
            for (long ix = cx0 - s; ix <= cx0 + s; ix++) {
                double roll = LfMath.u(seed, ix, iz, 0);
                if (roll >= p.density) {
                    continue;
                }
                double ccx = (ix + 0.5 + (LfMath.u(seed, ix, iz, 1) - 0.5) * p.jitter) * p.cell;
                double ccz = (iz + 0.5 + (LfMath.u(seed, ix, iz, 2) - 0.5) * p.jitter) * p.cell;
                if (mask != null && roll >= p.density * LfMath.clamp(mask.at(ccx, ccz), 0.0, 1.0)) {
                    continue;
                }
                double r = radius(p, LfMath.u(seed, ix, iz, 3), cap);
                double dx = x - ccx, dz = z - ccz;
                double d2 = dx * dx + dz * dz;
                double lim = Math.min(window, (output == RAYS ? Math.max(p.reach, p.rayLength) : p.reach) * r);
                if (d2 >= lim * lim) {
                    continue;
                }
                double dist = Math.sqrt(d2);
                double xn = dist / r;
                switch (output) {
                    case HEIGHT:
                        sum += profile(p, xn, r);
                        break;
                    case INTERIOR:
                        interior = Math.max(interior, 1.0 - LfMath.smoothstep(0.8, 1.0, xn));
                        break;
                    case RAYS: {
                        if (LfMath.u(seed, ix, iz, 4) >= p.rayFraction) {
                            break;
                        }
                        int n = p.rayMin + (int) (LfMath.u(seed, ix, iz, 5) * (p.rayMax - p.rayMin + 1));
                        double ph = LfMath.u(seed, ix, iz, 6) * LfMath.TAU;
                        double ang = Math.atan2(dz, dx);
                        double v = 0.0;
                        if (xn > 1.0) {
                            double pat = LfMath.clamp(Math.cos(ang * n + ph + 2.0 * Math.sin(ang * 3.0 + ph)), 0.0, 1.0);
                            double fall = LfMath.clamp(1.0 - dist / Math.min(r * p.rayLength, window), 0.0, 1.0);
                            v = Math.pow(pat, p.raySharpness) * fall * Math.sqrt(fall);
                        }
                        double q = (xn - 1.1) / 0.5;
                        v += 0.9 * Math.exp(-q * q);
                        rays = Math.max(rays, LfMath.clamp(v, 0.0, 1.0));
                        break;
                    }
                    default:
                        if (xn < best) {
                            best = xn;
                            bestR = r;
                            bestAge = LfMath.u(seed, ix, iz, 7);
                        }
                        break;
                }
            }
        }
        switch (output) {
            case HEIGHT:
                return sum;
            case INTERIOR:
                return interior;
            case RAYS:
                return rays;
            case RADIUS:
                return bestR;
            case AGE:
                return bestAge;
            default:
                return best;
        }
    }

    public static double min(Params p, int output) {
        if (output != HEIGHT) {
            return 0.0;
        }
        int n = (2 * p.search + 1) * (2 * p.search + 1);
        return -n * p.depthOf(p.radiusCap()) * 1.01 - 1.0;
    }

    public static double max(Params p, int output) {
        switch (output) {
            case HEIGHT: {
                int n = (2 * p.search + 1) * (2 * p.search + 1);
                double r = p.radiusCap();
                return n * (p.rimOf(r) + p.peak * p.depthOf(r)) * 1.01 + 1.0;
            }
            case DISTANCE:
                return p.reach;
            case RADIUS:
                return Math.max(p.radiusMax, p.radiusMin);
            default:
                return 1.0;
        }
    }
}
