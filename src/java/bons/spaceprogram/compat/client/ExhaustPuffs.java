package bons.spaceprogram.compat.client;

import net.minecraft.client.multiplayer.ClientLevel;

/**
 * 2.8.10 (B1): the engines' smoke, steam and kicked-up dust are SoftPuffs (lit by the world, no depth writes, one budget
 * with the planets' own steam). This is their door: SoftPuffs stays private to its package, and the engines may only fill
 * part of the budget, so a big ship never takes the steam from Glacio's springs.
 */
public final class ExhaustPuffs {
    private static final int SHARE = 600;

    private ExhaustPuffs() {
    }

    /** How many more puffs the engines may add now. */
    public static int room() {
        return Math.max(0, SHARE - SoftPuffs.alive());
    }

    /** A puff shot out of a flame: fast at first, soon still, growing to {@code grow} times more than its size. */
    public static void jet(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, float size, float grow, int life,
                           float r, float g, float b, float a) {
        if (room() > 0) {
            SoftPuffs.addEngine(level, x, y, z, vx, vy, vz, size, grow, life, r, g, b, a, SoftPuffs.JET);
        }
    }

    /** Dust or steam pushed flat over the ground. */
    public static void ground(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, float size, float grow, int life,
                              float r, float g, float b, float a) {
        if (room() > 0) {
            SoftPuffs.addEngine(level, x, y, z, vx, vy, vz, size, grow, life, r, g, b, a, SoftPuffs.MIST);
        }
    }
}
