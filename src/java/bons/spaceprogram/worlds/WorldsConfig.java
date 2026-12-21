package bons.spaceprogram.worlds;

import net.minecraftforge.common.ForgeConfigSpec;

/** [worlds] section of serverconfig/bons_space_program-server.toml (per world). */
public final class WorldsConfig {
    private static ForgeConfigSpec.BooleanValue OBSERVATORY;
    private static ForgeConfigSpec.BooleanValue METEOR_FIELDS;
    private static ForgeConfigSpec.IntValue METEOR_HINT_RANGE;

    private WorldsConfig() {
    }

    public static void defineServer(ForgeConfigSpec.Builder b) {
        OBSERVATORY = b.comment("Place the derelict observatory ahead of Gaia BH-1's arrival point the first time a player arrives",
                "there (once per world). False: never placed; /spaceprogram worlds gaia place still places it.")
                .define("gaia_observatory", true);
        METEOR_FIELDS = b.comment("Meteor fields in Cosmic Horizons' four star systems: clusters of floating rock with ores and meteor",
                "nodules, a few thousand blocks apart, never near a planet, a star or an arrival point (no life). False: no new",
                "fields; rocks already generated stay.")
                .define("meteor_fields", true);
        METEOR_HINT_RANGE = b.comment("Within this many blocks of a meteor field a player in a star system sees its kind and distance on the",
                "action bar (once a second; once more on arriving in it). 0 = no hint.")
                .defineInRange("meteor_field_hint_range", 1200, 0, 4000);
    }

    /** True until a loaded server config says otherwise (worldgen threads read it too). */
    public static boolean meteorFields() {
        try {
            return METEOR_FIELDS == null || METEOR_FIELDS.get();
        } catch (IllegalStateException notLoadedYet) {
            return true;
        }
    }

    public static int meteorHintRange() {
        try {
            return METEOR_HINT_RANGE == null ? 1200 : METEOR_HINT_RANGE.get();
        } catch (IllegalStateException notLoadedYet) {
            return 1200;
        }
    }

    /** True until a loaded server config says otherwise (also when this section is not registered). */
    public static boolean observatory() {
        try {
            return OBSERVATORY == null || OBSERVATORY.get();
        } catch (IllegalStateException notLoadedYet) {
            return true;
        }
    }
}
