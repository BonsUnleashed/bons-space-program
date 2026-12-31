package bons.spaceprogram.compat;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * [compat] sections. Common config (bons_space_program-common.toml, each side reads its own file): switches that act on
 * one side only (most of them on the server). Server config (serverconfig/bons_space_program-server.toml, per world; since
 * 2.1.0, COMPAT-08): lander_auto_brake, gravity_bubbles_absolute and ship_gravity_bubbles, which the client uses too
 * (it moves a ridden lander and runs Cosmic Horizons' gravity for the local player): Forge sends the server's values to
 * every client at login, so both sides always agree. Before a world is loaded those three read their defaults.
 */
public final class CompatConfig {
    private static ForgeConfigSpec.BooleanValue QUIET;
    private static ForgeConfigSpec.BooleanValue FAR_PLANE;
    private static ForgeConfigSpec.BooleanValue GATE_SCANS;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> REMOVED_DIMENSIONS;
    private static ForgeConfigSpec.BooleanValue ACID_VENUS_ONLY;
    private static ForgeConfigSpec.BooleanValue WARP_GUARD;
    private static ForgeConfigSpec.BooleanValue ROCKET_DROP;
    private static ForgeConfigSpec.BooleanValue SKIP_RENDER_COPIES;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> DH_NO_GENERATION;
    private static ForgeConfigSpec.BooleanValue SKIP_ENTITY_SAVE;
    private static ForgeConfigSpec.BooleanValue ROCKET_ROUTES;
    private static ForgeConfigSpec.BooleanValue CREW_ROUTES;
    private static ForgeConfigSpec.BooleanValue DRY_LANDING;
    private static ForgeConfigSpec.IntValue DRY_RADIUS;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> DH_NO_RENDERING;
    private static ForgeConfigSpec.BooleanValue LANDER_AUTO_BRAKE;
    private static ForgeConfigSpec.BooleanValue LANDER_KEEPS_CARGO;
    private static ForgeConfigSpec.BooleanValue SULFUR_DRAIN;
    private static ForgeConfigSpec.BooleanValue MOBS_DESPAWN;
    private static ForgeConfigSpec.BooleanValue DISTRIBUTOR_REBUILD;
    private static ForgeConfigSpec.BooleanValue DISTRIBUTOR_FIXED_USE;
    private static ForgeConfigSpec.BooleanValue STAR_CRAWLER_POUNCE;
    private static ForgeConfigSpec.BooleanValue PLANET_VARIANTS;
    private static ForgeConfigSpec.BooleanValue BOSS_BARS;
    private static ForgeConfigSpec.BooleanValue FAST_PATHS;
    private static ForgeConfigSpec.BooleanValue SYNC_ON_CHANGE;
    private static ForgeConfigSpec.BooleanValue JOIN_GRAVITY_FIX;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SOLAR_OVERRIDES;
    private static ForgeConfigSpec.BooleanValue GRAVITY_SPARES_FLYERS;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> GRAVITY_SPARED;
    private static ForgeConfigSpec.BooleanValue GATE_GRAVITY_HOOKS;
    private static ForgeConfigSpec.BooleanValue ARROW_GROUND_FLAG;
    private static ForgeConfigSpec.BooleanValue TICKER_SYNC_SKIP;
    private static ForgeConfigSpec.BooleanValue PLANET_WEATHER;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> PLANET_WEATHER_CYCLES;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> PLANET_WEATHER_NAMESPACES;
    private static ForgeConfigSpec.BooleanValue PLANET_WEATHER_VISUALS;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> GAS_GIANT_LIGHTNING;
    private static ForgeConfigSpec.BooleanValue GAS_GIANT_FOG;
    static final java.util.List<String> DEFAULT_GAS_LIGHTNING = java.util.List.of("cosmos:jupiterlands=100-400",
            "cosmos:saturn_lands=300-900", "cosmos:uranus_lands=600-1800", "cosmos:neptune_lands=200-600", "cosmos:j_1407blands=150-500");
    // ---- 2.6.18 (space sweep 7, lane air; the owner 2026-11-22 "DO IT ALL!"): VE5, MA7, JU8, X11, JU6, X13
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> STORM_LIGHTNING;
    /** A new key, not new rows of gas_giant_lightning: a config file written by an older version keeps its own list. */
    static final java.util.List<String> DEFAULT_STORM_LIGHTNING = java.util.List.of("cosmos:venuslands=60-200",
            "cosmos:marslands=40-160,sheet");
    private static ForgeConfigSpec.BooleanValue VIOLET_BOLTS;
    private static ForgeConfigSpec.BooleanValue SHEET_FLASHES;
    private static ForgeConfigSpec.BooleanValue SKY_VEIL;
    private static ForgeConfigSpec.DoubleValue SKY_VEIL_STRENGTH;
    private static ForgeConfigSpec.DoubleValue SKY_VEIL_BELOW;
    private static ForgeConfigSpec.BooleanValue PLANET_SKY;   // 2.8.10 (B3)
    private static ForgeConfigSpec.BooleanValue AIR_MOTES;
    private static ForgeConfigSpec.BooleanValue LIGHTNING_BLOOMS;
    private static ForgeConfigSpec.BooleanValue SMALL_LIFE;
    // ---- 2.6.18 (space sweep 7, lane air_big; A17 dead worlds that still move, A18 weather with a front)
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SQUALL_CYCLES;
    /** New keys, not new rows of planet_weather_cycles: a config file written by an older version keeps its own list. */
    static final java.util.List<String> DEFAULT_SQUALLS = java.util.List.of("cosmos:jupiterlands=squall,18000-48000,1600-3600",
            "cosmos:saturn_lands=squall,24000-60000,1600-3600", "cosmos:j_1407blands=squall,18000-48000,1600-3600");
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SKY_EVENTS;
    static final java.util.List<String> DEFAULT_SKY_EVENTS = java.util.List.of("cosmos:earth_moon=shower,72000-144000,2400-6000,0.35",
            "cosmos:earth_moon=quake,36000-108000,40-80", "cosmos:mercury_wasteland=shower,72000-144000,2400-6000,0.35",
            "cosmos:mercury_wasteland=quake,36000-108000,40-80", "cosmos:europa_lands=shower,72000-144000,2400-6000,0.35",
            "cosmos:j_1900=shower,72000-144000,2400-6000,0.35");
    private static ForgeConfigSpec.BooleanValue STORM_BIOME_LIGHTNING;
    private static ForgeConfigSpec.BooleanValue STORM_FRONTS;
    private static ForgeConfigSpec.BooleanValue STORM_VOICES;
    private static ForgeConfigSpec.BooleanValue STORM_AFTERMATH;
    private static ForgeConfigSpec.BooleanValue SQUALL_VISUALS;
    private static ForgeConfigSpec.BooleanValue HEIGHT_WIND;
    private static ForgeConfigSpec.BooleanValue DUST_DEVILS;
    private static ForgeConfigSpec.BooleanValue METEOR_SHOWERS;
    private static ForgeConfigSpec.BooleanValue QUAKE_EFFECTS;
    private static ForgeConfigSpec.BooleanValue CAMERA_SHAKE;
    private static ForgeConfigSpec.BooleanValue CHARGED_DUST;
    private static ForgeConfigSpec.BooleanValue LAVA_SEA_BREATH;
    private static ForgeConfigSpec.BooleanValue FUMAROLES;
    private static ForgeConfigSpec.BooleanValue DAWN_VAPOUR;
    private static ForgeConfigSpec.BooleanValue SPORE_FALL;
    private static ForgeConfigSpec.BooleanValue EUROPA_PLUME_FOUNTAIN;
    private static ForgeConfigSpec.BooleanValue GLACIO_SPRING_STEAM;
    private static ForgeConfigSpec.BooleanValue MARS_BASIN_HAZE;
    private static ForgeConfigSpec.BooleanValue GRAVITY_BUBBLES;
    private static ForgeConfigSpec.BooleanValue SHIP_GRAVITY;
    private static ForgeConfigSpec.BooleanValue MEKANISM_GAS;
    private static ForgeConfigSpec.BooleanValue SPACE_FAUNA;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SPACE_FAUNA_DIMENSIONS;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SPACE_FAUNA_SPECIES;
    private static ForgeConfigSpec.IntValue SPACE_FAUNA_INTERVAL;
    private static ForgeConfigSpec.IntValue SPACE_FAUNA_DESPAWN;
    private static ForgeConfigSpec.BooleanValue LUNARIAN_MAP;
    private static ForgeConfigSpec.BooleanValue WILDFIRE_RULES;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> WILDFIRE_DIMENSIONS;
    private static ForgeConfigSpec.IntValue WILDFIRE_COOLDOWN;
    private static ForgeConfigSpec.IntValue WILDFIRE_SPACING;
    private static ForgeConfigSpec.BooleanValue SUIT_GOLD;
    private static ForgeConfigSpec.BooleanValue LUNARIAN_CURE;
    private static ForgeConfigSpec.BooleanValue LUNARIAN_PAD_TRADER;
    private static ForgeConfigSpec.BooleanValue LUNARIAN_TRADES;
    private static ForgeConfigSpec.BooleanValue PHANTOM_DAY_RULE;
    private static ForgeConfigSpec.BooleanValue LIGHT_PREFILTER;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> LIGHT_PREFILTER_ENTITIES;
    private static ForgeConfigSpec.BooleanValue ACID_SHIP_SHELTER;
    private static ForgeConfigSpec.BooleanValue MOON_SURFACE_LIFELESS;
    private static ForgeConfigSpec.IntValue DH_LOD_GLOW_MIN_LIGHT;
    private static ForgeConfigSpec.BooleanValue OCULUS_PATCH_CACHE;
    private static ForgeConfigSpec.IntValue STALL_SAMPLER_MS;
    private static ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> DH_LOD_HIDDEN_BLOCKS;
    private static ForgeConfigSpec.BooleanValue DH_LOD_PLANT_GLOW;
    /** 2.6.14: what the five gas giants are made of: Cosmic Horizons' nine gas blocks and its core block, and this mod's
     *  cloud and deep cloud layers (their floating layers became towers in Distant Horizons' coarse far terrain). */
    static final java.util.List<String> DEFAULT_DH_HIDDEN = java.util.List.of("cosmos:ammonia", "cosmos:argon", "cosmos:boron",
            "cosmos:flourine", "cosmos:helium", "cosmos:hydrogen", "cosmos:methane", "cosmos:nitrogen", "cosmos:vapour",
            "cosmos:stone_core_block",
            "bons_space_program:jupiter_cloud", "bons_space_program:jupiter_deep_cloud",
            "bons_space_program:saturn_cloud", "bons_space_program:saturn_deep_cloud",
            "bons_space_program:uranus_cloud", "bons_space_program:uranus_deep_cloud",
            "bons_space_program:neptune_cloud", "bons_space_program:neptune_deep_cloud",
            "bons_space_program:j1407b_cloud", "bons_space_program:j1407b_deep_cloud",
            // 2.6.18 (space sweep 7 JU5 / UR2, lane giants_deep): the deep's glowing sea (its islands are core block) and the
            // diamond dust on Uranus' and Neptune's top decks, which would float alone over the hidden decks
            "bons_space_program:deep_glow_silver", "bons_space_program:deep_glow_blue", "bons_space_program:deep_glow_red",
            "bons_space_program:diamond_dust");
    static final java.util.List<String> DEFAULT_PREFILTER = java.util.List.of("ad_astra:glacian_ram=animal", "minecraft:blaze=monster",
            "fowlplay:penguin=animal");
    static final java.util.List<String> DEFAULT_WEATHER = java.util.List.of(
            "cosmos:venuslands=storm,12000-36000,2400-7200",
            "cosmos:uranus_lands=storm,9600-30000,3600-9600",
            "cosmos:neptune_lands=storm,9600-30000,3600-9600",
            "cosmos:glacio_lands=storm,8400-24000,3600-9600",
            "cosmos:marslands=dust,24000-72000,4800-12000");
    static final java.util.List<String> STAR_SYSTEMS = java.util.List.of("cosmos:solar_system", "cosmos:alpha_system",
            "cosmos:b_1400_centauri", "cosmos:gaia_bh_1");
    static final java.util.List<String> DEFAULT_FAUNA = java.util.List.of("bons_space_program:orbit_shoal,12,3,6,50",
            "bons_space_program:rain_bladder,2,1,2,20", "bons_space_program:crescent_gullet,1,1,1,3");
    private static java.util.List<? extends String> sparedSource;
    private static java.util.Set<String> spared = java.util.Set.of();
    static final java.util.List<String> DEFAULT_SOLAR = java.util.List.of("cosmos:solar_system=32", "cosmos:alpha_system=32",
            "cosmos:b_1400_centauri=32", "cosmos:gaia_bh_1=32");

    public static void define(ForgeConfigSpec.Builder b) {
        QUIET = b.comment("Silence Cosmic Horizons' leftover debug line (logged 20 times a second while a player holds a titanium sword).")
                .define("quiet_cosmic_debug_log", true);
        FAR_PLANE = b.comment("Client: keep Cosmic Horizons' infinite camera far plane inside its own dimensions only. Elsewhere the far plane",
                        "is the normal one (widened to loaded Valkyrien Skies ships, as VS does), which brings back shader clouds and",
                        "water reflections in the overworld.")
                .define("scope_far_plane", true);
        GATE_SCANS = b.comment("Client: Cosmic Horizons' projector, detonator-ray and power-line spark renderers each scan every block entity",
                        "within render distance twice a frame, in every dimension. Check once a second whether any of their",
                        "blocks is loaded nearby and skip the scans while none is. Where one is, Cosmic Horizons renders as before.")
                .define("gate_cosmic_block_scans", true);
        REMOVED_DIMENSIONS = b.comment("Dimensions of these namespaces are not loaded, in new and existing worlds (their entries leave level.dat at",
                        "the next save; emptying the list or removing this mod brings them back, with what was built there). Their",
                        "Ad Astra planet records go with them, so its rocket menu never looks up a missing dimension; Ad Astra's",
                        "machines and items stay. [\"ad_astra\"] = Ad Astra's own 5 planets and 6 orbits are gone and space travel",
                        "uses Cosmic Horizons only. Players who logged out there come back at their bed or where the world begins, and",
                        "a ship that stands there waits until its world is back. Default: empty, every dimension stays. Takes",
                        "effect at world load.")
                .defineList("removed_dimension_namespaces", java.util.List.of(), o -> o instanceof String s && !s.isBlank());
        ACID_VENUS_ONLY = b.comment("Cosmic Horizons' sulphuric acid deletes neighbouring blocks only on Venus (cosmos:venuslands); acid carried",
                        "elsewhere in a bucket no longer eats blocks.")
                .define("acid_only_on_venus", true);
        WARP_GUARD = b.comment("Cosmic Horizons' rocket coordinate warp does nothing (with a chat hint) when the typed coordinates did not reach",
                        "the server, which is always the case on a dedicated server; it used to warp the rocket to 0,0,0.")
                .define("guard_empty_coordinate_warp", true);
        ROCKET_DROP = b.comment("A Cosmic Horizons rocket that dies (lava, void, mobs) drops its rocket item with its engine tier.")
                .define("rocket_drops_item", true);
        SKIP_RENDER_COPIES = b.comment("Client: Cosmic Horizons' sky and planet renderer copies its planet data every frame and only reads the",
                        "copies. Read the originals instead (same picture; the copies took 11 % of the render thread in space).")
                .define("skip_render_copies", true);
        DH_NO_GENERATION = b.comment("Distant Horizons does no distant LOD generation in these dimensions (Cosmic Horizons' empty, flat star",
                        "systems): its rough surface estimate drew a huge slab under every player in space. LODs of what players build",
                        "there still come from loaded chunks. Empty list = Distant Horizons generates everywhere. Takes effect at world load.")
                .defineList("dh_no_distant_generation_in", java.util.List.of("cosmos:solar_system", "cosmos:alpha_system",
                        "cosmos:b_1400_centauri", "cosmos:gaia_bh_1"), o -> o instanceof String s && !s.isBlank());
        SKIP_ENTITY_SAVE = b.comment("Cosmic Horizons' zero-gravity hook runs after every tick of every dropped item, minecart and lit TNT in every",
                        "dimension and first saves the whole entity (item NBT included) to read an \"onGround\" flag that Minecraft",
                        "writes as \"OnGround\", so the answer is always no. Answer no directly: same behaviour, no save.")
                .define("skip_entity_save_in_gravity_hook", true);
        ROCKET_ROUTES = b.comment("Ad Astra's rockets fly to Cosmic Horizons' planets: at y 600 its planet menu lists the 13 planets of this jar's",
                        "planet records (Moon tier 1, Mars 2, Venus, Mercury, Europa and Jupiter 3, the rest 4) and lands there by",
                        "lander. The records leave oxygen, temperature and gravity to [life_support] and Cosmic Horizons.",
                        "False = the menu lists Earth only (the earlier behaviour); the star-system record of a solar system that keeps",
                        "a planet stays (Sol space for Earth), so space stations still work. Takes effect at the next data reload",
                        "(/reload or restart).")
                .define("ad_astra_rockets_to_cosmic_planets", true);
        CREW_ROUTES = b.comment("False = an Ad Astra rocket with a player aboard flies only between the world it left, that world's own space stations",
                        "and its neighbour: a planet's moon, a moon's planet. To Cosmic Horizons' other planets people travel by ship or nodule, through space. Unmanned cargo",
                        "rockets still reach every planet of their tier. True = the planet menu takes crews to every planet of the",
                        "rocket's tier, as up to 2.14.0.")
                .define("ad_astra_crews_to_other_planets", false);
        DRY_LANDING = b.comment("An Ad Astra landing on a Cosmic Horizons planet, away from the player's own launch spot there, comes down on",
                        "the nearest dry ground (Cosmic Horizons' planets have acid, lava, water and powder-snow seas; Ad Astra's had none).")
                .define("ad_astra_dry_landing", true);
        DRY_RADIUS = b.comment("How far (blocks) the dry-landing search may move the lander.")
                .defineInRange("dry_landing_search_radius", 512, 32, 2048);
        // 2.6.8: kept so existing files load; DhSpaceRendering only warns when it is not empty
        DH_NO_RENDERING = b.comment("No longer applied (2.6.8): up to 2.6.7 Distant Horizons drew nothing in these dimensions, but DH 3.3",
                        "saves that switch into DistantHorizons.toml (rendererMode = DISABLED) and then stays off everywhere.",
                        "A dimension listed here is only reported in the log; switch DH off by hand where wanted.")
                .defineList("dh_no_rendering_in", java.util.List.of(), o -> o instanceof String s && !s.isBlank());
        LANDER_KEEPS_CARGO = b.comment("A crashing Ad Astra lander still explodes, but its rocket item and cargo end up in a chest in the crater",
                        "(Ad Astra deleted them); the passenger is told where.")
                .define("lander_crash_keeps_cargo", true);
        SULFUR_DRAIN = b.comment("An exploding Ad Astra sulfur creeper drains a suited player's oxygen by distance: 875 mB at the blast, none",
                        "from 7 blocks away (12 for a charged creeper), times the share of the player the blast can see (Minecraft's",
                        "explosion exposure: nothing through a solid wall). Ad Astra measured the player's distance to itself, so",
                        "every suited player within 6 blocks (12 charged) lost 875 mB, through walls too.")
                .define("sulfur_creeper_drain_by_distance", true);
        MOBS_DESPAWN = b.comment("Ad Astra's moglers, zombified moglers, pygros and pygro brutes despawn like other monsters when no player is",
                        "near, unless they are persistent (name tag, bred, PersistenceRequired) or a structure placed them. Ad Astra",
                        "kept every one forever while they still counted toward the monster cap.")
                .define("ad_astra_mobs_despawn", true);
        DISTRIBUTOR_REBUILD = b.comment("A running Ad Astra oxygen distributor rebuilds its air bubble on its first tick after it was loaded or",
                        "moved (a ship's jump to another dimension recreates it), not up to 5 seconds later.")
                .define("distributor_rebuild_on_load", true);
        DISTRIBUTOR_FIXED_USE = b.comment("Ad Astra before 1.15.21: its oxygen distributor uses the oxygen its screen shows: max(1, bubble blocks /",
                        "1500) mB per tick (1 up to 2,999 blocks, 2 up to 4,499, 3 up to 5,999, 4 at 6,000); its own accounting took",
                        "1 mB per tick for any bubble size after a free warm-up. Ad Astra 1.15.21 and newer do this themselves: the",
                        "fix is then not applied and this switch does nothing.")
                .define("distributor_fixed_oxygen_use", true);
        STAR_CRAWLER_POUNCE = b.comment("Ad Astra's star crawlers pounce at a target 2 to 4 blocks away (a spider's leap; in low gravity it",
                        "becomes a long bound).")
                .define("star_crawler_pounce", true);
        PLANET_VARIANTS = b.comment("Planet variants of Ad Astra mobs: glacian rams on Pluto have 50 % more",
                        "health and 2 armor; moglers on Venus set what they hit on fire for 3 seconds. The stats are permanent",
                        "attribute modifiers; with this off they are removed from each such mob the next time it loads.")
                .define("planet_mob_variants", true);
        BOSS_BARS = b.comment("The five Super bosses of Ad Astra: More Structures (Super Lunarian, Raptor, Mogler, Evoker and Golem, found",
                        "by their death loot table) show a boss bar to players within 48 blocks who can see them. Each also marks",
                        "the floor under its target and strikes it (fire, weakness, blindness, slowness or mining fatigue); this",
                        "option does not switch that off.")
                .define("structure_boss_bars", true);
        FAST_PATHS = b.comment("Skip per-entity work of Ad Astra whose answer is already known: its air and temperature damage checks in a",
                        "dimension that is breathable (temperature -50..70 C) everywhere, i.e. Ad Astra and [life_support]",
                        "say so and no block in it has its own entry (no oxygen distributor or gravity normalizer ran there), and its",
                        "per-block gravity lookup in a dimension without such entries (the answer is the dimension's value). Same",
                        "results. The air skip turns itself off if another mod listens to Ad Astra's entity oxygen event.")
                .define("ad_astra_fast_paths", true);
        SYNC_ON_CHANGE = b.comment("Ad Astra sends every player its local oxygen, temperature and gravity 4 times a second. Send it only when",
                        "it changed (checked at the same moments, and always every 5 seconds and after joining, respawning or a",
                        "dimension change). The client ends up with the same values.")
                .define("ad_astra_sync_on_change", true);
        JOIN_GRAVITY_FIX = b.comment("Client: before Ad Astra's first planet-data packet after joining a world, its movement code used 9.807",
                        "times normal gravity for the local player. Use normal gravity (and air, 15 C) until that packet arrives.")
                .define("ad_astra_join_gravity_fix", true);
        SOLAR_OVERRIDES = b.comment("Ad Astra solar panels make this much energy per tick (by day, under open sky) in these dimensions:",
                        "\"dimension=FE\". Default: Cosmic Horizons' four star systems at Ad Astra's own orbit value 32 (they have no",
                        "planet record, which would make them Ad Astra orbits; without one panels made 16). Empty list = Ad Astra's",
                        "values everywhere.")
                .defineList("solar_power_overrides", DEFAULT_SOLAR, o -> o instanceof String s && s.indexOf('=') > 0);
        GRAVITY_SPARES_FLYERS = b.comment("Cosmic Horizons' planet gravity (run every tick for every living entity) leaves flying mobs alone:",
                        "FlyingMob (ghasts, phantoms), FlyingAnimal (bees, parrots), anything steered by a FlyingMoveControl, NoGravity",
                        "armor stands and planet_gravity_spared_entities. Its low-gravity correction assumes vanilla gravity pulled the",
                        "mob down, so flyers rose without end on every low-gravity planet and lost the NoGravity their flight sets.",
                        "Everything else keeps Cosmic Horizons' gravity. False = Cosmic Horizons as shipped.")
                .define("planet_gravity_spares_flyers", true);
        GRAVITY_SPARED = b.comment("Further entity ids Cosmic Horizons' planet gravity leaves alone (e.g. a modded floater that steers itself",
                        "without FlyingMob or FlyingMoveControl), as \"namespace:path\". Needs planet_gravity_spares_flyers.")
                .defineList("planet_gravity_spared_entities", java.util.List.of(), o -> o instanceof String s && s.indexOf(':') > 0);
        GATE_GRAVITY_HOOKS = b.comment("Cosmic Horizons runs its planet-gravity code after every tick of every living entity, dropped item,",
                        "minecart, lit TNT, boat, arrow, fishing hook, thrown potion and experience bottle, in every dimension, on both",
                        "sides. Outside its gravity dimensions that code builds the dimension name, reads its world data twice and does",
                        "nothing (arrows and items are even saved to NBT first). Skip it there; the answer comes from Cosmic Horizons'",
                        "own gravity and friction data, cached per data object and dimension. False = Cosmic Horizons as shipped.")
                .define("gate_cosmic_gravity_hooks", true);
        ARROW_GROUND_FLAG = b.comment("Cosmic Horizons' arrow gravity hook saves the whole arrow (every attached capability included) to NBT",
                        "after every arrow tick, stuck arrows included, only to read its \"inGround\" flag. Read the flag itself (the",
                        "value that save writes) instead.")
                .define("cosmic_arrow_ground_flag", true);
        TICKER_SYNC_SKIP = b.comment("Cosmic Horizons resets two planet-menu timers of every player to 0 every tick and resends the player's",
                        "whole variable set to the client each time (40 packets a second per player), even when both are 0 already.",
                        "Skip that while the planet menu is closed and the timer is 0 (every other change of these variables still",
                        "syncs at once, as before).")
                .define("cosmic_ticker_sync_skip", true);
        // ---- 1.4.0 (Ad Astra sweep batch 2: W12, T3, T4, T5, L9)
        PLANET_WEATHER = b.comment("Weather that exists (server): every Cosmic Horizons world gets its own weather instead of sharing",
                        "the overworld's rain (which fell invisibly on Venus and Europa). Worlds listed in planet_weather_cycles",
                        "run their own storm cycle, saved with the world (bons_space_weather.dat in the world's dimension folder);",
                        "every other world of planet_weather_namespaces never rains. A storm is announced 10 s ahead on the",
                        "action bar. Storms are real rain/snow for the game: Ad Astra's acid rain hurts on Venus (its",
                        "#ad_astra:has_acid_rain biomes), snow settles on Glacio, fires go out. /weather run inside such a world",
                        "now sets its storm (vanilla ignored it there). False = Cosmic Horizons as shipped.")
                .define("planet_weather", true);
        PLANET_WEATHER_CYCLES = b.comment("Own storm cycles, \"dimension=kind,clearMin-clearMax,stormMin-stormMax\" in ticks (20 = 1 s). kind",
                        "storm = precipitation (what falls and how it looks comes from Cosmic Horizons' weather_data of that world:",
                        "Venus acid rain, Uranus and Neptune diamond rain, Glacio ice fall), dust = a dust storm with no",
                        "precipitation (fog and dust particles on the client), clear = never.")
                .defineList("planet_weather_cycles", DEFAULT_WEATHER, o -> o instanceof String s && s.indexOf('=') > 0);
        PLANET_WEATHER_NAMESPACES = b.comment("Dimension namespaces whose worlds stop sharing the overworld's weather; those not in",
                        "planet_weather_cycles stay clear. Empty = only the listed worlds change.")
                .defineList("planet_weather_namespaces", java.util.List.of("cosmos"), o -> o instanceof String s && !s.isBlank());
        PLANET_WEATHER_VISUALS = b.comment("Client: draw a world's storm with Cosmic Horizons' own weather_data (texture, fall speed, sounds;",
                        "drawn right after the weather pass, so it also shows next to weather mods such as Pretty Rain) and Mars dust",
                        "storms (fog + dust particles). Also draws Cosmic Horizons' own rain in one batch per texture (it issued one",
                        "draw call per column, up to 441 a frame, whenever it rained in the overworld and no weather mod replaced it)",
                        "and skips its textured-weather and weather-effects scans in Venus, Uranus, Neptune and Glacio, which ran",
                        "every frame/tick and could never draw or play (a constant 'false' in front of both). False = Cosmic",
                        "Horizons' client weather as shipped.")
                .define("planet_weather_visuals", true);
        // 2.4.0 (C3)
        GAS_GIANT_LIGHTNING = b.comment("Lightning in the gas giants' clouds (server): \"dimension=min-max\", ticks between two bolts each player",
                        "sees (three times as often during the world's own storm). Visual only: the flash and the thunder, no fire, no",
                        "damage, seen only by that player, 48 blocks away to the edge of the simulation distance. Empty = off.")
                .defineList("gas_giant_lightning", DEFAULT_GAS_LIGHTNING, o -> o instanceof String s && s.indexOf('=') > 0);
        GAS_GIANT_FOG = b.comment("Client: in the gas giants, the fog closes in and darkens towards the planet's deep colour below each cloud",
                        "deck (clear above the top deck, about 40 blocks under the lowest). Vanilla fog: a shader pack with its own fog",
                        "decides for itself.")
                .define("gas_giant_layered_fog", true);
        // 2.6.18 (space sweep 7, lane air)
        STORM_LIGHTNING = b.comment("Server: lightning inside a world's own storm, \"dimension=min-max[,sheet]\": ticks between two",
                        "bolts each player sees, only while that world's storm (planet_weather_cycles) blows at half strength or more.",
                        "Visual only and seen only by that player, as gas_giant_lightning. \"sheet\" = a silent flash inside the haze: no",
                        "bolt, no sound, nothing on the ground. A gas_giant_lightning row may end in \",storm\" and \",sheet\" too.",
                        "Default: violet forks in Venus' acid storm, sheet lightning in Mars' dust storm. Empty = off.")
                .defineList("storm_lightning", DEFAULT_STORM_LIGHTNING, o -> o instanceof String s && s.indexOf('=') > 0);
        VIOLET_BOLTS = b.comment("Client: lightning bolts on Venus are violet (Minecraft's bolt in another colour; with a shader pack the",
                        "pack may draw bolts its own way).")
                .define("venus_violet_lightning", true);
        SHEET_FLASHES = b.comment("Client: the sheet flashes of storm_lightning light up the haze: the fog colour pulses, the land flashes",
                        "for a moment as under a bolt, and without a shader pack a glow shows where the flash is. False = not shown.")
                .define("sheet_lightning_flashes", true);
        SKY_VEIL = b.comment("Client: inside the five gas giants, without a shader pack, a veil in the fog's colour goes over Cosmic",
                        "Horizons' starry sky: the stars thin out as you sink (as thick as the layered fog at the camera's height,",
                        "thicker towards the horizon) and below the horizon lies the planet's murk instead of the Milky Way. Does",
                        "nothing with a shader pack on (Bons Space Sky draws the giants' haze there) and nothing outside the giants.")
                .define("gas_giant_sky_veil", true);
        SKY_VEIL_STRENGTH = b.comment("How thick the veil is above the horizon: 1 = as thick as the layered fog at the camera's height (straight up",
                        "the stars keep 1 - the fog's deep-colour share of their light), 2 = twice as thick, 0 = no veil above the horizon.")
                .defineInRange("gas_giant_sky_veil_strength", 1.0, 0.0, 4.0);
        SKY_VEIL_BELOW = b.comment("How opaque the veil is below the horizon: 1 = no star shows below the horizon, 0 = as Cosmic Horizons draws it.")
                .defineInRange("gas_giant_sky_veil_below", 1.0, 0.0, 1.0);
        PLANET_SKY = b.comment("Client: without a shader pack every world with air has a real sky: Mars' butterscotch day and blue sunset,",
                        "Venus' closed orange overcast, Glacio's pale blue, Pluto's thin blue haze on black; the stars fade in at dusk,",
                        "far ground sinks into the sky. With a shader pack on this does nothing. False = Cosmic Horizons' flat sky.")
                .define("planet_sky", true);
        AIR_MOTES = b.comment("Client: the biomes' own motes: slow grey dust in the Moon's sunlight, nickel glitter on J-1900, ammonia",
                        "flakes on Jupiter, Saturn and J-1407b, ice crystals on Uranus and Neptune, marine snow in Europa's ocean and",
                        "vents, embers rising in Mars' lava tubes, dust in the rift chasms and salt motes over the brine sea. The",
                        "Particles setting applies (fewer at Decreased, none at Minimal). False = none of them appears.")
                .define("air_motes", true);
        LIGHTNING_BLOOMS = b.comment("Client: when a bolt lands in a gas giant, every spore colony block within 32 blocks of it flares and",
                        "sheds sparks for a second (at most 40 blocks, nearest first; fewer at Decreased particles, none at Minimal).")
                .define("lightning_blooms", true);
        SMALL_LIFE = b.comment("Client: small life drawn as particles, never entities: glow gnats circling the sporelings in Mars'",
                        "aeronos cathedral, ash mites skittering away from your boots on Venus, frost midges hovering over Glacio's",
                        "aurora bells, deck fleas hopping on the gas giants' cloud tops. At most 40 alive (20 at Decreased particles,",
                        "none at Minimal); never on Mars' surface, Pluto or the Moon.")
                .define("small_life", true);
        // 2.6.18 (space sweep 7, lane air_big): A17 dead worlds that still move, A18 weather with a front. Looks and
        // sounds only: no damage, no slowing, no block change, no entity; storms keep exactly their effects and timing.
        SQUALL_CYCLES = b.comment("Squalls (server): dry storms on gas giants, \"dimension=squall,clearMin-clearMax,squallMin-squallMax\" in",
                        "ticks, run by the same cycle as planet_weather_cycles (a world listed there keeps that row). A squall has no",
                        "precipitation and touches nothing: the fog thickens to the planet's deep colour on the client and that world's",
                        "gas_giant_lightning row strikes three times as often while it blows at half strength or more. Empty = none.")
                .defineList("planet_squall_cycles", DEFAULT_SQUALLS, o -> o instanceof String s && s.indexOf('=') > 0);
        SKY_EVENTS = b.comment("Sky events (server): \"dimension=shower,gapMin-gapMax,lengthMin-lengthMax[,impactChance]\" = meteor",
                        "showers (now and then one comes in low: a flash, a thump and a plume near a player, visual and sound only, nothing on",
                        "the ground) and \"dimension=quake,gapMin-gapMax,lengthMin-lengthMax\" = quakes felt by everyone in that world (a",
                        "thump, the view trembles, dust pours off the nearest slopes; the shake follows Bons Shake Dial). Ticks; counted",
                        "down with doWeatherCycle, saved with the world. Pluto is refused. Empty = none.")
                .defineList("planet_sky_events", DEFAULT_SKY_EVENTS, o -> o instanceof String s && s.indexOf('=') > 0);
        STORM_BIOME_LIGHTNING = b.comment("Server: in the gas giants' belts and great storms (the biome tag",
                        "bons_space_program:storm_lightning) each player's gas_giant_lightning row strikes three times as often. With a",
                        "squall as well it stays three times. Visual only, as gas_giant_lightning.")
                .define("storm_biome_lightning", true);
        STORM_FRONTS = b.comment("Client: a storm arrives as a front: a wall of haze in the storm's colour comes in from upwind over the last",
                        "minute before it (Mars' dust, Venus' acid, Glacio's ice, Uranus' and Neptune's diamond rain), and the fog thickens",
                        "as it reaches you. False = storms start as before.")
                .define("storm_fronts", true);
        STORM_VOICES = b.comment("Client: storms get a voice: the dust storm howls and its howl rises as the front comes in, ice grains",
                        "hiss sideways over Glacio's snow, diamond rain rings on the decks, acid hisses and steams where it lands. Vanilla",
                        "sounds with pitch and volume (Weather volume slider).")
                .define("storm_voices", true);
        STORM_AFTERMATH = b.comment("Client: after a dust storm a pale haze and settling dust fade over a few minutes; after an acid storm",
                        "the rocks steam.")
                .define("storm_aftermath", true);
        SQUALL_VISUALS = b.comment("Client: a squall on Jupiter, Saturn or J-1407b: a dark front closes in, the fog thickens to the",
                        "planet's deep colour, the wind roars and grains of cloud stream past; then it passes.")
                .define("squall_visuals", true);
        HEIGHT_WIND = b.comment("Client: on the five gas giants the wind rises in pitch as you climb and booms in the gaps between the",
                        "decks; Mars' canyons funnel it into a howl. Vanilla wind sounds (Ambient volume slider).")
                .define("height_wind", true);
        DUST_DEVILS = b.comment("Client: dust devils wander Mars' surface: pale twisting columns 15 to 30 blocks tall, more of them in the",
                        "minutes before a dust storm, a soft roar as one passes. The same ones for every player (from the game time and the",
                        "place). Never in the Hollows.")
                .define("dust_devils", true);
        METEOR_SHOWERS = b.comment("Client: the meteor showers of planet_sky_events: streaks across the airless sky, and the rare low impact",
                        "(a white flash, a thump seconds later, a plume on the horizon). Nothing reaches the ground.")
                .define("meteor_showers", true);
        QUAKE_EFFECTS = b.comment("Client: a quake's thump and the dust and pebbles that pour off the nearest rims and slopes.")
                .define("quake_effects", true);
        CAMERA_SHAKE = b.comment("Client: quakes and near impacts tremble the view through Aquamirae's camera shake, scaled by Bons Shake",
                        "Dial's shake_percent (0 there = no shake) and by the Distortion Effects slider. Without both mods installed there",
                        "is no shake at all. False = never.")
                .define("planet_camera_shake", true);
        CHARGED_DUST = b.comment("Client: on the Moon near sunrise and sunset the regolith glitters and hops, sparks jump at your boots and a",
                        "low glow hugs the horizon.")
                .define("charged_dust", true);
        LAVA_SEA_BREATH = b.comment("Client: Mercury's lava breathes: fountains of spatter, dark crust plates drifting and cracking bright, booms",
                        "far off.")
                .define("lava_sea_breath", true);
        FUMAROLES = b.comment("Client: fumaroles sigh steam on a rhythm on Mercury's terraces and from the magma-tipped chimneys of Mars'",
                        "vent gardens.")
                .define("fumaroles", true);
        DAWN_VAPOUR = b.comment("Client: for about a minute and a half after sunrise thin vapour lifts off sunlit ground on Mars, the Moon",
                        "and Europa's ice (the frost tint itself belongs to the shader pack).")
                .define("dawn_vapour", true);
        SPORE_FALL = b.comment("Client: once a day, at dusk, Mars' aeronos cathedral exhales: for two minutes spores fall like slow glowing",
                        "rain and the bulbs pulse. Nothing grows from it.")
                .define("spore_fall", true);
        EUROPA_PLUME_FOUNTAIN = b.comment("Client: a fountain at the foot of Europa's plumes: ice grains thrown up and",
                        "falling back, and white vapour rising from the water where the plume's columns stand (particles only).")
                .define("europa_plume_fountain", true);
        GLACIO_SPRING_STEAM = b.comment("Client: a slow white plume of steam over Glacio's warm springs, drifting",
                        "with the wind (particles only).")
                .define("glacio_spring_steam", true);
        MARS_BASIN_HAZE = b.comment("Client: a deeper, bluer dust haze on the basin's floor (y -80 to -68),",
                        "fading towards the rim (the fog closes in and cools in colour).")
                .define("mars_basin_haze", true);
        MEKANISM_GAS = b.comment("T5: Ad Astra's oxygen loader and oxygen distributor accept Mekanism oxygen gas straight from pressurized",
                        "tubes (1 mB of gas = 1 mB of Mekanism liquid oxygen into the machine's input tank, the same fluid the",
                        "rotary condensentrator route already delivers). Applies to machines loaded after the change.")
                .define("mekanism_gas_into_ad_astra", true);
        SPACE_FAUNA = b.comment("Star-system fauna: in space_fauna_dimensions, space creatures appear around each player at the",
                        "player's own altitude (natural spawning only works on the invisible floor 500 blocks down there):",
                        "Orbit Shoals, Rain Bladders and the occasional Crescent Gullet. They",
                        "spawn 24-64 blocks away, never inside a ship, and the ones this spawned vanish more than",
                        "space_fauna_despawn_distance blocks from every player unless named, tamed, saddled, leashed or bucketed.")
                .define("space_fauna", false);   // 2.3.0, the owner (space sweep 3): "There is no life in space"
        SPACE_FAUNA_DIMENSIONS = b.comment("Dimensions of the star-system fauna spawner.")
                .defineList("space_fauna_dimensions", STAR_SYSTEMS, o -> o instanceof String s && s.indexOf(':') > 0);
        SPACE_FAUNA_SPECIES = b.comment("\"entity,cap,groupMin,groupMax,chancePercent\": per player and spawn round, if fewer than cap of that",
                        "entity are within 64 blocks, a group appears with chancePercent.")
                .defineList("space_fauna_species", DEFAULT_FAUNA, o -> o instanceof String s && s.split(",").length == 5);
        SPACE_FAUNA_INTERVAL = b.comment("Ticks between spawn rounds of the star-system fauna spawner.")
                .defineInRange("space_fauna_interval_ticks", 200, 20, 24000);
        SPACE_FAUNA_DESPAWN = b.comment("Distance (blocks) from every player beyond which the spawner's own creatures vanish.")
                .defineInRange("space_fauna_despawn_distance", 128, 64, 512);
        LUNARIAN_MAP = b.comment("S5: Lunarian cartographers sell a map to the nearest Moon dungeon at level 2 (vanilla's treasure-map trade,",
                        "as the ocean monument map: 13 emeralds + compass) to the structure tag bons_space_program:map/moon_dungeon.",
                        "With Supplementaries (a named Cartographer's Quill, no search at trade time) or Async Locator (the search",
                        "runs off the server thread) it is vanilla's own listing; without both, the search when the offer is made",
                        "covers 16 instead of 100 search rings on the server thread, and a cartographer with no unexplored dungeon in",
                        "reach offers nothing in that slot. Only Lunarians reaching level 2 afterwards get it. Read at start-up.")
                .define("lunarian_cartographer_map", true);
        // ---- 1.4.0 fauna wave (sweep L7, L11, L12; Planet Life 1.2.0 holds the data side)
        WILDFIRE_RULES = b.comment("L7: Friends & Foes' Wildfire spawns on the ground (it had no placement rule and appeared in mid-air, over",
                        "Venus' acid sea), and a natural Wildfire is an elite: only in wildfire_natural_dimensions, at most one per",
                        "wildfire_natural_cooldown_ticks in a world, never within wildfire_natural_spacing_blocks of another",
                        "Wildfire. Wildfires from structures, spawners and commands are not limited. The ground rule is set at",
                        "start-up; the elite limits follow this switch at once.")
                .define("wildfire_spawn_rules", true);
        WILDFIRE_DIMENSIONS = b.comment("Worlds where a Wildfire may spawn naturally (Planet Life puts it on Venus).")
                .defineList("wildfire_natural_dimensions", java.util.List.of("cosmos:venuslands"), o -> o instanceof String s && s.indexOf(':') > 0);
        WILDFIRE_COOLDOWN = b.comment("Game ticks after a natural Wildfire before the next one may spawn in the same world (6000 = 5 min).")
                .defineInRange("wildfire_natural_cooldown_ticks", 6000, 0, 240000);
        WILDFIRE_SPACING = b.comment("No natural Wildfire spawns within this many blocks of a living Wildfire.")
                .defineInRange("wildfire_natural_spacing_blocks", 96, 0, 512);
        SUIT_GOLD = b.comment("L11: armor in the item tag #bons_space_program:piglin_neutral_armor (Ad Astra's",
                        "netherite space suit) counts as gold armor for piglins and pygros (one piece is enough, as with gold).",
                        "Pygro brutes ignore gold, as piglin brutes do.")
                .define("space_suit_counts_as_gold", true);
        LUNARIAN_CURE = b.comment("L12: a corrupted Lunarian under Weakness is cured like a zombie villager: feed it a golden apple, it",
                        "shakes for 3 to 5 minutes (Strength, never despawns) and becomes a Lunarian that gives its healer the",
                        "zombie-villager cure discount.")
                .define("lunarian_cure", true);
        LUNARIAN_PAD_TRADER = b.comment("L12: Ad Astra's Lunarian wandering trader comes to launch pads: when the player its daily try picks",
                        "stands within 48 blocks of an Ad Astra launch pad, its extra 1-in-10 roll is skipped and it heads for the",
                        "pad (25-75 % a day instead of 2.5-7.5 %). Launch pads become points of interest for this (a pad placed",
                        "earlier counts once re-placed, or at once in chunk sections without other points of interest).")
                .define("lunarian_trader_at_launch_pads", true);
        LUNARIAN_TRADES = b.comment("L12: new Lunarian trades (Cosmic Horizons suit parts and Ad Astra oxygen gear for sale; planet stones",
                        "and nickel bought), from lunarian_trades.json in this jar. Only Lunarians reaching a level afterwards get",
                        "them. Read at start-up.")
                .define("lunarian_new_trades", true);
        PHANTOM_DAY_RULE = b.comment("Phantoms never spawn naturally by day in Cosmic Horizons' worlds (they burn in daylight; on the gas",
                        "giants they spawned in the cloud decks' shade and burned as soon as they flew out): night only, like",
                        "the overworld's phantoms. Spawners as before. The gas giants have phantoms.")
                .define("phantom_day_rule", true);
        LIGHT_PREFILTER = b.comment("Spawner waste fix: for spawn_light_prefilter_entities the natural spawner tests the mob's own light",
                        "rule (the walk-target value Minecraft checks right after building the mob) before building it, so",
                        "rams are no longer built and thrown away by the thousand at night on Glacio, nor blazes by day on",
                        "Venus and Mercury, nor Fowl Play penguins at night on snow. The same mobs spawn in the same places;",
                        "only the doomed ones are never built.")
                .define("spawn_light_prefilter", true);
        LIGHT_PREFILTER_ENTITIES = b.comment("\"entity=rule\": animal = an animal's walk target (grass block, or bright enough), monster = a",
                        "monster's (dark enough). Only for mobs that keep that rule unchanged (checked for these three).")
                .defineList("spawn_light_prefilter_entities", DEFAULT_PREFILTER,
                        o -> o instanceof String s && (s.endsWith("=animal") || s.endsWith("=monster")) && s.indexOf(':') > 0);
        // ---- 2.1.0
        ACID_SHIP_SHELTER = b.comment("HULL: a Valkyrien Skies ship's roof shelters from Ad Astra's acid rain (Venus storms): no acid damage",
                        "while a ship block that stops rain is above the head. Ship blocks live in the shipyard, where Minecraft's",
                        "rain check never looks, so a closed cabin used to give no shelter. False = Ad Astra as shipped.")
                .define("acid_rain_ship_shelter", true);
        // ---- 2.6.2
        MOON_SURFACE_LIFELESS = b.comment("No life on the Moon's surface itself. On Cosmic Horizons' Moon",
                        "(cosmos:earth_moon) no mob spawns naturally or with new chunks where it can see the sky; caves and",
                        "dungeons keep their monsters. Spawners, eggs and commands as before. False = the Moon as before 2.6.2.")
                .define("moon_surface_lifeless", true);
        // ---- 2.6.6
        DH_LOD_GLOW_MIN_LIGHT = b.comment("Client: Distant Horizons draws a block as glowing (Complementary gives it full emission) when the block",
                        "gives off any light. Blocks below this light level are drawn as ground instead: light level 1 lights",
                        "nothing, not even the next block, yet Cosmic Horizons gives it to the Moon's regolith, whose distant",
                        "terrain glowed white. 0 or 1 = Distant Horizons' own rule. Takes effect at the next game start.")
                .defineInRange("dh_lod_glow_min_light", 2, 0, 15);
        OCULUS_PATCH_CACHE = b.comment("Client (2.6.7): Oculus 1.8.0 keeps the shader programs it has patched in a cache but never finds them",
                        "in it (each entry is stored under a key its patch has just changed), so every world change patched the",
                        "whole shader pack again: most of the seconds a world change waits on a shader pack. On: the entries are",
                        "stored under the key they are looked up with. Off: Oculus as it is. Only for Oculus 1.8.0.")
                .define("oculus_shader_patch_cache", true);
        STALL_SAMPLER_MS = b.comment("Server (2.6.8): a server tick that runs longer than this many milliseconds is sampled (the server thread's",
                        "stack every 100 ms) and logged once with its three most common stacks, so a freeze names its cause. 0 = off.")
                .defineInRange("stall_sampler_ms", 2000, 0, 600000);
        // ---- 2.6.14 (the owner 2026-11-19, the photo survey's list: "3. fix it")
        DH_LOD_HIDDEN_BLOCKS = b.comment("Client (2.6.14): blocks Distant Horizons leaves out of its far terrain as if they were air, added to its",
                        "own ignoredRenderBlockCsv list while it builds that list (nothing is written to its config). Default:",
                        "everything the five gas giants are made of (Cosmic Horizons' nine gas blocks and its core block, this mod's",
                        "cloud and deep cloud layers; 2.6.18: the deep's glow blocks and the diamond dust). Far away Distant",
                        "Horizons merges each column's floating layers into one, so",
                        "the gas decks, the one-block cloud sheets and the core far below became walls and towers on the horizon;",
                        "without them the giants' far terrain is empty and the view ends in haze at the render distance (with the",
                        "Bons Space Sky shader). Empty = Distant Horizons' own list. Takes effect when Distant Horizons builds the",
                        "list (game start, or a change of its own settings).")
                .defineList("dh_lod_hidden_blocks", DEFAULT_DH_HIDDEN, o -> o instanceof String s && s.indexOf(':') > 0);
        DH_LOD_PLANT_GLOW = b.comment("Client (2.6.14): this mod's small glowing plants (glowing ground covers, crystals, buds; not full",
                        "blocks) glow in Distant Horizons' far terrain. Distant Horizons gives a glowing block that is smaller than a",
                        "block to the whole ground cell under it, so a scatter of them on Europa or Glacio became a glowing carpet",
                        "beyond the render distance. False = they are drawn as plain ground there (they still glow near you).",
                        "Torches, lamps and other mods' blocks are not affected. Takes effect at the next game start.")
                .define("dh_lod_plant_glow", false);
    }

    /**
     * The [compat] section of the SERVER config (per world, sent to every client at login): the switches both sides use.
     * Moved from the common config in 2.1.0 (COMPAT-08); tools/migrate_configs.py carries their old values over.
     */
    public static void defineServer(ForgeConfigSpec.Builder b) {
        LANDER_AUTO_BRAKE = b.comment("Ad Astra landers brake by themselves when the ground comes within their stopping distance (the space",
                        "bar still brakes earlier), and the server only lets a lander crash when it really hit the ground fast.",
                        "The rider's client moves the lander, so it uses the server's value too.")
                .define("lander_auto_brake", true);
        GRAVITY_BUBBLES = b.comment("Absolute gravity bubbles: inside an Ad Astra gravity normalizer's bubble Cosmic Horizons' planet gravity",
                        "steps aside, so the normalizer's setting is the real gravity (1.0 on the Moon = Earth gravity; in zero",
                        "gravity the bubble also gives back normal falling). Giselle's gravity normalizing gear (boots enchantment,",
                        "MekaSuit/PneumaticCraft/Tinkers upgrades) gives players Earth gravity on Cosmic Horizons' planets; it",
                        "leaves zero-gravity space alone (no 500-block falls). The player's own client is told when it is",
                        "inside, so its movement matches. False = normalizers only add to Cosmic Horizons' gravity (as shipped).")
                .define("gravity_bubbles_absolute", true);
        SHIP_GRAVITY = b.comment("Artificial gravity on Valkyrien Skies ships: a gravity normalizer in a sealed ship cabin covers the",
                        "people inside it (its bubble lives in ship coordinates; their positions are mapped onto the ship), so with",
                        "gravity_bubbles_absolute a cabin in space has real gravity. Down stays world-down on a tilted ship.")
                .define("ship_gravity_bubbles", true);
    }

    private CompatConfig() {
    }

    public static boolean quiet() {
        return get(QUIET, true);
    }

    public static boolean scopeFarPlane() {
        return get(FAR_PLANE, true);
    }

    public static boolean gateCosmicScans() {
        return get(GATE_SCANS, true);
    }

    public static java.util.Set<String> removedDimensionNamespaces() {
        java.util.List<? extends String> list = get(REMOVED_DIMENSIONS, java.util.List.of());
        return java.util.Set.copyOf(list);
    }

    public static boolean acidOnlyOnVenus() {
        return get(ACID_VENUS_ONLY, true);
    }

    public static boolean guardCoordinateWarp() {
        return get(WARP_GUARD, true);
    }

    public static boolean rocketDropsItem() {
        return get(ROCKET_DROP, true);
    }

    public static boolean skipRenderCopies() {
        return get(SKIP_RENDER_COPIES, true);
    }

    public static java.util.Set<String> dhNoDistantGeneration() {
        return java.util.Set.copyOf(get(DH_NO_GENERATION, java.util.List.of("cosmos:solar_system", "cosmos:alpha_system",
                "cosmos:b_1400_centauri", "cosmos:gaia_bh_1")));
    }

    public static boolean skipEntitySave() {
        return get(SKIP_ENTITY_SAVE, true);
    }

    public static boolean rocketRoutes() {
        return get(ROCKET_ROUTES, true);
    }

    public static boolean crewsToOtherPlanets() {
        return get(CREW_ROUTES, false);
    }

    public static boolean dryLanding() {
        return get(DRY_LANDING, true);
    }

    public static int dryLandingRadius() {
        return get(DRY_RADIUS, 512);
    }

    /** 2.6.7: empty by default (the owner 2026-10-30: Distant Horizons must not switch itself off; live configs since 22:02). */
    public static java.util.Set<String> dhNoRendering() {
        return java.util.Set.copyOf(get(DH_NO_RENDERING, java.util.List.of()));
    }

    public static boolean landerAutoBrake() {
        return get(LANDER_AUTO_BRAKE, true);
    }

    public static boolean landerCrashKeepsCargo() {
        return get(LANDER_KEEPS_CARGO, true);
    }

    public static boolean sulfurDrainByDistance() {
        return get(SULFUR_DRAIN, true);
    }

    public static boolean adAstraMobsDespawn() {
        return get(MOBS_DESPAWN, true);
    }

    public static boolean distributorRebuildOnLoad() {
        return get(DISTRIBUTOR_REBUILD, true);
    }

    public static boolean distributorFixedOxygenUse() {
        return get(DISTRIBUTOR_FIXED_USE, true);
    }

    public static boolean starCrawlerPounce() {
        return get(STAR_CRAWLER_POUNCE, true);
    }

    public static boolean planetMobVariants() {
        return get(PLANET_VARIANTS, true);
    }

    public static boolean structureBossBars() {
        return get(BOSS_BARS, true);
    }

    public static boolean adAstraFastPaths() {
        return get(FAST_PATHS, true);
    }

    public static boolean adAstraSyncOnChange() {
        return get(SYNC_ON_CHANGE, true);
    }

    public static boolean adAstraJoinGravityFix() {
        return get(JOIN_GRAVITY_FIX, true);
    }

    public static java.util.List<? extends String> solarPowerOverrides() {
        return get(SOLAR_OVERRIDES, DEFAULT_SOLAR);
    }

    public static boolean planetGravitySparesFlyers() {
        return get(GRAVITY_SPARES_FLYERS, true);
    }

    /** Asked for every living entity every tick: the set is rebuilt only when the config list object changes. */
    public static java.util.Set<String> planetGravitySparedEntities() {
        java.util.List<? extends String> list = get(GRAVITY_SPARED, java.util.List.of());
        if (list != sparedSource) {
            spared = java.util.Set.copyOf(list);
            sparedSource = list;
        }
        return spared;
    }

    public static boolean gateCosmicGravityHooks() {
        return get(GATE_GRAVITY_HOOKS, true);
    }

    public static boolean cosmicArrowGroundFlag() {
        return get(ARROW_GROUND_FLAG, true);
    }

    public static boolean cosmicTickerSyncSkip() {
        return get(TICKER_SYNC_SKIP, true);
    }

    public static boolean planetWeather() {
        return get(PLANET_WEATHER, true);
    }

    public static java.util.List<? extends String> gasGiantLightning() {
        return get(GAS_GIANT_LIGHTNING, DEFAULT_GAS_LIGHTNING);
    }

    public static boolean gasGiantFog() {
        return get(GAS_GIANT_FOG, true);
    }

    /** 2.6.18 (VE5 / MA7): rows of lightning that strikes only inside a world's own storm (GasGiantSkies). */
    public static java.util.List<? extends String> stormLightning() {
        return get(STORM_LIGHTNING, DEFAULT_STORM_LIGHTNING);
    }

    public static boolean venusVioletLightning() {
        return get(VIOLET_BOLTS, true);
    }

    public static boolean sheetLightningFlashes() {
        return get(SHEET_FLASHES, true);
    }

    /** 2.6.18 (JU8): the veil over Cosmic Horizons' sky inside the gas giants (client/GasGiantVeil). */
    public static boolean gasGiantSkyVeil() {
        return get(SKY_VEIL, true);
    }

    public static double gasGiantSkyVeilStrength() {
        return get(SKY_VEIL_STRENGTH, 1.0);
    }

    public static double gasGiantSkyVeilBelow() {
        return get(SKY_VEIL_BELOW, 1.0);
    }

    /** 2.8.10 (B3): the sky of every world with air, without a shader pack (client/PlanetSky). */
    public static boolean planetSky() {
        return get(PLANET_SKY, true);
    }

    /** 2.6.18 (X11): the biomes' motes (client/AirParticle). */
    public static boolean airMotes() {
        return get(AIR_MOTES, true);
    }

    /** 2.6.18 (JU6): spore colonies flare where a bolt lands (client/LightningBlooms). */
    public static boolean lightningBlooms() {
        return get(LIGHTNING_BLOOMS, true);
    }

    /** 2.6.18 (X13): gnats, mites, midges and fleas as particles (client/SmallLife). */
    public static boolean smallLife() {
        return get(SMALL_LIFE, true);
    }

    // ---- 2.6.18 (space sweep 7, lane air_big)
    /** A18 b: the gas giants' squall cycles (PlanetWeather, kind squall). */
    public static java.util.List<? extends String> planetSquallCycles() {
        return get(SQUALL_CYCLES, DEFAULT_SQUALLS);
    }

    /** A17 c / d: meteor showers and quakes per world (PlanetWeather.events). */
    public static java.util.List<? extends String> planetSkyEvents() {
        return get(SKY_EVENTS, DEFAULT_SKY_EVENTS);
    }

    /** A9 / A18 b: x3 lightning in the giants' belts and great storms (GasGiantSkies). */
    public static boolean stormBiomeLightning() {
        return get(STORM_BIOME_LIGHTNING, true);
    }

    public static boolean stormFronts() {
        return get(STORM_FRONTS, true);
    }

    public static boolean stormVoices() {
        return get(STORM_VOICES, true);
    }

    public static boolean stormAftermath() {
        return get(STORM_AFTERMATH, true);
    }

    public static boolean squallVisuals() {
        return get(SQUALL_VISUALS, true);
    }

    public static boolean heightWind() {
        return get(HEIGHT_WIND, true);
    }

    public static boolean dustDevils() {
        return get(DUST_DEVILS, true);
    }

    public static boolean meteorShowers() {
        return get(METEOR_SHOWERS, true);
    }

    public static boolean quakeEffects() {
        return get(QUAKE_EFFECTS, true);
    }

    public static boolean planetCameraShake() {
        return get(CAMERA_SHAKE, true);
    }

    public static boolean chargedDust() {
        return get(CHARGED_DUST, true);
    }

    public static boolean lavaSeaBreath() {
        return get(LAVA_SEA_BREATH, true);
    }

    public static boolean fumaroles() {
        return get(FUMAROLES, true);
    }

    public static boolean dawnVapour() {
        return get(DAWN_VAPOUR, true);
    }

    public static boolean sporeFall() {
        return get(SPORE_FALL, true);
    }

    public static boolean europaPlumeFountain() {
        return get(EUROPA_PLUME_FOUNTAIN, true);
    }

    public static boolean glacioSpringSteam() {
        return get(GLACIO_SPRING_STEAM, true);
    }

    public static boolean marsBasinHaze() {
        return get(MARS_BASIN_HAZE, true);
    }

    public static java.util.List<? extends String> planetWeatherCycles() {
        return get(PLANET_WEATHER_CYCLES, DEFAULT_WEATHER);
    }

    public static java.util.List<? extends String> planetWeatherNamespaces() {
        return get(PLANET_WEATHER_NAMESPACES, java.util.List.of("cosmos"));
    }

    public static boolean planetWeatherVisuals() {
        return get(PLANET_WEATHER_VISUALS, true);
    }

    public static boolean gravityBubbles() {
        return get(GRAVITY_BUBBLES, true);
    }

    public static boolean shipGravityBubbles() {
        return get(SHIP_GRAVITY, true);
    }

    public static boolean mekanismGasIntoAdAstra() {
        return get(MEKANISM_GAS, true);
    }

    public static boolean spaceFauna() {
        return get(SPACE_FAUNA, true);
    }

    public static java.util.List<? extends String> spaceFaunaDimensions() {
        return get(SPACE_FAUNA_DIMENSIONS, STAR_SYSTEMS);
    }

    public static java.util.List<? extends String> spaceFaunaSpecies() {
        return get(SPACE_FAUNA_SPECIES, DEFAULT_FAUNA);
    }

    public static int spaceFaunaInterval() {
        return get(SPACE_FAUNA_INTERVAL, 200);
    }

    public static int spaceFaunaDespawnDistance() {
        return get(SPACE_FAUNA_DESPAWN, 128);
    }

    public static boolean lunarianCartographerMap() {
        return get(LUNARIAN_MAP, true);
    }

    public static boolean wildfireSpawnRules() {
        return get(WILDFIRE_RULES, true);
    }

    public static java.util.List<? extends String> wildfireNaturalDimensions() {
        return get(WILDFIRE_DIMENSIONS, java.util.List.of("cosmos:venuslands"));
    }

    public static int wildfireNaturalCooldown() {
        return get(WILDFIRE_COOLDOWN, 6000);
    }

    public static int wildfireNaturalSpacing() {
        return get(WILDFIRE_SPACING, 96);
    }

    public static boolean spaceSuitCountsAsGold() {
        return get(SUIT_GOLD, true);
    }

    public static boolean lunarianCure() {
        return get(LUNARIAN_CURE, true);
    }

    public static boolean lunarianTraderAtLaunchPads() {
        return get(LUNARIAN_PAD_TRADER, true);
    }

    public static boolean lunarianNewTrades() {
        return get(LUNARIAN_TRADES, true);
    }

    public static boolean phantomDayRule() {
        return get(PHANTOM_DAY_RULE, true);
    }

    public static boolean spawnLightPrefilter() {
        return get(LIGHT_PREFILTER, true);
    }

    public static java.util.List<? extends String> spawnLightPrefilterEntities() {
        return get(LIGHT_PREFILTER_ENTITIES, DEFAULT_PREFILTER);
    }

    public static boolean moonSurfaceLifeless() {
        return get(MOON_SURFACE_LIFELESS, true);
    }

    public static int dhLodGlowMinLight() {
        return get(DH_LOD_GLOW_MIN_LIGHT, 2);
    }

    public static boolean oculusShaderPatchCache() {
        return get(OCULUS_PATCH_CACHE, true);
    }

    /** 2.6.8 (space sweep 5 P1): the stall sampler's threshold (StallSampler); 0 = off. */
    public static int stallSamplerMs() {
        return get(STALL_SAMPLER_MS, 2000);
    }

    /** 2.6.14: block ids Distant Horizons leaves out of its far terrain (DhGasHideMixin). */
    public static java.util.List<String> dhLodHiddenBlocks() {
        return java.util.List.copyOf(get(DH_LOD_HIDDEN_BLOCKS, DEFAULT_DH_HIDDEN));
    }

    /** 2.6.14: this mod's small glowing plants keep Distant Horizons' glowing material (DhLodMaterials). */
    public static boolean dhLodPlantGlow() {
        return get(DH_LOD_PLANT_GLOW, false);
    }

    public static boolean acidRainShipShelter() {
        return get(ACID_SHIP_SHELTER, true);
    }

    private static <T> T get(ForgeConfigSpec.ConfigValue<T> value, T fallback) {
        if (value == null) {
            return fallback;   // a spec that was never built (a key of the server spec before the lead's wiring, rigs)
        }
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return fallback;
        }
    }
}
