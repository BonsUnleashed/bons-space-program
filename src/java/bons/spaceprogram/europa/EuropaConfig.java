package bons.spaceprogram.europa;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * The [europa] section of bons_space_program-common.toml. Weights are read when the server applies biome modifiers (a
 * restart applies changes); every other value is read live by the spawn rules and entities.
 * Default depth bands fit Europa's terrain: sea level 36, ice shell above y 36, sea floor about y -50..-28, vent biome
 * below about y -13.
 */
public final class EuropaConfig {

    public static ForgeConfigSpec.IntValue GLIMMERFIN_WEIGHT;
    public static ForgeConfigSpec.IntValue RIME_DRIFTER_WEIGHT;
    public static ForgeConfigSpec.IntValue TIDEWING_WEIGHT;
    public static ForgeConfigSpec.IntValue VENTCRAWLER_VENT_WEIGHT;
    public static ForgeConfigSpec.IntValue VENTCRAWLER_FLOOR_WEIGHT;
    public static ForgeConfigSpec.IntValue HOLLOW_LURKER_WEIGHT;
    public static ForgeConfigSpec.IntValue HOLLOW_LURKER_COOLDOWN;
    public static ForgeConfigSpec.IntValue HOLLOW_LURKER_CHANCE;
    public static ForgeConfigSpec.IntValue HOLLOW_LURKER_SPACING;
    public static ForgeConfigSpec.IntValue MAX_SKY_LIGHT;

    public static ForgeConfigSpec.IntValue GLIMMERFIN_MIN_Y;
    public static ForgeConfigSpec.IntValue GLIMMERFIN_MAX_Y;
    public static ForgeConfigSpec.IntValue DRIFTER_MIN_Y;
    public static ForgeConfigSpec.IntValue DRIFTER_MAX_Y;
    public static ForgeConfigSpec.IntValue TIDEWING_MIN_Y;
    public static ForgeConfigSpec.IntValue TIDEWING_MAX_Y;
    public static ForgeConfigSpec.IntValue CRAWLER_MIN_Y;
    public static ForgeConfigSpec.IntValue CRAWLER_MAX_Y;
    public static ForgeConfigSpec.IntValue LURKER_MIN_Y;
    public static ForgeConfigSpec.IntValue LURKER_MAX_Y;

    public static ForgeConfigSpec.BooleanValue DRIFTER_STING;

    public static void define(ForgeConfigSpec.Builder b) {
        b.comment("Natural spawning in Europa's ocean. Weights are per biome spawn list (0 = never); they apply at the next",
                "server start. Categories: glimmerfin water_ambient, rime drifter + tidewing water_creature, ventcrawler",
                "underground_water_creature, hollow lurker monster.").push("spawning");
        GLIMMERFIN_WEIGHT = b.comment("Glimmerfin schools (5-9) under the ice ceiling.").defineInRange("glimmerfinWeight", 12, 0, 1000);
        RIME_DRIFTER_WEIGHT = b.comment("Rime Drifter groups (1-3) in open water.").defineInRange("rimeDrifterWeight", 6, 0, 1000);
        // 2.6.18 (space sweep 7, X1 / lane herds): 3 -> 12, about two Tidewings standing near a diver, one in view on most dives
        TIDEWING_WEIGHT = b.comment("Single Tidewings in open water (12 since 2.6.18: about two near a diver; it was 3).").defineInRange("tidewingWeight", 12, 0, 1000);
        VENTCRAWLER_VENT_WEIGHT = b.comment("Ventcrawlers (1-3) on the sea floor of bons_space_program:europa_vents.").defineInRange("ventcrawlerVentWeight", 10, 0, 1000);
        VENTCRAWLER_FLOOR_WEIGHT = b.comment("Ventcrawlers (1-2) on the plain sea floor of bons_space_program:europa_ocean.").defineInRange("ventcrawlerFloorWeight", 3, 0, 1000);
        HOLLOW_LURKER_WEIGHT = b.comment("Hollow Lurker entry weight in the deep monster list.").defineInRange("hollowLurkerWeight", 4, 0, 1000);
        HOLLOW_LURKER_COOLDOWN = b.comment("Rarity: after a natural Hollow Lurker spawn in a dimension, the next one may only spawn after",
                        "this many seconds plus a random 0..this many more (default 300: one every 5-10 minutes at most).",
                        "The first one of a session waits a random 0..this many seconds. 0 = no time gate.")
                .defineInRange("hollowLurkerCooldownSeconds", 300, 0, 86400);
        HOLLOW_LURKER_CHANCE = b.comment("Extra roll once the time gate is open: a placement that passes every test succeeds 1 time in N.")
                .defineInRange("hollowLurkerChance", 8, 1, 100000);
        HOLLOW_LURKER_SPACING = b.comment("No natural Hollow Lurker spawns within this many blocks (horizontal) of another one;",
                        "128 covers a player's whole spawn area, so one Lurker per diver at a time.")
                .defineInRange("hollowLurkerSpacing", 128, 0, 512);
        MAX_SKY_LIGHT = b.comment("Natural spawns need sky light at or below this value (under the ice it is 0; open cracks are brighter).")
                .defineInRange("maxSkyLight", 7, 0, 15);
        b.pop();

        b.comment("Depth bands (block Y) for natural spawns. Spawn eggs, /summon and spawners ignore them.").push("depth");
        GLIMMERFIN_MIN_Y = b.defineInRange("glimmerfinMinY", 20, -64, 320);
        GLIMMERFIN_MAX_Y = b.defineInRange("glimmerfinMaxY", 35, -64, 320);
        DRIFTER_MIN_Y = b.defineInRange("rimeDrifterMinY", -24, -64, 320);
        DRIFTER_MAX_Y = b.defineInRange("rimeDrifterMaxY", 30, -64, 320);
        TIDEWING_MIN_Y = b.defineInRange("tidewingMinY", -16, -64, 320);
        TIDEWING_MAX_Y = b.defineInRange("tidewingMaxY", 30, -64, 320);
        CRAWLER_MIN_Y = b.defineInRange("ventcrawlerMinY", -64, -64, 320);
        CRAWLER_MAX_Y = b.defineInRange("ventcrawlerMaxY", -8, -64, 320);
        LURKER_MIN_Y = b.defineInRange("hollowLurkerMinY", -48, -64, 320);
        LURKER_MAX_Y = b.defineInRange("hollowLurkerMaxY", -6, -64, 320);
        b.pop();

        b.push("behaviour");
        DRIFTER_STING = b.comment("Rime Drifter tendrils sting: Slowness II, frost and 1 freeze damage at most every 2 s.").define("rimeDrifterSting", true);
        b.pop();
    }

    private EuropaConfig() {
    }

    /** Weight for a biome modifier's weight_key; -1 for an unknown key. */
    public static int weight(String key) {
        return switch (key) {
            case "glimmerfin" -> GLIMMERFIN_WEIGHT.get();
            case "rime_drifter" -> RIME_DRIFTER_WEIGHT.get();
            case "tidewing" -> TIDEWING_WEIGHT.get();
            case "ventcrawler_vents" -> VENTCRAWLER_VENT_WEIGHT.get();
            case "ventcrawler_floor" -> VENTCRAWLER_FLOOR_WEIGHT.get();
            case "hollow_lurker" -> HOLLOW_LURKER_WEIGHT.get();
            default -> -1;
        };
    }
}
