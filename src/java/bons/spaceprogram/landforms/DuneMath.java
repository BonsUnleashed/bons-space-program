package bons.spaceprogram.landforms;

/**
 * Dune fields and bands (space sweep 7, A1 dunes and bands). Dunes: crests a wavelength apart marching one way, a
 * gentle windward side and a steep lee side, crests that wander, fork and differ in height. Bands: a wave across
 * the whole world along one bearing (belts and zones of a gas giant by latitude). Pure maths.
 */
public final class DuneMath {
    private DuneMath() {
    }

    public static final int HEIGHT = 0, CREST = 1;
    public static final String[] OUTPUTS = {"height", "crest"};
    public static final int SINE = 0, TRIANGLE = 1, SAW = 2, LINEAR = 3;
    public static final String[] SHAPES = {"sine", "triangle", "saw", "linear"};

    public static final class Params {
        public double wavelength = 28.0, height = 6.0;
        /** Compass bearing the dunes march toward, in degrees (0 = north = -z, 90 = east = +x). */
        public double azimuth = 90.0;
        /** Where the crest sits in one wavelength (0.5 = symmetric, 0.75 = long windward side, short steep lee). */
        public double lee = 0.72;
        public double warp = 0.35, warpScale = 160.0, crescent = 0.4;
        double tx = 1.0, tz = 0.0;

        public Params prepare() {
            double a = Math.toRadians(azimuth);
            tx = Math.sin(a);
            tz = -Math.cos(a);
            return this;
        }
    }

    public static double eval(Params p, long seed, double x, double z, int output) {
        double u = (x * p.tx + z * p.tz) / p.wavelength;
        double v = (x * p.tz - z * p.tx) / p.wavelength;
        double n1 = LfMath.value2(seed, x / p.warpScale, z / p.warpScale);
        double n2 = LfMath.value(seed ^ 0x2545F4914F6CDD1DL, x / (p.warpScale * 2.5), z / (p.warpScale * 2.5));
        double ph = u + p.warp * (n1 - 0.5) * 4.0 + p.crescent * 0.5 * Math.sin(LfMath.TAU * (v * 0.37 + n2));
        long row = LfMath.floor(ph);
        double f = ph - row;
        double h;
        if (f < p.lee) {
            double t = f / p.lee;
            h = t * Math.sqrt(Math.sqrt(t));                      // t^1.25: a long gentle rise
        } else {
            h = 1.0 - LfMath.smoothstep(0.0, 1.0, (f - p.lee) / (1.0 - p.lee));
        }
        if (output == CREST) {
            return h;
        }
        double amp = 0.55 + 0.45 * LfMath.unit(LfMath.cell(seed, row, 0L, 9));
        return p.height * amp * h * (0.6 + 0.4 * n2);
    }

    public static final class Band {
        public double azimuth = 0.0, period = 4000.0, phase = 0.0;
        public int shape = SINE;
        double tx = 0.0, tz = 1.0;

        public Band prepare() {
            double a = Math.toRadians(azimuth);
            tx = Math.sin(a);
            tz = -Math.cos(a);
            return this;
        }
    }

    /** -1..1 for sine, triangle and saw; the distance along the bearing in periods for linear. */
    public static double band(Band b, double x, double z, double warp) {
        double c = (x * b.tx + z * b.tz + warp) / b.period + b.phase;
        switch (b.shape) {
            case LINEAR:
                return c;
            case SAW: {
                double f = c - LfMath.floor(c);
                return 2.0 * f - 1.0;
            }
            case TRIANGLE: {
                double f = c - LfMath.floor(c);
                return f < 0.5 ? 4.0 * f - 1.0 : 3.0 - 4.0 * f;
            }
            default:
                return Math.sin(LfMath.TAU * c);
        }
    }
}
