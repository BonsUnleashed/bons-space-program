package bons.spaceprogram.ships;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * The [ships] sections of Bons Space Program's three config files (SpaceProgramConfig). SERVER (per world,
 * serverconfig/bons_space_program-server.toml, seeded from defaultconfigs/) keeps Starlance's section and key names;
 * the defaults are THIS PACK's values (Starlance's own default is named in each comment), so a new or regenerated world
 * never falls back to free thrusters. COMMON: chat/HUD hints and the Valkyrien Skies height switch, read on both sides.
 * CLIENT: renderer switches.
 */
public final class ShipsConfig {
    public enum LandingMode {
        PLAYER_MENU(true, false), HISTORY(false, true), AUTO_HISTORY(true, true);

        public final boolean openMenu;
        public final boolean useHistory;

        LandingMode(boolean openMenu, boolean useHistory) {
            this.openMenu = openMenu;
            this.useHistory = useHistory;
        }
    }

    public enum ThrusterMode {
        POSITION, GLOBAL
    }

    // [Landing]
    public static ForgeConfigSpec.EnumValue<LandingMode> LANDING_MODE;
    public static ForgeConfigSpec.IntValue LANDING_ACCURACY;
    public static ForgeConfigSpec.IntValue FIRST_LANDING_RANGE;
    public static ForgeConfigSpec.BooleanValue SPHERE_PLANETS;
    public static ForgeConfigSpec.IntValue LANDING_PREP_SECONDS;
    public static ForgeConfigSpec.IntValue PLAYER_LANDING_PREP_SECONDS;
    public static ForgeConfigSpec.IntValue PLAYER_LANDING_CLEARANCE;
    public static ForgeConfigSpec.IntValue ARRIVAL_HOLD_SECONDS;
    // [Thrusters]
    public static ForgeConfigSpec.BooleanValue THRUSTER_MODE_TOGGLE;
    public static ForgeConfigSpec.EnumValue<ThrusterMode> THRUSTER_DEFAULT_MODE;
    public static ForgeConfigSpec.BooleanValue THRUSTER_FLAME_IMPACT;
    public static ForgeConfigSpec.DoubleValue AIR_THRUSTER_STRENGTH;
    public static ForgeConfigSpec.IntValue AIR_THRUSTER_ENERGY;
    public static ForgeConfigSpec.IntValue AIR_THRUSTER_WATER;
    public static ForgeConfigSpec.ConfigValue<List<? extends String>> AIR_DENSITY;
    public static ForgeConfigSpec.DoubleValue POWERFUL_THRUSTER_STRENGTH;
    public static ForgeConfigSpec.IntValue POWERFUL_THRUSTER_ENERGY;
    public static ForgeConfigSpec.IntValue POWERFUL_THRUSTER_FUEL;
    // [Thrusters], 2.6.1 (C8): the nuclear (steam) thruster
    public static ForgeConfigSpec.DoubleValue HEAVY_NUCLEAR_THRUSTER_STRENGTH;
    public static ForgeConfigSpec.IntValue HEAVY_NUCLEAR_THRUSTER_STEAM;
    // 2.15.0 (ND7, ND1)
    public static ForgeConfigSpec.BooleanValue NUCLEAR_OVERDRIVE;
    public static ForgeConfigSpec.DoubleValue NUCLEAR_OVERDRIVE_PUSH;
    public static ForgeConfigSpec.IntValue HEAVY_NUCLEAR_OVERDRIVE_OXYGEN;
    // 2.17.0 (EN1, EN2, EN4, EN5, EN6)
    public static ForgeConfigSpec.DoubleValue LAUNCH_ENGINE_STRENGTH;
    public static ForgeConfigSpec.IntValue LAUNCH_ENGINE_FUEL;
    public static ForgeConfigSpec.IntValue LAUNCH_ENGINE_OXYGEN;
    public static ForgeConfigSpec.DoubleValue JET_ENGINE_STRENGTH;
    public static ForgeConfigSpec.IntValue JET_ENGINE_FUEL;
    public static ForgeConfigSpec.ConfigValue<List<? extends String>> ENGINE_LIQUID_FUELS;
    public static ForgeConfigSpec.DoubleValue HEAVY_ROCKET_ENGINE_STRENGTH;
    public static ForgeConfigSpec.IntValue HEAVY_ROCKET_ENGINE_OXYGEN;
    public static ForgeConfigSpec.DoubleValue SOLID_BOOSTER_STRENGTH;
    public static ForgeConfigSpec.IntValue SOLID_BOOSTER_GRAIN_TICKS;
    public static ForgeConfigSpec.DoubleValue MANEUVERING_THRUSTER_STRENGTH;
    public static ForgeConfigSpec.IntValue MANEUVERING_THRUSTER_ENERGY;
    public static ForgeConfigSpec.IntValue MANEUVERING_THRUSTER_WATER;
    public static ForgeConfigSpec.BooleanValue REGULATOR_FOLLOWS;
    public static ForgeConfigSpec.IntValue REGULATOR_RETURN;
    // [Gyro]
    public static ForgeConfigSpec.DoubleValue GYRO_STRENGTH;
    public static ForgeConfigSpec.IntValue GYRO_ENERGY;
    public static ForgeConfigSpec.BooleanValue GYRO_LIMIT_SPEED;
    public static ForgeConfigSpec.DoubleValue GYRO_MAX_SPEED;
    // [Magnetics]
    public static ForgeConfigSpec.DoubleValue MAGNET_BOOT_DISTANCE;
    public static ForgeConfigSpec.DoubleValue MAGNET_BOOT_MAX_FORCE;
    public static ForgeConfigSpec.DoubleValue MAGNET_BLOCK_DISTANCE;
    public static ForgeConfigSpec.DoubleValue MAGNET_BLOCK_MAX_FORCE;
    public static ForgeConfigSpec.IntValue MAGNET_BLOCK_ENERGY;
    public static ForgeConfigSpec.BooleanValue MAGNET_BLOCK_GENERATOR;
    // [RocketAssembler]
    public static ForgeConfigSpec.IntValue ASSEMBLER_ENERGY;
    public static ForgeConfigSpec.IntValue ASSEMBLER_MAX_BLOCKS;
    public static ForgeConfigSpec.ConfigValue<List<? extends String>> ASSEMBLER_BLACKLIST;
    // [Helm], 2.10.0
    public static ForgeConfigSpec.BooleanValue HELM_ENABLED;
    public static ForgeConfigSpec.BooleanValue HELM_HOLD_EMPTY;
    public static ForgeConfigSpec.BooleanValue HELM_HOLD_CREW;
    public static ForgeConfigSpec.DoubleValue HELM_MAX_TURN;
    public static ForgeConfigSpec.DoubleValue NAVIGATOR_AIR_SPEED;
    /** 2.17.0 (EN8) */
    public static ForgeConfigSpec.BooleanValue HELM_FLIES_CLOCKWORK;
    // [Optimize]
    public static ForgeConfigSpec.BooleanValue EMPTY_SPACE_CHUNKS;
    // [Misc]
    public static ForgeConfigSpec.DoubleValue MAX_DRAG;
    public static ForgeConfigSpec.BooleanValue LIMIT_SPEED;
    public static ForgeConfigSpec.DoubleValue MAX_SPEED;
    public static ForgeConfigSpec.BooleanValue CANCEL_ASSEMBLY;
    public static ForgeConfigSpec.DoubleValue GRAVITY_GEN_DISTANCE;
    public static ForgeConfigSpec.DoubleValue GRAVITY_GEN_MAX_FORCE;
    public static ForgeConfigSpec.BooleanValue PLACE_SHIP_PLATFORM;
    public static ForgeConfigSpec.BooleanValue DISABLE_TELEPORT;
    public static ForgeConfigSpec.BooleanValue VS_HOLD_NEAR_HULL_ONLY;
    public static ForgeConfigSpec.DoubleValue VS_HOLD_MARGIN;

