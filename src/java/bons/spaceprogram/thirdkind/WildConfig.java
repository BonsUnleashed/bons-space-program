package bons.spaceprogram.thirdkind;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 2.6.18 (space sweep 7, lane herds): the [wildlife] section of bons_space_program-common.toml. Read live (no restart),
 * except where a key says otherwise. Before the config is loaded (or in a test without it) every getter returns its
 * default.
 */
public final class WildConfig {
    static ForgeConfigSpec.BooleanValue DIRECTOR;
    static ForgeConfigSpec.IntValue INTERVAL;
    static ForgeConfigSpec.IntValue PER_PLAYER;
    static ForgeConfigSpec.IntValue WORLD_CAP;
    static ForgeConfigSpec.IntValue DESPAWN;
    static ForgeConfigSpec.ConfigValue<List<? extends String>> HERDS;
    static ForgeConfigSpec.BooleanValue ELDERS;
    static ForgeConfigSpec.BooleanValue CALVES;
    static ForgeConfigSpec.BooleanValue COLONIES;
    static ForgeConfigSpec.BooleanValue BEHAVIOUR;

    /** The director's default herds: world, animal, cap per player, group min, group max, chance per round (percent).
     *  Never the Moon, Pluto, Mars' surface or the star systems (the code refuses them whatever this list says). */
    static final List<String> DEFAULT_HERDS = List.of(
            "cosmos:saturn_lands,bons_space_program:cathedral_ray,6,3,3,25",
            "cosmos:jupiterlands,bons_space_program:jovian_bell,3,3,3,25",
            "cosmos:uranus_lands,bons_space_program:haze_comb,6,4,6,25",
            "cosmos:uranus_lands,bons_space_program:glass_harrier,4,3,4,20",
            "cosmos:neptune_lands,bons_space_program:haze_comb,6,4,6,25",
            "cosmos:neptune_lands,bons_space_program:glass_harrier,4,3,4,20",
            "cosmos:marslands,bons_space_program:suture_strider,5,5,5,25",
            "cosmos:marslands,bons_space_program:ravel_hound,3,2,3,15",
            "cosmos:marslands,bons_space_program:rift_hopper,5,4,5,20",
            "cosmos:marslands,bons_space_program:cradleback,3,2,3,15",
            "cosmos:europa_lands,bons_space_program:silt_pilgrim,8,6,8,25",
            "cosmos:glacio_lands,bons_space_program:moraine_tusker,3,2,3,20",
            "cosmos:glacio_lands,bons_space_program:firn_auger,6,4,6,20",
            "cosmos:j_1900,bons_space_program:lode_grazer,6,4,6,25",
            "cosmos:j_1407blands,bons_space_program:pavement_crawler,6,5,6,25",
            "cosmos:venuslands,bons_space_program:thornback,5,3,5,20",
            "cosmos:venuslands,bons_space_program:choir_spindle,2,2,2,15");

    private WildConfig() {
    }

    public static void define(ForgeConfigSpec.Builder b) {
        b.comment("The herd director (A11 a): beside the 20 places of natural spawning, a few herds around each player on the",
                "living worlds, in groups, removed again once no player is within herd_director_despawn_distance. Its animals",
                "are persistent (they never take one of the 20 places, and no despawn rule of another mod removes them); the",
                "director's own caps bound them. Never on the Moon, Pluto, Mars' surface or in the star systems.").push("director");
        DIRECTOR = b.comment("Switch for the herd director.").define("herd_director", true);
        INTERVAL = b.comment("Ticks between two director rounds (each round: every player once, then the despawn pass).")
                .defineInRange("herd_director_interval_ticks", 200, 20, 72000);
        PER_PLAYER = b.comment("At most this many director animals within herd_director_despawn_distance of one player (all herds).")
                .defineInRange("herd_director_cap_per_player", 10, 0, 64);
        WORLD_CAP = b.comment("Hard cap: at most this many director animals loaded in one world, however many players.")
                .defineInRange("herd_director_world_cap", 120, 0, 2048);
        DESPAWN = b.comment("A director animal with no player within this many blocks is removed (unless named, tamed, leashed,",
                        "saddled, riding or ridden: then it is the director's no more and stays).")
                .defineInRange("herd_director_despawn_distance", 128, 32, 512);
        HERDS = b.comment("Herds: \"world,animal,cap,group min,group max,chance\". cap = at most that many of the animal around one",
                        "player; chance = percent per round that a missing herd is placed. An animal of a mod that is not",
                        "installed is skipped. An animal is only placed in a biome whose spawn list names it.")
                .defineList("herd_director_herds", DEFAULT_HERDS, o -> o instanceof String s && s.split(",").length == 6);
        b.pop();
        b.comment("Herd life (A11 b, c, d and A12).").push("herds");
        ELDERS = b.comment("One animal in each herd of three or more is an elder: 1.5 to 2 times as tall, its species' last pattern, and",
                "the herd follows it.").define("elders", true);
        CALVES = b.comment("One herd member in five is born young (grazing herds); the herd closes around a calf when a hunter comes.")
                .define("calves", true);
        COLONIES = b.comment("Veilkits and Thimblemaws spawn as colonies: one animal drawn as four to six (one of the 20 places).")
                .define("colonies", true);
        BEHAVIOUR = b.comment("The wild behaviours of A12 (soaring flyers, fleets, files, the storm feast, the dusk chorus, the living",
                "umbrella, roosts, rest at night, huddles in storms). Off = 2.6.17's wild life.").define("behaviour", true);
        b.pop();
    }

    private static <T> T get(ForgeConfigSpec.ConfigValue<T> value, T fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return fallback;
        }
    }

    public static boolean director() {
        return get(DIRECTOR, true);
    }

    public static int interval() {
        return get(INTERVAL, 200);
    }

    public static int perPlayer() {
        return get(PER_PLAYER, 10);
    }

    public static int worldCap() {
        return get(WORLD_CAP, 120);
    }

    public static int despawn() {
        return get(DESPAWN, 128);
    }

    public static List<? extends String> herds() {
        return get(HERDS, DEFAULT_HERDS);
    }

    public static boolean elders() {
        return get(ELDERS, true);
    }

    public static boolean calves() {
        return get(CALVES, true);
    }

    public static boolean colonies() {
        return get(COLONIES, true);
    }

    public static boolean behaviour() {
        return get(BEHAVIOUR, true);
    }
}
