package bons.spaceprogram.ships.client.bridge;

/**
 * 2.8.10 (B8): a sphere for Cosmic Horizons' planet textures: the six faces of its cube (a skin-head layout in the left
 * half of the picture), cut into a grid and pushed out to the sphere, so every patch of the picture sits where it sits on
 * the planet in the sky.
 */
final class Sphere {
    // four corners of each face, counter-clockwise from outside: x, y, z, u, v
    private static final float[][] FACES = {
        {-1, 1, -1, .125F, 0, -1, 1, 1, .125F, .25F, 1, 1, 1, .25F, .25F, 1, 1, -1, .25F, 0},
        {1, -1, -1, .375F, 0, 1, -1, 1, .375F, .25F, -1, -1, 1, .25F, .25F, -1, -1, -1, .25F, 0},
        {-1, 1, 1, .125F, .25F, -1, -1, 1, .125F, .5F, 1, -1, 1, .25F, .5F, 1, 1, 1, .25F, .25F},
        {1, 1, 1, .25F, .25F, 1, -1, 1, .25F, .5F, 1, -1, -1, .375F, .5F, 1, 1, -1, .375F, .25F},
        {1, 1, -1, .375F, .25F, 1, -1, -1, .375F, .5F, -1, -1, -1, .5F, .5F, -1, 1, -1, .5F, .25F},
        {-1, 1, -1, 0, .25F, -1, -1, -1, 0, .5F, -1, -1, 1, .125F, .5F, -1, 1, 1, .125F, .25F},
    };
    private static final int[] GRID = {3, 5, 9};
    private static final float[][] MESHES = new float[GRID.length][];
    /** Half a texel of the smallest planet picture (256 wide), kept inside each face so its neighbour never bleeds in. */
    private static final float INSET = 0.5F / 256F;

    private Sphere() {
    }

    /** Vertices of quads (x, y, z on the unit sphere, u, v); detail 0 (far) to 2 (near). Render thread only. */
    static float[] mesh(int detail) {
        int d = Math.max(0, Math.min(GRID.length - 1, detail));
        if (MESHES[d] == null) {
            MESHES[d] = build(GRID[d]);
        }
        return MESHES[d];
    }

    private static float[] build(int n) {
        float[] out = new float[6 * n * n * 4 * 5];
        int at = 0;
        for (float[] f : FACES) {
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    at = corner(out, at, f, i, j, n);
                    at = corner(out, at, f, i, j + 1, n);
                    at = corner(out, at, f, i + 1, j + 1, n);
                    at = corner(out, at, f, i + 1, j, n);
                }
            }
        }
        return out;
    }

    /** s runs from corner 0 to corner 3, t from corner 0 to corner 1. */
    private static int corner(float[] out, int at, float[] f, int i, int j, int n) {
        float s = (float) i / n;
        float t = (float) j / n;
        // equal angles instead of equal steps on the cube: patches of about the same size
        float sw = 0.5F + 0.5F * (float) Math.tan((s - 0.5) * Math.PI / 2);
        float tw = 0.5F + 0.5F * (float) Math.tan((t - 0.5) * Math.PI / 2);
        float[] p = new float[3];
        double l = 0;
        for (int k = 0; k < 3; k++) {
            p[k] = mix(f, k, sw, tw);
            l += p[k] * p[k];
        }
        l = Math.sqrt(l);
        out[at++] = (float) (p[0] / l);
        out[at++] = (float) (p[1] / l);
        out[at++] = (float) (p[2] / l);
        float u0 = Math.min(f[3], f[13]);
        float u1 = Math.max(f[3], f[13]);
        float v0 = Math.min(f[4], f[14]);
        float v1 = Math.max(f[4], f[14]);
        out[at++] = Math.max(u0 + INSET, Math.min(u1 - INSET, mix(f, 3, sw, tw)));
        out[at++] = Math.max(v0 + 2 * INSET, Math.min(v1 - 2 * INSET, mix(f, 4, sw, tw)));
        return at;
    }

    private static float mix(float[] f, int k, float s, float t) {
        float a = f[k] + (f[15 + k] - f[k]) * s;
        float b = f[5 + k] + (f[10 + k] - f[5 + k]) * s;
        return a + (b - a) * t;
    }
}