    // common
    public static ForgeConfigSpec.BooleanValue ENTERING_PLANET_HINT;
    public static ForgeConfigSpec.BooleanValue DISABLE_LOD_WARNING;
    public static ForgeConfigSpec.BooleanValue SUPPRESS_PRESS_Y_HINT;
    public static ForgeConfigSpec.BooleanValue SUPPRESS_UNLOCK_HINT;
    public static ForgeConfigSpec.BooleanValue VS_REAL_HEIGHT_RANGE;

    // client
    public static ForgeConfigSpec.BooleanValue DISABLE_DETONATOR_RENDER;
    public static ForgeConfigSpec.BooleanValue DISABLE_PROJECTOR_RENDER;
    public static ForgeConfigSpec.IntValue AIR_THRUSTER_PARTICLES;

    /** SERVER keys, inside [ships]. */
    public static void defineServer(ForgeConfigSpec.Builder b) {
        b.push("Landing");
        LANDING_MODE = b.comment("How a ship lands on a planet (Starlance key; default here: HISTORY).",
                        "PLAYER_MENU: the nearest player aboard picks the spot in Cosmic Horizons' landing menu; no player, no landing.",
                        "HISTORY: where the ship last launched from that planet; the first time, a random spot first_landing range from 0,0.",
                        "AUTO_HISTORY: PLAYER_MENU when a player is aboard, HISTORY otherwise.")
                .defineEnum("ship_landing_mode", LandingMode.HISTORY);
        LANDING_ACCURACY = b.comment("How far from the remembered spot a ship may come down, in chunks (on a square ring).")
                .defineInRange("ship_landing_accuracy", 0, 0, 128);
        FIRST_LANDING_RANGE = b.comment("First landing on a planet in HISTORY mode: chunks from 0,0 (on a square ring). Starlance default 128.")
                .defineInRange("ship_first_landing_spawn_range", 128, 0, 32768);
        SPHERE_PLANETS = b.comment("Measure the distance to a planet to its round surface (radius = half its size), as the round planets are drawn.",
                        "false: Starlance's cube distance (largest axis offset minus half the size).")
                .define("sphere_planet_collision", true);
        // 2.4.0 (JOURNEY)
        LANDING_PREP_SECONDS = b.comment("Before a ship comes down onto a planet, the landing site (7 x 7 chunks around where it arrives) is loaded,",
                        "or generated, while the ship waits at the edge of the atmosphere, at most this many seconds. Generating it",
                        "as the crew arrived stalled the server for seconds and dropped them through the cabin roof. 0 = off.")
                .defineInRange("landing_site_prep_seconds", 30, 0, 600);
        // 2.6.8 (T1)
        PLAYER_LANDING_PREP_SECONDS = b.comment("The same for a player Cosmic Horizons lands on a planet (on foot or in a rocket seat, picked in its",
                        "landing menu): the menu stays open while the 7 x 7 chunks around the spot load or generate, at most this many",
                        "seconds. Landing on ground that did not exist yet froze the server for 8.1 s. 0 = off.")
                .defineInRange("player_landing_prep_seconds", 30, 0, 600);
        // 2.6.9 (the owner 2026-11-12: "Fix it!")
        PLAYER_LANDING_CLEARANCE = b.comment("Cosmic Horizons lands that player at y 550 +- 8 whatever the ground does there; where the ground is higher",
                        "(with a tall-world terrain mod, mountains rise far above that) the player came down inside the rock. With the landing spot loaded,",
                        "the landing starts at least this many blocks above the highest ground around the spot (at most 10 below the",
                        "world's top). 0 = Cosmic Horizons' own y 550 +- 8 everywhere.")
                .defineInRange("player_landing_clearance", 64, 0, 256);
        ARRIVAL_HOLD_SECONDS = b.comment("After a jump between worlds with players aboard, the ship stays where it arrived (its motion kept) until",
                        "every player aboard is out of the loading screen and playing in the new world, with the ship sent to them,",
                        "at most this many seconds; then it moves on as it was moving. A ship that moved before that left its crew",
                        "behind or fell away under them. A slow computer can need several seconds for a new world. 0 = off.")
                .defineInRange("arrival_hold_seconds", 20, 0, 120);
        b.pop();

        b.push("Thrusters");
        THRUSTER_MODE_TOGGLE = b.comment("The wrench can switch a thruster between POSITION and GLOBAL mode.").define("thruster_mode_toggle", true);
        THRUSTER_DEFAULT_MODE = b.comment("Mode of a newly placed thruster.").defineEnum("thruster_default_mode", ThrusterMode.POSITION);
        THRUSTER_FLAME_IMPACT = b.comment("The flame pushes and burns entities in its path and sets the first block it hits on fire.")
                .define("thruster_flame_impact", true);
        // 2.6.2: thruster_strength, thruster_energy_consume_rate and thruster_fuel_consume_rates left with the thruster
        // (the owner 2026-10-28: no thruster that runs on electricity alone); Forge drops them from existing files at load
        AIR_THRUSTER_STRENGTH = b.comment("Air thruster force at full signal, newtons.").defineInRange("air_thruster_strength", 7500.0, 0.0, 1.0E9);
        AIR_THRUSTER_ENERGY = b.comment("Air thruster energy use, FE per tick (default here: 32; Starlance default 0).")
                .defineInRange("air_thruster_energy_consume_rate", 32, 0, Integer.MAX_VALUE);
        AIR_THRUSTER_WATER = b.comment("Air thruster water use where the air is thin, mB per tick at full signal in vacuum.")
                .defineInRange("air_thruster_max_water_consume_rate", 4, 0, Integer.MAX_VALUE);
        AIR_DENSITY = b.comment("Air density per dimension for the air thruster (below 1 it uses water: max rate x (1 - density)).",
                        "\"dimension=density\", \"namespace:*=density\" or \"*=density\"; the first matching entry wins.",
                        "Starlance had overworld 1, nether 1.2 and every other dimension 0 (also modded ones with air).")
                .defineListAllowEmpty(List.of("air_thruster_density"), () -> List.of("minecraft:overworld=1.0", "minecraft:the_nether=1.2",
                        "minecraft:the_end=0.0", "cosmos:*=0.0", "*=1.0"), o -> o instanceof String s && s.contains("="));
        POWERFUL_THRUSTER_STRENGTH = b.comment("Powerful thruster force at full signal, newtons.")
                .defineInRange("powerful_thruster_strength", 450000.0, 0.0, 1.0E9);
        POWERFUL_THRUSTER_ENERGY = b.comment("Powerful thruster energy use, FE per tick.")
                .defineInRange("powerful_thruster_energy_consume_rate", 0, 0, Integer.MAX_VALUE);
        POWERFUL_THRUSTER_FUEL = b.comment("Powerful thruster oxygen use at full signal, mB per tick; hydrogen twice as much (default here: 10).")
                .defineInRange("powerful_thruster_fuel_consume_rate", 10, 0, Integer.MAX_VALUE);
        // 2.6.1 (C8): 1.5 kN per mB/t of steam, so one fuel assembly at full burn (20,000 mB/t) drives one heavy nuclear
        // thruster (2.6.2: C8's large and heavy electric thrusters and their keys are gone; 2.15.0: the one-block nuclear one's)
        HEAVY_NUCLEAR_THRUSTER_STRENGTH = b.comment("Heavy nuclear thruster (3 x 3 x 3) force at full signal, newtons.")
                .defineInRange("heavy_nuclear_thruster_strength", 30000000.0, 0.0, 1.0E9);
        HEAVY_NUCLEAR_THRUSTER_STEAM = b.comment("Heavy nuclear thruster steam use at full signal, mB per tick (Mekanism steam, e.g. from a fission reactor's",
                        "coolant port; the same amount leaves again).")
                .defineInRange("heavy_nuclear_thruster_steam_consume_rate", 20000, 0, Integer.MAX_VALUE);
        // 2.15.0 (ND7)
        NUCLEAR_OVERDRIVE = b.comment("Overdrive: a heavy nuclear thruster at full throttle that has liquid oxygen piped into it burns the oxygen and pushes",
                        "harder while it lasts. At the helm: Rocket mode, full throttle, and the throttle key held. false: it takes no oxygen.")
                .define("nuclear_thruster_overdrive", true);
        NUCLEAR_OVERDRIVE_PUSH = b.comment("How hard Overdrive pushes, against the same engine at full throttle.")
                .defineInRange("nuclear_thruster_overdrive_push", 1.5, 1.0, 5.0);
        HEAVY_NUCLEAR_OVERDRIVE_OXYGEN = b.comment("Liquid oxygen a heavy nuclear thruster burns in Overdrive, mB per tick (its tank holds 160,000 mB).")
                .defineInRange("heavy_nuclear_thruster_overdrive_oxygen_rate", 200, 0, Integer.MAX_VALUE);
        // 2.17.0
        LAUNCH_ENGINE_STRENGTH = b.comment("Launch engine force at full signal, newtons.").defineInRange("launch_engine_strength", 300000.0, 0.0, 1.0E9);
        LAUNCH_ENGINE_FUEL = b.comment("Launch engine fuel use at full signal, mB of diesel per tick (engine_liquid_fuels has the others).")
                .defineInRange("launch_engine_fuel_consume_rate", 8, 0, Integer.MAX_VALUE);
        LAUNCH_ENGINE_OXYGEN = b.comment("Launch engine liquid oxygen use at full signal, mB per tick (liquid fluorine: half).")
                .defineInRange("launch_engine_oxygen_consume_rate", 12, 0, Integer.MAX_VALUE);
        JET_ENGINE_STRENGTH = b.comment("Jet engine force at full signal, newtons, where the air density (air_thruster_density) is 1 or more;",
                        "less where it is lower, nothing where it is 0.")
                .defineInRange("jet_engine_strength", 150000.0, 0.0, 1.0E9);
        JET_ENGINE_FUEL = b.comment("Jet engine fuel use at full signal, mB of diesel per tick.")
                .defineInRange("jet_engine_fuel_consume_rate", 3, 0, Integer.MAX_VALUE);
        ENGINE_LIQUID_FUELS = b.comment("What the launch engine and the jet engine burn: \"#fluid_tag=volume\" or \"namespace:fluid=volume\", how much of it they",
                        "use against diesel (1.0). The first entry that names a fluid counts.")
                .defineListAllowEmpty(List.of("engine_liquid_fuels"), () -> List.of("#forge:lpg=0.55", "#forge:gasoline=0.67",
                        "#ad_astra:efficient_fuel=0.5", "#forge:kerosene=0.9", "#forge:biodiesel=1.0", "#forge:diesel=1.0", "#ad_astra:fuel=0.9",
                        "#forge:ethanol=2.5", "#forge:bioethanol=2.5"), o -> o instanceof String s && s.contains("="));
        HEAVY_ROCKET_ENGINE_STRENGTH = b.comment("Heavy rocket engine (3 x 3 x 3) force at full signal, newtons.")
                .defineInRange("heavy_rocket_engine_strength", 10000000.0, 0.0, 1.0E9);
        HEAVY_ROCKET_ENGINE_OXYGEN = b.comment("Heavy rocket engine liquid oxygen use at full signal, mB per tick; liquid hydrogen twice as much (methane and",
                        "fluorine: half, as in the powerful thruster).")
                .defineInRange("heavy_rocket_engine_oxygen_consume_rate", 200, 0, 1000000);
        SOLID_BOOSTER_STRENGTH = b.comment("Solid booster force while it burns, newtons per nozzle.")
                .defineInRange("solid_booster_strength", 900000.0, 0.0, 1.0E9);
        SOLID_BOOSTER_GRAIN_TICKS = b.comment("How long one solid propellant burns in one nozzle, ticks (a casing holds four).")
                .defineInRange("solid_booster_ticks_per_propellant", 50, 1, 72000);
        MANEUVERING_THRUSTER_STRENGTH = b.comment("Maneuvering thruster force of one of its four jets, newtons.")
                .defineInRange("maneuvering_thruster_strength", 20000.0, 0.0, 1.0E9);
        MANEUVERING_THRUSTER_ENERGY = b.comment("Maneuvering thruster energy use of one jet at full power, FE per tick.")
                .defineInRange("maneuvering_thruster_energy_consume_rate", 64, 0, Integer.MAX_VALUE);
        MANEUVERING_THRUSTER_WATER = b.comment("Maneuvering thruster water use of one jet at full power, mB per tick, in air as in space.")
                .defineInRange("maneuvering_thruster_water_consume_rate", 8, 0, Integer.MAX_VALUE);
        b.pop();

        // 2.15.0 (ND1, the closed cycle)
        b.push("SteamRegulator");
        REGULATOR_FOLLOWS = b.comment("A Steam Regulator turns the reactor's burn rate down to the steam the ship takes (up to the rate set on the",
                        "reactor's own screen), so an idle ship burns next to nothing; it also turns it down when the core gets too hot or",
                        "the waste tank is full. false: the burn rate stays as it was set.")
                .define("steam_regulator_follows_demand", true);
        REGULATOR_RETURN = b.comment("Steam nobody needs that a Steam Regulator puts back into the reactor's coolant, mB per tick (0: none).")
                .defineInRange("steam_regulator_return_rate", 20000, 0, Integer.MAX_VALUE);
        b.pop();

        b.push("Gyro");
        GYRO_STRENGTH = b.comment("Most torque a gyro applies on any axis.").defineInRange("gyro_strength", 350000.0, 0.0, 1.0E9);
        GYRO_ENERGY = b.comment("Gyro energy use, FE per tick (default here: 256; Starlance default 0).")
                .defineInRange("gyro_energy_consume_rate", 256, 0, Integer.MAX_VALUE);
        GYRO_LIMIT_SPEED = b.comment("Limit how fast a gyro spins the ship.").define("gyro_limit_speed", true);
        GYRO_MAX_SPEED = b.comment("Spin (radians per second, as Starlance: 80 is about 760 rpm) above which gyros only slow the ship's turning.")
                .defineInRange("gyro_max_speed", 80.0, 0.0, 10000.0);
        b.pop();

        b.push("Magnetics");
        MAGNET_BOOT_DISTANCE = b.comment("Distance in blocks at which magnetic boots pull you down.")
                .defineInRange("magnet_boot_distance", 6.0, 0.0, 64.0);
        MAGNET_BOOT_MAX_FORCE = b.comment("Most downward acceleration magnetic boots apply (blocks/tick^2).")
                .defineInRange("magnet_boot_max_force", 0.08, 0.0, 10.0);
        MAGNET_BLOCK_DISTANCE = b.comment("Distance in blocks at which magnet blocks pull ships.")
                .defineInRange("magnet_block_distance", 6.0, 0.0, 64.0);
        MAGNET_BLOCK_MAX_FORCE = b.comment("Most force one magnet block applies, at 1 block distance.")
                .defineInRange("magnet_block_max_force", 50000.0, 0.0, 1.0E9);
        MAGNET_BLOCK_ENERGY = b.comment("Energy a magnet block uses at full power, FE per tick.")
                .defineInRange("magnet_block_consume_energy", 0, 0, Integer.MAX_VALUE);
        MAGNET_BLOCK_GENERATOR = b.comment("Kept so Starlance configs load. Starlance's generator mode was unfinished and is not carried over:",
                        "a magnet switched to generator mode is inert whatever this says.")
                .define("magnet_block_generator", false);
        b.pop();

        b.push("RocketAssembler");
        ASSEMBLER_ENERGY = b.comment("Energy one assembly costs, FE.").defineInRange("energy_consumption", 0, 0, Integer.MAX_VALUE);
        ASSEMBLER_MAX_BLOCKS = b.comment("Most blocks the rocket assembler assembles.").defineInRange("max_assemble_blocks", 589824, 1, Integer.MAX_VALUE);
        ASSEMBLER_BLACKLIST = b.comment("Assembly is cancelled if it includes any of these blocks.")
                .defineListAllowEmpty(List.of("assemble_blacklist"), () -> List.of("minecraft:barrier", "minecraft:bedrock", "minecraft:command_block"),
                        o -> o instanceof String);
        b.pop();

        // 2.10.0
        b.push("Helm");
        HELM_ENABLED = b.comment("The helm flies ships. false: the seat still seats, it moves nothing.").define("helm_enabled", true);
        HELM_HOLD_EMPTY = b.comment("A ship its helm was flying keeps flying itself when the pilot leaves the seat or the game: it stops and holds",
                        "its place (or finishes the Navigator's order). false: its engines go off, as if nobody were there.")
                .define("helm_holds_without_pilot", true);
        HELM_HOLD_CREW = b.comment("Where there is no gravity the deck of a ship its helm flies holds those aboard, whichever way the ship lies: they can",
                        "walk on the way, and whoever stands still keeps the place. It pulls them in from as far and as hard as magnetic boots",
                        "do. Beyond that distance they float. false: only boots hold them.")
                .define("helm_holds_crew", true);
        HELM_MAX_TURN = b.comment("Fastest a helm turns a ship, radians per second (big ships turn as fast as their gyros and thrusters allow).")
                .defineInRange("helm_max_turn", 0.9, 0.05, 6.0);
        NAVIGATOR_AIR_SPEED = b.comment("Fastest the Navigator flies a ship inside a world with ground, blocks per second.")
                .defineInRange("navigator_air_speed", 60.0, 5.0, 150.0);
        // 2.17.0 (EN8)
        HELM_FLIES_CLOCKWORK = b.comment("The helm also flies Clockwork's propellers and gas thrusters: it turns down what they push with, as much as it",
                        "needs, and counts on them. A Channel Tuner on one of them leaves it alone. false: they push as they are set.")
                .define("helm_flies_clockwork", true);
        b.pop();

        b.push("Optimize");
        EMPTY_SPACE_CHUNKS = b.comment("Do not load or save chunks in Cosmic Horizons' space worlds (less memory and disk at high speed);",
                        "then blocks can only be built on ships. Turn on Misc.enable_place_ship_platform with it. Off by default.")
                .define("enable_empty_space_chunk", false);
        b.pop();

        b.push("Misc");
        MAX_DRAG = b.comment("Most force the drag inducer uses to slow a ship.").defineInRange("max_drag", 15000.0, 0.0, 1.0E9);
        LIMIT_SPEED = b.comment("Thrusters stop pushing a ship past max_speed.").define("limit_speed", true);
        MAX_SPEED = b.comment("Speed limit for thrusters, blocks per second.").defineInRange("max_speed", 150.0, 0.0, 100000.0);
        CANCEL_ASSEMBLY = b.comment("Kept so Starlance configs load; no effect. Starlance cancelled Valkyrien Skies' own multi-block assembly",
                        "above y 319 in Cosmic Horizons' star systems, which made the VS assembler, Eureka helms and Clockwork crash there.",
                        "Here that assembly simply works.")
                .define("cancel_assembly", true);
        GRAVITY_GEN_DISTANCE = b.comment("Distance in blocks at which a gravity inducer pulls you down.")
                .defineInRange("gravity_gen_distance", 6.0, 0.0, 64.0);
        GRAVITY_GEN_MAX_FORCE = b.comment("Most downward acceleration a gravity inducer applies (blocks/tick^2).")
                .defineInRange("gravity_gen_max_force", 0.08, 0.0, 10.0);
        PLACE_SHIP_PLATFORM = b.comment("Cosmic Horizons' platform key (N) places the held block as a new one-block ship (default here: true).")
                .define("enable_place_ship_platform", true);
        DISABLE_TELEPORT = b.comment("No ship travel between worlds at all.").define("disable_teleport", false);
        VS_HOLD_NEAR_HULL_ONLY = b.comment("Valkyrien Skies holds mobs, items, vehicles and players still while a ship near them is not loaded",
                        "(ships load only around players), so nothing falls through it. It holds everything within the ship's whole",
                        "shipyard chunks, about 32 blocks around a small ship: cargo landers, mobs and items beside a parked ship froze,",
                        "and players near one could not move at login. true: only near the ship's real hull (vs_hold_margin);",
                        "false: Valkyrien Skies' own area.")
                .define("vs_hold_near_hull_only", true);
        VS_HOLD_MARGIN = b.comment("With vs_hold_near_hull_only: how close to a ship's hull (blocks, plus the entity's speed; players 6 more)",
                        "the hold still applies.")
                .defineInRange("vs_hold_margin", 4.0, 0.0, 64.0);
        b.pop();
    }

