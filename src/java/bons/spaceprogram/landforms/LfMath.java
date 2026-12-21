package bons.spaceprogram.landforms;

/**
 * Pure maths shared by the landform functions (space sweep 7, A1): hashing, lattice noise, steps. No Minecraft type is
 * named in this class or in the *Math classes beside it, so the same code runs in the check harness
 * (rig/landforms_check) and is mirrored line by line in projects/space_sweep7_20261122/build/tools/landforms.py.
 */
public final class LfMath {
    private LfMath() {
    }

    /** A value that depends on x and z only (a mask sampled at a crater centre, a warp). */
    public interface Field2 {
        double at(double x, double z);
    }

    public static final double TAU = 6.283185307179586;

    /** SplitMix64 finaliser. */
    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Hash of a lattice cell and a draw index. */
    public static long cell(long seed, long ix, long iz, int k) {
        long h = mix(seed + 0x9E3779B97F4A7C15L * ix);
        h = mix(h + 0xC2B2AE3D27D4EB4FL * iz);
        return mix(h + 0x165667B19E3779F9L * (long) k);
    }

    /** 0 <= value < 1 from the top 53 bits. */
    public static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    public static double u(long seed, long ix, long iz, int k) {
        return unit(cell(seed, ix, iz, k));
    }

    /** The seed of one function: the world's base value and the function's salt. */
    public static long seed(long base, long salt) {
        return mix(base ^ mix(salt * 0x9E3779B97F4A7C15L + 0x7F4A7C15L));
    }

    public static double clamp(double v, double a, double b) {
        return v < a ? a : (v > b ? b : v);
    }

    public static double smoothstep(double a, double b, double x) {
        double t = clamp((x - a) / (b - a), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    public static long floor(double v) {
        long i = (long) v;
        return v < i ? i - 1 : i;
    }

    /** Smooth value noise in 0..1, one lattice cell per unit of x and z. */
    public static double value(long seed, double x, double z) {
        long ix = floor(x), iz = floor(z);
        double fx = x - ix, fz = z - iz;
        double sx = fx * fx * (3.0 - 2.0 * fx), sz = fz * fz * (3.0 - 2.0 * fz);
        double a = u(seed, ix, iz, 0), b = u(seed, ix + 1, iz, 0);
        double c = u(seed, ix, iz + 1, 0), d = u(seed, ix + 1, iz + 1, 0);
        double top = a + (b - a) * sx, bottom = c + (d - c) * sx;
        return top + (bottom - top) * sz;
    }

    /** Two octaves of value noise in 0..1 (outline warps, dune fields). */
    public static double value2(long seed, double x, double z) {
        return (value(seed, x, z) * 2.0 + value(seed ^ 0x5DEECE66DL, x * 2.03 + 17.0, z * 2.03 - 31.0)) / 3.0;
    }
}
