package bons.spaceprogram.landforms;

/**
 * Landforms at chosen places (space sweep 7, A1 landmark): a shield, dome, basin, massif, storm or polygon at fixed
 * coordinates, each with its own radial profile given as points (distance in radii -> height in blocks). Pure maths.
 */
public final class LandmarkMath {
    private LandmarkMath() {
    }

    public static final int HEIGHT = 0, DISTANCE = 1, ANGLE = 2;
    public static final String[] OUTPUTS = {"height", "distance", "angle"};
    /** Distance output when no landmark is near, in radii. */
    public static final double FAR = 4.0;

    public static final class Mark {
        public double x, z, radius = 100.0, aspect = 1.0, rotation = 0.0;
        public int sides = 0;
        public boolean smooth = true;
        public double[] pd = {0.0, 1.0}, ph = {0.0, 0.0};
        public double warp = 0.0, warpScale = 256.0;
        public int lobes = 0;
        public double lobeAmp = 0.0, lobeFrom = 0.0, lobeTo = 1.0;
        public int spiralArms = 0;
        public double spiralAmp = 0.0, spiralTwist = 0.0;
        // derived
        double cos = 1.0, sin = 0.0, last = 1.0;

        public Mark prepare() {
            double a = Math.toRadians(rotation);
            cos = Math.cos(a);
            sin = Math.sin(a);
            last = pd[pd.length - 1];
            return this;
        }

        public double min() {
            double m = 0.0;
            for (double h : ph) {
                m = Math.min(m, h);
            }
            return m - Math.abs(lobeAmp);
        }

        public double max() {
            double m = 0.0;
            for (double h : ph) {
                m = Math.max(m, h);
            }
            return m + Math.abs(lobeAmp);
        }
    }

    static double curve(Mark m, double d) {
        double[] pd = m.pd, ph = m.ph;
        int n = pd.length;
        if (d <= pd[0]) {
            return ph[0];
        }
        if (d >= pd[n - 1]) {
            return ph[n - 1];
        }
        int k = 0;
        while (k < n - 2 && d >= pd[k + 1]) {
            k++;
        }
        double span = pd[k + 1] - pd[k];
        double t = span <= 0.0 ? 1.0 : (d - pd[k]) / span;
        if (m.smooth) {
            t = t * t * (3.0 - 2.0 * t);
        }
        return ph[k] + (ph[k + 1] - ph[k]) * t;
    }

    public static double eval(Mark[] marks, long seed, double x, double z, int output) {
        double sum = 0.0, best = FAR, bestAngle = 0.0;
        for (int i = 0; i < marks.length; i++) {
            Mark m = marks[i];
            double dx = x - m.x, dz = z - m.z;
            double far = m.radius * Math.max(m.last, 1.0) * 2.2;       // warp up to 0.4 and a triangle's corners stay inside
            if (output == HEIGHT && (Math.abs(dx) > far * Math.max(1.0, 1.0 / m.aspect) || Math.abs(dz) > far * Math.max(1.0, 1.0 / m.aspect))) {
                continue;
            }
            double rx = dx * m.cos + dz * m.sin;
            double rz = (-dx * m.sin + dz * m.cos) * m.aspect;
            double raw = Math.sqrt(rx * rx + rz * rz);
            double theta = 0.0;
            boolean needAngle = m.sides >= 3 || m.lobes > 0 || m.spiralArms > 0 || output == ANGLE;
            if (needAngle) {
                theta = Math.atan2(rz, rx);
            }
            double d = raw / m.radius;
            if (m.sides >= 3) {
                double seg = LfMath.TAU / m.sides;
                double t = theta - seg * Math.floor(theta / seg + 0.5);
                d *= Math.cos(t);
            }
            double wn = 0.5;
            if (m.warp != 0.0 || m.lobes > 0) {
                wn = LfMath.value2(seed + 7919L * i, x / m.warpScale, z / m.warpScale);
                d *= 1.0 + m.warp * (2.0 * wn - 1.0);
            }
            if (output != HEIGHT) {
                if (d < best) {
                    best = d;
                    bestAngle = theta / Math.PI;
                }
                continue;
            }
            if (d >= m.last && m.ph[m.ph.length - 1] == 0.0) {
                continue;
            }
            double h = curve(m, d);
            if (m.lobes > 0 && m.lobeAmp != 0.0) {
                double win = LfMath.smoothstep(m.lobeFrom, m.lobeFrom + 0.1, d) * (1.0 - LfMath.smoothstep(m.lobeTo - 0.1, m.lobeTo, d));
                h += m.lobeAmp * Math.sin(theta * m.lobes + 9.0 * wn) * win;
            }
            if (m.spiralArms > 0 && m.spiralAmp != 0.0) {
                double w = 0.5 + 0.5 * Math.cos(m.spiralArms * theta - m.spiralTwist * Math.log(Math.max(d, 0.02)));
                h *= 1.0 - m.spiralAmp + m.spiralAmp * w;
            }
            sum += h;
        }
        switch (output) {
            case HEIGHT:
                return sum;
            case ANGLE:
                return bestAngle;
            default:
                return Math.min(best, FAR);
        }
    }

    public static double min(Mark[] marks, int output) {
        if (output == DISTANCE) {
            return 0.0;
        }
        if (output == ANGLE) {
            return -1.0;
        }
        double m = 0.0;
        for (Mark k : marks) {
            m += Math.min(0.0, k.min());
        }
        return m - 1.0;
    }

    public static double max(Mark[] marks, int output) {
        if (output == DISTANCE) {
            return FAR;
        }
        if (output == ANGLE) {
            return 1.0;
        }
        double m = 0.0;
        for (Mark k : marks) {
            m += Math.max(0.0, k.max());
        }
        return m + 1.0;
    }
}
