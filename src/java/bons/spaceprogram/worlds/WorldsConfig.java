package bons.spaceprogram.worlds;

import net.minecraftforge.common.ForgeConfigSpec;

/** [worlds] section of serverconfig/bons_space_program-server.toml (per world). */
public final class WorldsConfig {
    private static ForgeConfigSpec.BooleanValue OBSERVATORY;
    private static ForgeConfigSpec.BooleanValue METEOR_FIELDS;
    private static ForgeConfigSpec.IntValue METEOR_HINT_RANGE;
    private static ForgeConfigSpec.BooleanValue WONDERS;
    private static ForgeConfigSpec.IntValue WONDER_HINT_RANGE;
    private static ForgeConfigSpec.BooleanValue WONDER_TITLES;
    private static ForgeConfigSpec.BooleanValue WONDER_SOUNDS;
    private static ForgeConfigSpec.IntValue WONDER_VIEW_SPACE;
    private static ForgeConfigSpec.IntValue WONDER_VIEW_PLANETS;
    private static ForgeConfigSpec.DoubleValue SPACE_SIZE;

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
        SPACE_SIZE = b.comment("How far apart the planets, moons and suns of the star systems stand, for NEW worlds: 1 = as Cosmic",
                "Horizons has them, 4 = four times as far. They keep their own size. A world that has been to space before keeps its",
                "distances until an operator changes them with /spaceprogram worlds space_size.")
                .defineInRange("space_size", 4.0, 1.0, 8.0);
        WONDERS = b.comment("Wonders: very large places to come across, on several planets and moons, under the ice of Europa and adrift in",
                "the star systems. False: no new ones; those already generated stay, with their air and gravity.")
                .define("wonders", true);
        WONDER_HINT_RANGE = b.comment("Within this many blocks of a wonder adrift in a star system a player sees \"Unidentified echo\" and its",
                "distance on the action bar (once a second). 0 = no hint.")
                .defineInRange("wonder_hint_range", 1200, 0, 4000);
        WONDER_TITLES = b.comment("Show a wonder's name on the screen when a player first reaches it (and again after a day away).")
                .define("wonder_titles", true);
        WONDER_SOUNDS = b.comment("Wonders have a sound of their own while a player is near.")
                .define("wonder_sounds", true);
        WONDER_VIEW_SPACE = b.comment("With Distant Horizons on the server and on the player's side: a wonder adrift in a star system can be seen",
                "from this many blocks away before anyone has been there. The server generates it once, in the background, and",
                "sends its far view to the players in range. Distant Horizons' own draw distance still limits what is drawn.",
                "0 = a wonder is first seen from close by.")
                .defineInRange("wonder_far_view_space", 4800, 0, 16000);
        WONDER_VIEW_PLANETS = b.comment("The same for wonders on the ground of a planet or moon (one under Europa's ice cannot be seen from afar).",
                "Such a wonder appears once Distant Horizons has the land around it and on the way to it; where Distant Horizons",
                "makes no far land it is first seen from close by.")
                .defineInRange("wonder_far_view_planets", 3072, 0, 16000);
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

    public static boolean wonders() {
        return on(WONDERS);
    }

    public static boolean wonderTitles() {
        return on(WONDER_TITLES);
    }

    public static boolean wonderSounds() {
        return on(WONDER_SOUNDS);
    }

    public static int wonderHintRange() {
        try {
            return WONDER_HINT_RANGE == null ? 1200 : WONDER_HINT_RANGE.get();
        } catch (IllegalStateException notLoadedYet) {
            return 1200;
        }
    }

    /** Blocks from which Distant Horizons shows a wonder nobody has visited; 0 = off. */
    public static int wonderFarView(boolean space) {
        ForgeConfigSpec.IntValue value = space ? WONDER_VIEW_SPACE : WONDER_VIEW_PLANETS;
        try {
            return value == null ? 0 : value.get();
        } catch (IllegalStateException notLoadedYet) {
            return 0;
        }
    }

    /** The space size a new world starts with. */
    static double spaceSize() {
        try {
            return SPACE_SIZE == null ? 1.0 : SPACE_SIZE.get();
        } catch (IllegalStateException notLoadedYet) {
            return 1.0;
        }
    }

    /** True until a loaded server config says otherwise (worldgen threads read it too). */
    private static boolean on(ForgeConfigSpec.BooleanValue value) {
        try {
            return value == null || value.get();
        } catch (IllegalStateException notLoadedYet) {
            return true;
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