    /** COMMON keys, inside [ships]. */
    public static void defineCommon(ForgeConfigSpec.Builder c) {
        ENTERING_PLANET_HINT = c.comment("Tell players near a planet how far they are from entering it.").define("show_entering_planet_hint", true);
        DISABLE_LOD_WARNING = c.comment("No chat warning when Valkyrien Skies' lodDetail is below 4096.").define("disable_lod_warning", false);
        SUPPRESS_PRESS_Y_HINT = c.comment("Hide Cosmic Horizons' \"Press Y to open GUI\" hint.").define("supressess_press_y_hint", false);
        SUPPRESS_UNLOCK_HINT = c.comment("Hide Cosmic Horizons' \"/unlock\" hint after changing dimension (default here: true).")
                .define("supressess_unlock_hint", true);
        VS_REAL_HEIGHT_RANGE = c.comment("Tell Valkyrien Skies the real build height of Cosmic Horizons' worlds, so ships collide with terrain and",
                        "builds there: the planets' whole height (y -64..735 since 2.6.11; Mars from y -192, the Martian Hollows), and in",
                        "the star systems the part of their height centred on the overworld's middle (with an overworld of",
                        "y -64..831: y -496..1263; space stations at y 500), so ships built in space sit where ships built on Earth do.",
                        "false: Starlance's y -64..319 for every Cosmic Horizons world (ships built in this overworld then collide only",
                        "below y 320 there). Read once per game start; keep it the same on the server and every client.")
                .define("vs_real_height_range", true);
    }

