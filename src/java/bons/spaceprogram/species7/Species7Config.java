package bons.spaceprogram.species7;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * The lane's two config files (2.6.18): bons_space_program-species7-common.toml (both sides; the server's values rule)
 * and bons_space_program-species7-client.toml (each client). Every switch defaults to on: nothing here restricts
 * anything a player could do before.
 */
public final class Species7Config {
    public static final ForgeConfigSpec COMMON;
    public static final ForgeConfigSpec CLIENT;
    private static final ForgeConfigSpec.BooleanValue LEVIATHANS;
    private static final ForgeConfigSpec.IntValue LEVIATHAN_CELL;
    private static final ForgeConfigSpec.BooleanValue HORIZON_ROSTER;
    private static final ForgeConfigSpec.BooleanValue HORIZON;
    private static final ForgeConfigSpec.IntValue HORIZON_MAX;

    static {
        ForgeConfigSpec.Builder c = new ForgeConfigSpec.Builder();
        c.comment("Sky leviathans (Saturn, Neptune): one per grid cell near a player, kept by a saved grid, never by the mob cap.")
                .push("leviathans");
        LEVIATHANS = c.comment("Place sky leviathans. false = none are placed; those already in the world stay.").define("enabled", true);
        LEVIATHAN_CELL = c.comment("Grid cell size in blocks (one leviathan per cell).").defineInRange("cellBlocks", 256, 128, 2048);
        c.pop();
        c.comment("Life on the horizon: the server tells each player which species live in the land 200-800 blocks around (the",
                "biomes' own spawn lists); the client draws them far away as cut-outs.").push("horizon");
        HORIZON_ROSTER = c.comment("Send the far-life roster to players (server side).").define("roster", true);
        c.pop();
        COMMON = c.build();

        ForgeConfigSpec.Builder k = new ForgeConfigSpec.Builder();
        k.comment("Life on the horizon: far herds and flocks drawn as cut-outs of our own models at 200-800 blocks, on living",
                "worlds only, fading out where real animals are drawn.").push("horizon");
        HORIZON = k.comment("Draw far life on the horizon.").define("enabled", true);
        HORIZON_MAX = k.comment("At most this many cut-outs per frame.").defineInRange("maxPerFrame", 96, 0, 512);
        k.pop();
        CLIENT = k.build();
    }

    private Species7Config() {
    }

    private static <T> T get(ForgeConfigSpec.ConfigValue<T> v, T fallback) {
        try {
            return v.get();
        } catch (IllegalStateException notLoaded) {
            return fallback;
        }
    }

    public static boolean leviathans() {
        return get(LEVIATHANS, true);
    }

    public static int leviathanCell() {
        return get(LEVIATHAN_CELL, 256);
    }

    public static boolean horizonRoster() {
        return get(HORIZON_ROSTER, true);
    }

    public static boolean horizon() {
        return get(HORIZON, true);
    }

    public static int horizonMax() {
        return get(HORIZON_MAX, 96);
    }
}
