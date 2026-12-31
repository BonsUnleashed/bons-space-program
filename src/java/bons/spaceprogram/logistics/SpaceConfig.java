package bons.spaceprogram.logistics;

import bons.spaceprogram.lifesupport.Air;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * The [stations], [cargo], [scoop] and [advancements] sections of bons_space_program-common.toml: one switch per
 * behaviour, every one on by default. The server's copy decides the server behaviour; the two client-side switches
 * (space muffler, station button) are read from each client's copy.
 */
public final class SpaceConfig {

    // stations (P5 + F13)
    private static ForgeConfigSpec.BooleanValue STATIONS;
    private static ForgeConfigSpec.IntValue STATION_Y;
    private static ForgeConfigSpec.IntValue STATION_CLEARANCE;
    private static ForgeConfigSpec.IntValue STATION_SLOT_SPACING;
    private static ForgeConfigSpec.BooleanValue STATION_LAUNCH_PAD;
    private static ForgeConfigSpec.BooleanValue STATION_LOW_DROP;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> ORBIT_REWRITES;
    private static ForgeConfigSpec.BooleanValue STAR_SYSTEMS_NOT_PLANETS;
    private static ForgeConfigSpec.BooleanValue KEEP_COSMIC_FLOOR;
    private static ForgeConfigSpec.BooleanValue NO_MUFFLER;
    private static ForgeConfigSpec.BooleanValue HIDE_STATION_BUTTON;
    // cargo rockets (P8)
    private static ForgeConfigSpec.BooleanValue CARGO;
    private static ForgeConfigSpec.BooleanValue CARGO_RETURN;
    private static ForgeConfigSpec.IntValue CARGO_DROP_HEIGHT;
    private static ForgeConfigSpec.IntValue CARGO_FORCED_TICKS;
    private static ForgeConfigSpec.BooleanValue CARGO_PAD_PUSH;
    private static ForgeConfigSpec.BooleanValue CARGO_SOFT_LANDING;
    private static ForgeConfigSpec.BooleanValue CARGO_FORCE_LAUNCH;
    /** 2.6.12 (space sweep 6 LG6): the shortest cargo chunk ticket in use, ticks (cargoForcedTicks). */
    public static final int MIN_FORCED_TICKS = 1200;
    // gas scoop (T11)
    private static ForgeConfigSpec.BooleanValue SCOOP;
    private static ForgeConfigSpec.IntValue SCOOP_MB;
    private static ForgeConfigSpec.IntValue SCOOP_FE;
    private static ForgeConfigSpec.IntValue SCOOP_ENERGY;
    private static ForgeConfigSpec.IntValue SCOOP_TANK;
    private static ForgeConfigSpec.IntValue SCOOP_REACH;
    private static ForgeConfigSpec.IntValue SCOOP_PUSH;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> SCOOP_YIELDS;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> HYDROGEN_NAMESPACES;
    // advancements (P12)
    private static ForgeConfigSpec.BooleanValue TRIGGERS;
    private static ForgeConfigSpec.IntValue CABIN_TICKS;
    private static ForgeConfigSpec.IntValue WARP_WINDOW;
    private static ForgeConfigSpec.IntValue WARP_DISTANCE;

    /**
     * What the scoop makes from each gas block: "block=fluid", "block=#fluid_tag" (the tag's preferred source fluid),
     * optionally "*multiplier" on the rate; "dimension@block=..." or "dimension@*=..." override per dimension.
     */
    public static final List<String> DEFAULT_YIELDS = List.of(
            "cosmos:hydrogen=#forge:hydrogen", "cosmos:methane=bons_space_program:methane",
            "cosmos:helium=bons_space_program:helium", "cosmos:ammonia=bons_space_program:ammonia",
            "cosmos:flourine=bons_space_program:fluorine", "cosmos:nitrogen=bons_space_program:nitrogen",
            "cosmos:argon=bons_space_program:argon", "cosmos:vapour=minecraft:water",
            "cosmos:boron=bons_space_program:boron*0.25");