    /** 2.8.10 (B1): the engines' flames and the light they throw (client). */
    public static ForgeConfigSpec.BooleanValue ENGINE_PLUMES;
    public static ForgeConfigSpec.BooleanValue ENGINE_PLUME_LIGHT;

    /** CLIENT keys, inside [ships]. */
    public static void defineClient(ForgeConfigSpec.Builder k) {
        k.push("Optimize");
        DISABLE_DETONATOR_RENDER = k.comment("Do not draw the beam of Cosmic Horizons' detonator (more FPS).").define("disable_detonator_render", true);
        DISABLE_PROJECTOR_RENDER = k.comment("Do not draw Cosmic Horizons' projector holograms (more FPS).").define("disable_projector_render", false);
        AIR_THRUSTER_PARTICLES = k.comment("Air-jet particles per air or creative thruster per tick (Starlance drew 100, which fills the particle limit",
                        "with about 20 such thrusters).")
                .defineInRange("air_thruster_particles", 20, 0, 100);
        // 2.8.10 (B1)
        ENGINE_PLUMES = k.comment("Engines burn with a flame of their own: a jet with shock diamonds in air, a wide violet bell in vacuum, short and",
                        "smoky in thick gas, a star from far away. false = the older puffs of particles (then air_thruster_particles counts).")
                .define("engine_plumes", true);
        ENGINE_PLUME_LIGHT = k.comment("The flame lights the hull and the ground around it (at most ten lights at once, nearest first). Needs engine_plumes.")
                .define("engine_plume_light", true);
        k.pop();
    }

    private ShipsConfig() {
    }

    /** A config value, or its default before the file is loaded (server configs load only once a world opens). */
    public static <T> T get(ForgeConfigSpec.ConfigValue<T> value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return value.getDefault();
        }
    }

    public static boolean on(ForgeConfigSpec.BooleanValue value) {
        return get(value);
    }
}
