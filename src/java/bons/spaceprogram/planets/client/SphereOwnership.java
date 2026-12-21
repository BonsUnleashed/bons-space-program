package bons.spaceprogram.planets.client;

import com.mojang.blaze3d.vertex.VertexBuffer;

/** Public door to {@link SphereCache#owns} for the mixin (the cache itself stays package-private). */
public final class SphereOwnership {
    private SphereOwnership() {
    }

    public static boolean owns(VertexBuffer buffer) {
        return SphereCache.owns(buffer);
    }

    public static void clear() {
        SphereCache.clear();
    }

    public static String stats() {
        return SphereCache.stats();
    }
}
