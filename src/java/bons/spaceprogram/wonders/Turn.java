package bons.spaceprogram.wonders;

import net.minecraft.world.level.block.Rotation;

/** Where a point of an unrotated w x d rectangle lands when the rectangle is turned and pushed back to 0, 0. */
final class Turn {
    private Turn() {
    }

    static boolean swaps(Rotation r) {
        return r == Rotation.CLOCKWISE_90 || r == Rotation.COUNTERCLOCKWISE_90;
    }

    /** Cells (whole numbers): w and d are the unrotated sizes. */
    static int x(Rotation r, int x, int z, int w, int d) {
        return switch (r) {
            case CLOCKWISE_90 -> d - 1 - z;
            case CLOCKWISE_180 -> w - 1 - x;
            case COUNTERCLOCKWISE_90 -> z;
            default -> x;
        };
    }

    static int z(Rotation r, int x, int z, int w, int d) {
        return switch (r) {
            case CLOCKWISE_90 -> x;
            case CLOCKWISE_180 -> d - 1 - z;
            case COUNTERCLOCKWISE_90 -> w - 1 - x;
            default -> z;
        };
    }

    /** The way back: the unrotated cell that lands on cell x, z of the turned rectangle. */
    static int backX(Rotation r, int x, int z, int w, int d) {
        return switch (r) {
            case CLOCKWISE_90 -> z;
            case CLOCKWISE_180 -> w - 1 - x;
            case COUNTERCLOCKWISE_90 -> w - 1 - z;
            default -> x;
        };
    }

    static int backZ(Rotation r, int x, int z, int w, int d) {
        return switch (r) {
            case CLOCKWISE_90 -> d - 1 - x;
            case CLOCKWISE_180 -> d - 1 - z;
            case COUNTERCLOCKWISE_90 -> x;
            default -> z;
        };
    }

    /** Points (entity positions, not cells). */
    static double px(Rotation r, double x, double z, int w, int d) {
        return switch (r) {
            case CLOCKWISE_90 -> d - z;
            case CLOCKWISE_180 -> w - x;
            case COUNTERCLOCKWISE_90 -> z;
            default -> x;
        };
    }

    static double pz(Rotation r, double x, double z, int w, int d) {
        return switch (r) {
            case CLOCKWISE_90 -> x;
            case CLOCKWISE_180 -> d - z;
            case COUNTERCLOCKWISE_90 -> w - x;
            default -> z;
        };
    }
}
