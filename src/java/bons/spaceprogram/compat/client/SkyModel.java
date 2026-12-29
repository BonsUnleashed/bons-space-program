package bons.spaceprogram.compat.client;

import java.util.Map;

/**
 * 2.8.10 (B3 "A real sky without a shader pack"): the air of every world with a sky, as numbers and as light. The same
 * model and the same worlds as Bons Space Sky v4 (the owner's shader; its numpy twin is projects/space_sky_20261027/tools/
 * air_model.py): single scattering along the line of sight in a round atmosphere (gas: Rayleigh; dust and haze:
 * Henyey-Greenstein per colour, which is what makes Mars' sunsets blue), the sun's own light through that air, a fill for
 * the light scattered more than once, and a closed overcast for Venus. No Minecraft class in here: the check
 * (tools/sky_model_check.py) runs it beside the numpy twin.
 */
public final class SkyModel {
    private static final double E_SUN = 3.6;
    private static final int SAMPLES = 10;
    private static final double TOP = 8.0;

    /**
     * One world's air: vertical optical depths of gas (tauR) and dust (tauM), pure absorption (tauA), the dust's albedo and
     * forward throw per colour, its scale height against the gas' (kM), the planet's radius in scale heights (x), the
     * multiple-scattering fill, the overcast share and its tint, the noon brightness the sky is scaled to (lum), and the
     * colour of a night's last light.
     */
    public record Air(double[] tauR, double tauM, double[] albM, double[] g, double[] tauA, double kM, double x, double ms, double[] msTint,
                      double thick, double[] ovTint, double lum, double[] night) {
    }

    private static double[] v(double r, double g, double b) {
        return new double[] {r, g, b};
    }

    private static final double[] NONE = v(0, 0, 0);

    /** By dimension id. The airless worlds (Moon, Mercury, Europa) are not here: their sky stays black. */
    public static final Map<String, Air> WORLDS = Map.ofEntries(
            Map.entry("cosmos:marslands", new Air(v(0.004, 0.007, 0.016), 0.62, v(0.97, 0.66, 0.42), v(0.60, 0.68, 0.82), NONE, 1.0, 300, 0.85,
                    v(1.0, 0.55, 0.32), 0, NONE, 0.22, v(0.55, 0.60, 0.75))),
            Map.entry("cosmos:venuslands", new Air(v(1.2, 2.8, 7.0), 28.0, v(0.99, 0.93, 0.70), v(0.75, 0.75, 0.75), v(0.0, 0.08, 0.35), 0.35, 900,
                    0.0, v(1.0, 0.75, 0.40), 1.0, v(1.0, 0.56, 0.20), 0.30, v(0.55, 0.40, 0.30))),
            Map.entry("cosmos:plutowastelands", new Air(v(0.004, 0.010, 0.030), 0.020, v(0.45, 0.75, 1.00), v(0.55, 0.60, 0.68), NONE, 1.0, 60, 0.0,
                    v(0.6, 0.8, 1.0), 0, NONE, 0.004, v(0.45, 0.50, 0.65))),
            Map.entry("cosmos:j_1900", new Air(v(0.010, 0.018, 0.035), 0.40, v(0.98, 0.76, 0.55), v(0.62, 0.66, 0.74), NONE, 1.0, 400, 0.45,
                    v(1.0, 0.68, 0.45), 0, NONE, 0.18, v(0.55, 0.55, 0.65))),
            Map.entry("cosmos:jupiterlands", new Air(v(0.02, 0.04, 0.09), 1.5, v(0.98, 0.82, 0.55), v(0.68, 0.70, 0.72), NONE, 0.6, 2500, 0.75,
                    v(1.0, 0.78, 0.48), 0.35, v(1.0, 0.80, 0.50), 0.18, v(0.40, 0.36, 0.30))),
            Map.entry("cosmos:saturn_lands", new Air(v(0.02, 0.04, 0.09), 1.4, v(0.98, 0.87, 0.62), v(0.68, 0.70, 0.72), NONE, 0.6, 2400, 0.75,
                    v(1.0, 0.85, 0.56), 0.35, v(1.0, 0.87, 0.58), 0.17, v(0.40, 0.37, 0.32))),
            Map.entry("cosmos:uranus_lands", new Air(v(0.06, 0.12, 0.26), 1.0, v(0.86, 0.97, 1.00), v(0.66, 0.68, 0.70), v(0.65, 0.08, 0.0), 0.6, 1800,
                    0.65, v(0.60, 0.92, 1.00), 0.3, v(0.459567858, 0.87688658, 1.0), 0.15, v(0.30, 0.40, 0.45))),
            Map.entry("cosmos:neptune_lands", new Air(v(0.07, 0.14, 0.30), 0.9, v(0.72, 0.88, 1.00), v(0.66, 0.68, 0.70), v(1.0, 0.30, 0.0), 0.6, 1800,
                    0.60, v(0.35, 0.65, 1.00), 0.3, v(0.226386356, 0.586548386, 1.0), 0.12, v(0.25, 0.32, 0.50))),
            Map.entry("cosmos:j_1407blands", new Air(v(0.02, 0.04, 0.09), 1.4, v(1.00, 0.76, 0.58), v(0.68, 0.70, 0.72), NONE, 0.6, 2500, 0.75,
                    v(1.0, 0.70, 0.52), 0.3, v(1.0, 0.74, 0.55), 0.17, v(0.42, 0.34, 0.32))),
            Map.entry("cosmos:glacio_lands", new Air(v(0.045, 0.085, 0.20), 0.08, v(0.95, 0.95, 0.95), v(0.75, 0.76, 0.78), NONE, 0.25, 700, 0.35,
                    v(0.70, 0.82, 1.00), 0, NONE, 0.15, v(0.45, 0.52, 0.70))),
            // Dark Earth: Bons Space Sky's S7STEP v3 air; its gain there is fixed, not scaled to a noon brightness: lum below gives it
            Map.entry("bons_space_program:dark_earth", new Air(v(0.09, 0.17, 0.40), 0.25, v(0.78, 0.62, 1.00), v(0.70, 0.72, 0.76), NONE, 0.40, 900,
                    0.50, v(0.70, 0.55, 1.00), 0, NONE, 0.10, v(0.40, 0.36, 0.62))));