    public static void define(ForgeConfigSpec.Builder b) {
        b.push("stations");
        STATIONS = b.comment("Ad Astra space stations in Cosmic Horizons' star systems: the planet menu's \"+\" builds Ad Astra's station",
                        "on a ring around the chosen planet (the planet positions the ships use), never inside the 300-block zone that",
                        "the ships' planet pull and Cosmic Horizons' landing cube use, never into a parked ship. Off = no stations in",
                        "the star systems: the \"+\" only says they are switched off (Ad Astra's own handler is not used there).")
                .define("enabled", true);
        STATION_Y = b.comment("Height of the station template's lowest layer in the star system.").defineInRange("station_y", 500, -400, 1400);
        STATION_CLEARANCE = b.comment("Least box distance (the cube measure, never more than the round one) between any station corner and any planet of the system.")
                .defineInRange("clearance_blocks", 300, 160, 4000);
        STATION_SLOT_SPACING = b.comment("Distance between neighbouring station slots on a planet's ring.").defineInRange("slot_spacing", 64, 40, 512);
        STATION_LAUNCH_PAD = b.comment("Put an Ad Astra launch pad on the new station's spoke deck (rockets launch from stations).")
                .define("launch_pad", true);
        STATION_LOW_DROP = b.comment("A lander sent to one of these stations starts 14 blocks above the station instead of at y 600.")
                .define("low_drop_over_stations", true);
        ORBIT_REWRITES = b.comment("Ad Astra planet records whose orbit dimension no longer exists get this orbit: \"planet=orbit\".",
                        "If Earth's ad_astra:earth_orbit has been removed, its stations go to Sol's star system.")
                .defineList("orbit_rewrites", List.of("minecraft:overworld=cosmos:solar_system"), o -> o instanceof String s && s.indexOf('=') > 0);
        STAR_SYSTEMS_NOT_PLANETS = b.comment("A star system with a station record still counts as no Ad Astra planet: no Lunarian trader spawner,",
                        "no Ad Astra mob spawn rule, no Ad Astra night skip there (as before the records existed).")
                .define("star_systems_not_planets", true);
        KEEP_COSMIC_FLOOR = b.comment("Ad Astra never sends what falls out of a star system to one of its planets (Cosmic Horizons' floor stays).")
                .define("keep_cosmic_floor", true);
        NO_MUFFLER = b.comment("Client: Ad Astra's space sound muffler stays off in Cosmic Horizons' star systems (sounds as before).")
                .define("no_space_muffler_in_star_systems", true);
        HIDE_STATION_BUTTON = b.comment("Client: the planet menu hides the station \"+\" where no station can be built (no recipe or no such orbit).")
                .define("hide_unbuildable_station_button", true);
        b.pop();

        b.push("cargo");
        CARGO = b.comment("An unmanned Ad Astra rocket that reaches the top of its flight delivers its cargo instead of exploding: to the",
                        "cargo pad its flight card names, by lander, or docked straight into the pad when a lander has no room above it",
                        "or the pad is on a ship. The card's last user is told where it went, also at the next login.")
                .define("enabled", true);
        CARGO_RETURN = b.comment("A shipment that cannot be delivered (no flight card, no pad on the card, pad or ship gone, rocket tier too",
                        "low, a full pad it docks into) comes back instead of exploding: to the card's recovery home pad, else down at",
                        "the launch site. Cargo is never deleted. Off = Ad Astra's explosion takes it.")
                .define("return_without_card", true);
        CARGO_DROP_HEIGHT = b.comment("A cargo lander appears this many blocks above its pad or landing ground (under a roof: just below it;",
                "with fewer than 4 free blocks above a pad the cargo docks straight in).").defineInRange("drop_height", 96, 16, 400);
        CARGO_FORCED_TICKS = b.comment("How long the landing chunk (and an unmanned rocket's launch chunk) stays loaded at most. After a restart",
                        "the chunks of shipments still under way are loaded again for this long. Never less than 1200 in use: an",
                        "unmanned rocket needs about 870 ticks from its countdown to the top of its flight.")
                .defineInRange("forced_chunk_ticks", 2400, 200, 72000);
        CARGO_PAD_PUSH = b.comment("A cargo pad pushes what it holds into inventories on its sides and below it.").define("pad_push", true);
        CARGO_SOFT_LANDING = b.comment("Cargo landers brake on their own and never explode.").define("soft_landing", true);
        CARGO_FORCE_LAUNCH = b.comment("Keep an unmanned rocket's chunk loaded from countdown to delivery.").define("force_launch_chunk", true);
        b.pop();

        b.push("scoop");
        SCOOP = b.comment("The gas scoop turns Cosmic Horizons' gas blocks in front of it into fluid.").define("enabled", true);
        SCOOP_MB = b.comment("Fluid made per tick at full rate (mB).").defineInRange("mb_per_tick", 10, 1, 1000);
        SCOOP_FE = b.comment("Energy used per tick while scooping (FE); 0 = free.").defineInRange("fe_per_tick", 32, 0, 100000);
        SCOOP_ENERGY = b.comment("Energy buffer (FE).").defineInRange("energy_capacity", 32000, 100, 10_000_000);
        SCOOP_TANK = b.comment("Tank size (mB).").defineInRange("tank_mb", 8000, 1000, 1_000_000);
        SCOOP_REACH = b.comment("How far ahead the scoop looks for gas (blocks, also through the air in front of a ship).")
                .defineInRange("reach", 3, 1, 16);
        SCOOP_PUSH = b.comment("Most fluid pushed into neighbouring tanks per tick (mB).").defineInRange("push_mb_per_tick", 200, 0, 100000);
        SCOOP_YIELDS = b.comment("What each gas block yields: \"block=fluid\" or \"block=#fluid_tag\", optional \"*multiplier\";",
                        "\"dimension@block=...\" and \"dimension@*=...\" override per dimension. Blocks must also be in",
                        "the block tag bons_space_program:scoopable.")
                .defineList("yields", DEFAULT_YIELDS, o -> o instanceof String s && s.indexOf('=') > 0);
        HYDROGEN_NAMESPACES = b.comment("For a \"#tag\" yield: preferred mods for the fluid (first match wins; Mekanism's liquid hydrogen feeds",
                        "the space thrusters and the fuel injector).")
                .defineList("preferred_fluid_namespaces", List.of("mekanism", "ad_astra"), o -> o instanceof String s && !s.isBlank());
        b.pop();

        b.push("advancements");
        TRIGGERS = b.comment("Fire the Space Program tab's own triggers (warp, ship travel, oxygenated cabin, gas harvest, rocket launch).")
                .define("triggers", true);
        CABIN_TICKS = b.comment("How often players are checked for the oxygenated cabin (ticks).").defineInRange("cabin_check_ticks", 40, 10, 1200);
        WARP_WINDOW = b.comment("Ticks after a Cosmic Horizons warp button in which the jump must happen.").defineInRange("warp_window_ticks", 60, 10, 600);
        WARP_DISTANCE = b.comment("Blocks a warp must move the player (or a change of dimension).").defineInRange("warp_min_distance", 256, 16, 100000);
        b.pop();
    }

