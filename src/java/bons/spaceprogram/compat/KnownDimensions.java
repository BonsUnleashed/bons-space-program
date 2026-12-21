package bons.spaceprogram.compat;

import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** The dimensions of the world being loaded, recorded when its dimension list is baked (WorldDimensionsMixin). */
public final class KnownDimensions {
    private static volatile Set<ResourceLocation> known;

    private KnownDimensions() {
    }

    public static void set(Set<ResourceLocation> dimensions) {
        known = Set.copyOf(dimensions);
    }

    /** Null until the first world load in this game session. */
    public static Set<ResourceLocation> get() {
        return known;
    }
}