    private final Air air;
    private final double gain;

    public SkyModel(Air air) {
        this.air = air;
        this.gain = gain(air);
    }

    public Air air() {
        return air;
    }

    public double gain() {
        return gain;
    }

    /** Gas or dust column from height h toward cosine mu, in vertical columns from the ground (planet radius X). */
    static double chapman(double x, double h, double mu) {
        double c = Math.sqrt(x + h);
        if (mu >= 0.0) {
            return c / (c * mu + 1.0) * Math.exp(-h);
        }
        double x0 = Math.sqrt(Math.max(1.0 - mu * mu, 0.0)) * (x + h);
        double c0 = Math.sqrt(x0);
        return Math.min(2.0 * c0 * Math.exp(Math.min(x - x0, 60.0)) - c / (1.0 - c * mu) * Math.exp(-h), 1.0E6);
    }

    private static double hg(double g, double c) {
        return 0.0796 * (1.0 - g * g) / Math.pow(Math.max(1.0 + g * g - 2.0 * g * c, 1.0E-4), 1.5);
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    /**
     * The sky's light (linear, before the world's gain) for the cosine to the zenith mu, to the sun cosT, and the sun's own
     * mus, into out[0..2]; out[3] = the mean share of the light behind the air that still comes through.
     */
    static void light(Air w, double mu, double cosT, double mus, double[] out) {
        double muv = Math.max(mu, 0.0);
        double x = w.x;
        double tMax = -x * muv + Math.sqrt(x * x * muv * muv + 2.0 * x * TOP + TOP * TOP);
        double pr = 0.0597 * (1.0 + cosT * cosT);
        double p0 = hg(w.g[0], cosT);
        double p1 = hg(w.g[1], cosT);
        double p2 = hg(w.g[2], cosT);
        double[] ext = {w.tauR[0] + w.tauA[0], w.tauR[1] + w.tauA[1], w.tauR[2] + w.tauA[2]};
        double[] tau = new double[3];
        double[] sum = new double[3];
        double before = 0.0;
        for (int k = 0; k < SAMPLES; k++) {
            double u = (k + 1.0) / SAMPLES;
            double t1 = tMax * u * u;
            double dt = t1 - before;
            double t = 0.5 * (before + t1);
            before = t1;
            double r = Math.sqrt(x * x + t * t + 2.0 * x * t * muv);
            double h = Math.max(r - x, 0.0);
            double rhoG = Math.exp(-h);
            double rhoM = Math.exp(-h * w.kM);
            double musL = (x * mus + t * cosT) / r;
            double sunG = chapman(x, h, musL);
            double sunM = chapman(x * w.kM, h * w.kM, musL);
            for (int c = 0; c < 3; c++) {
                double toSun = ext[c] * sunG + w.tauM * sunM;
                double d = (ext[c] * rhoG + w.tauM * w.kM * rhoM) * dt;
                double scat = w.tauR[c] * rhoG * pr + w.tauM * w.kM * rhoM * w.albM[c] * (c == 0 ? p0 : c == 1 ? p1 : p2);
                sum[c] += Math.exp(-(tau[c] + 0.5 * d) - toSun) * scat * dt;
                tau[c] += d;
            }
        }
        double up = clamp01((mus + 0.12) / 0.40);
        double mean = (ext[0] + ext[1] + ext[2]) / 3.0 + w.tauM;
        double fill = E_SUN * w.ms * (1.0 - Math.exp(-mean * chapman(x, 0.0, muv))) * 0.05 * up;
        double cloud = w.thick > 0.0 ? E_SUN * 0.06 * (1.0 + 2.0 * muv) / 3.0 * (1.0 + 1.6 * Math.exp(-(1.0 - cosT) / 0.10)) * up * w.thick : 0.0;
        for (int c = 0; c < 3; c++) {
            out[c] = (E_SUN * sum[c] + fill * w.msTint[c]) * (1.0 - w.thick) + cloud * w.ovTint[c];
        }
        out[3] = (Math.exp(-tau[0]) + Math.exp(-tau[1]) + Math.exp(-tau[2])) / 3.0 * (1.0 - w.thick);
    }

    /** The factor that gives the sky its set brightness at the reference view (sun 50 degrees up, view 25 up, 100 aside). */
    private static double gain(Air w) {
        double s = Math.toRadians(50.0);
        double e = Math.toRadians(25.0);
        double mus = Math.sin(s);
        double mu = Math.sin(e);
        double[] l = new double[4];
        light(w, mu, mu * mus + Math.cos(e) * Math.cos(s) * Math.cos(Math.toRadians(100.0)), mus, l);
        return w.lum / Math.max(0.2126 * l[0] + 0.7152 * l[1] + 0.0722 * l[2], 1.0E-9);
    }

    /**
     * What the screen shows of the sky at view elevation sine mu, azimuth away from the sun az (radians), sun height sine
     * mus: colour 0..1 in the screen's own (gamma) values into out[0..2], out[3] = how much of what is behind the air
     * (sun, planets) shows through. {@code thin} 0..1: the share of the air still above the camera.
     */
    public void show(double mu, double az, double mus, double thin, double[] out) {
        double cosT = mu * mus + Math.sqrt(Math.max(0.0, 1.0 - mu * mu)) * Math.sqrt(Math.max(0.0, 1.0 - mus * mus)) * Math.cos(az);
        light(air, mu, cosT, mus, out);
        // a night is never quite black: the last glow along the horizon, in the world's night colour
        double low = 0.0016 * (0.35 + 0.65 * Math.exp(-Math.max(mu, 0.0) * 5.0)) * Math.min(1.0, air.lum / 0.12);
        for (int c = 0; c < 3; c++) {
            double l = out[c] * gain * thin + low * air.night[c] * thin;
            // a soft shoulder instead of the screen's hard clip: the glow round the sun keeps its colour
            double toned = l < 0.45 ? l : 0.45 + 0.55 * (1.0 - Math.exp(-(l - 0.45) / 0.55));
            out[c] = Math.pow(Math.max(0.0, toned), 1.0 / 2.2);
        }
        out[3] = 1.0 - (1.0 - out[3]) * thin;
    }

    /** The mean share of sunlight that reaches the ground, per colour, with the sun at height sine mus. */
    public void sunlight(double mus, double[] out) {
        double g = chapman(air.x, 0.0, mus);
        double m = chapman(air.x * air.kM, 0.0, mus);
        for (int c = 0; c < 3; c++) {
            out[c] = Math.exp(-(air.tauR[c] + air.tauA[c]) * g - air.tauM * m);
        }
    }

    /** For tools/sky_model_check.py: prints gain and samples of every world, one line each. */
    public static void main(String[] args) {
        double[] o = new double[4];
        for (Map.Entry<String, Air> e : WORLDS.entrySet()) {
            SkyModel s = new SkyModel(e.getValue());
            for (double sun : new double[] {60, 20, 5, 0, -4}) {
                for (double el : new double[] {1, 10, 40, 85}) {
                    for (double az : new double[] {0, 15, 90, 180}) {
                        double mu = Math.sin(Math.toRadians(el));
                        double mus = Math.sin(Math.toRadians(sun));
                        double cosT = mu * mus + Math.cos(Math.toRadians(el)) * Math.cos(Math.toRadians(sun)) * Math.cos(Math.toRadians(az));
                        light(e.getValue(), mu, cosT, mus, o);
                        System.out.println(e.getKey() + " " + sun + " " + el + " " + az + " " + s.gain + " " + o[0] + " " + o[1] + " " + o[2] + " " + o[3]);
                    }
                }
            }
        }
    }
}