    private SpaceConfig() {
    }

    /** 2.21.0: stations and cargo rockets are Ad Astra's; without it there are none, whatever the config says. */
    public static boolean stations() {
        return Air.AD_ASTRA && get(STATIONS, true);
    }

    public static int stationY() {
        return get(STATION_Y, 500);
    }

    public static int stationClearance() {
        return get(STATION_CLEARANCE, 300);
    }

    public static int stationSlotSpacing() {
        return get(STATION_SLOT_SPACING, 64);
    }

    public static boolean stationLaunchPad() {
        return get(STATION_LAUNCH_PAD, true);
    }

    public static boolean stationLowDrop() {
        return get(STATION_LOW_DROP, true);
    }

    public static List<? extends String> orbitRewrites() {
        return get(ORBIT_REWRITES, List.of("minecraft:overworld=cosmos:solar_system"));
    }

    public static boolean starSystemsNotPlanets() {
        return get(STAR_SYSTEMS_NOT_PLANETS, true);
    }

    public static boolean keepCosmicFloor() {
        return get(KEEP_COSMIC_FLOOR, true);
    }

    public static boolean noMuffler() {
        return get(NO_MUFFLER, true);
    }

    public static boolean hideStationButton() {
        return get(HIDE_STATION_BUTTON, true);
    }

    public static boolean cargo() {
        return Air.AD_ASTRA && get(CARGO, true);
    }

    public static boolean cargoReturn() {
        return get(CARGO_RETURN, true);
    }

    public static int cargoDropHeight() {
        return get(CARGO_DROP_HEIGHT, 96);
    }

    /**
     * 2.6.12 (space sweep 6 LG6): at least MIN_FORCED_TICKS. The range still admits 200 (a config written that way stays
     * as it is), but a ticket shorter than an unmanned flight (200 countdown + the climb to y 600, about 870 ticks) let the
     * rocket lose its chunk mid-climb and hang "paused" until someone came near.
     */
    public static int cargoForcedTicks() {
        return Math.max(MIN_FORCED_TICKS, get(CARGO_FORCED_TICKS, 2400));
    }

    public static boolean cargoPadPush() {
        return get(CARGO_PAD_PUSH, true);
    }

    public static boolean cargoSoftLanding() {
        return get(CARGO_SOFT_LANDING, true);
    }

    public static boolean cargoForceLaunch() {
        return get(CARGO_FORCE_LAUNCH, true);
    }

    public static boolean scoop() {
        return get(SCOOP, true);
    }

    public static int scoopMb() {
        return get(SCOOP_MB, 10);
    }

    public static int scoopFe() {
        return get(SCOOP_FE, 32);
    }

    public static int scoopEnergy() {
        return get(SCOOP_ENERGY, 32000);
    }

    public static int scoopTank() {
        return get(SCOOP_TANK, 8000);
    }

    public static int scoopReach() {
        return get(SCOOP_REACH, 3);
    }

    public static int scoopPush() {
        return get(SCOOP_PUSH, 200);
    }

    public static List<? extends String> scoopYields() {
        return get(SCOOP_YIELDS, DEFAULT_YIELDS);
    }

    public static List<? extends String> preferredNamespaces() {
        return get(HYDROGEN_NAMESPACES, List.of("mekanism", "ad_astra"));
    }

    public static boolean triggers() {
        return get(TRIGGERS, true);
    }

    public static int cabinTicks() {
        return get(CABIN_TICKS, 40);
    }

    public static int warpWindow() {
        return get(WARP_WINDOW, 60);
    }

    public static int warpDistance() {
        return get(WARP_DISTANCE, 256);
    }

    private static <T> T get(ForgeConfigSpec.ConfigValue<T> value, T fallback) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return fallback;
        }
    }
}
