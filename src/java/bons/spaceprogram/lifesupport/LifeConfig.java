package bons.spaceprogram.lifesupport;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/** [life_support] section of the common config (each side reads its own copy; client and server ship the same file). */
public final class LifeConfig {
    private static ForgeConfigSpec.BooleanValue ATMOSPHERES_ON;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> ATMOSPHERES;
    private static ForgeConfigSpec.BooleanValue SUIT_TANKS;
    private static ForgeConfigSpec.IntValue STEEL_TANK;
    private static ForgeConfigSpec.IntValue TITANIUM_TANK;
    private static ForgeConfigSpec.IntValue NICKEL_TANK;
    private static ForgeConfigSpec.BooleanValue AD_SUITS_FLY;
    private static ForgeConfigSpec.BooleanValue SHIP_BUBBLES;
    private static ForgeConfigSpec.BooleanValue CARRY_AIR;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> WARM_DIMS;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> WARM_CURVE;
    private static ForgeConfigSpec.IntValue WARM_FALLBACK_SURFACE;
    private static ForgeConfigSpec.IntValue VENT_BELOW_Y;
    private static ForgeConfigSpec.DoubleValue VENT_PER_BLOCK;
    private static ForgeConfigSpec.IntValue WARM_CAP;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> BREATHABLE_BIOMES;
    private static ForgeConfigSpec.IntValue GRACE_SECONDS;
    private static ForgeConfigSpec.IntValue SHIELD_SECONDS;
    private static ForgeConfigSpec.BooleanValue SUIT_WARNING;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> LIQUID_OCEANS;
    private static ForgeConfigSpec.BooleanValue SUIT_HUD;
    private static ForgeConfigSpec.BooleanValue CABIN_HUD;
    private static ForgeConfigSpec.IntValue ROOM_BLOCKS;
    private static ForgeConfigSpec.IntValue ROOM_ROUND;
    private static ForgeConfigSpec.IntValue ROOM_PER_OXYGEN;
    private static ForgeConfigSpec.IntValue ROOM_PER_POWER;
    private static ForgeConfigSpec.IntValue GAUGE_X;
    private static ForgeConfigSpec.IntValue GAUGE_Y;
    private static ForgeConfigSpec.DoubleValue GAUGE_SCALE;
    private static volatile java.util.Set<ResourceKey<Level>> liquidOceans = java.util.Set.of(
            ResourceKey.m_135785_(net.minecraft.core.registries.Registries.f_256858_, new ResourceLocation("cosmos", "europa_lands")));
    private static volatile java.util.Set<ResourceKey<Level>> warmDims = java.util.Set.of();
    private static volatile List<double[]> warmCurve = List.of();
    private static volatile java.util.Set<ResourceKey<net.minecraft.world.level.biome.Biome>> breathable = java.util.Set.of();

    /** Ad Astra's own values for the bodies it also has (moon, mars, venus, mercury, glacio, its orbits for space);
     *  measured or estimated real surface temperatures for the others. Ad Astra: below -50 C freezes, above 70 C burns. */
    public static final List<String> DEFAULT_ATMOSPHERES = List.of(
            "cosmos:solar_system=none,-270", "cosmos:alpha_system=none,-270", "cosmos:b_1400_centauri=none,-270",
            "cosmos:gaia_bh_1=none,-270", "cosmos:earth_moon=none,-173", "cosmos:marslands=none,-65",
            "cosmos:venuslands=none,464", "cosmos:mercury_wasteland=none,167", "cosmos:glacio_lands=breathable,-20",
            "cosmos:europa_lands=none,-160", "cosmos:plutowastelands=none,-230", "cosmos:jupiterlands=none,-145",
            "cosmos:saturn_lands=none,-178", "cosmos:uranus_lands=none,-195", "cosmos:neptune_lands=none,-200",
            "cosmos:j_1900=none,40", "cosmos:j_1407blands=none,-110",
            // 2.6.18 (space sweep 7 A19): Dark Earth, the breathable world under Gaia BH-1's disc
            "bons_space_program:dark_earth=breathable,21");

    public record Atmosphere(boolean oxygen, short temperature) {
    }

    private static volatile Map<ResourceLocation, Atmosphere> table = Map.of();

    /** 2.21.0: what the settings file says about a setting: without Ad Astra, and as always with it. */
    private static String[] says(String[] without, String... with) {
        return Air.AD_ASTRA ? with : without;
    }

    public static void define(ForgeConfigSpec.Builder b) {
        b.push("atmosphere");
        ATMOSPHERES_ON = b.comment(says(new String[] {
                        "The worlds in the list below have no air, or are too cold or too hot. Every world that is not in it has air, at 15 C.",
                        "Living things take 2 damage a second without air unless they wear a space suit with oxygen or stand in a room that",
                        "an Oxygen Distributor keeps full of air; below -50 C they freeze and above 70 C they burn without suits made for it.",
                        "Blocks stay as they are: torches burn, plants live, water neither freezes nor boils off (Ad Astra, when it is",
                        "installed, has rules for blocks in airless worlds as well)."}, "Ad Astra's oxygen and temperature rules apply in the dimensions below (it treats every dimension without an",
                        "Ad Astra planet as breathable at 15 C). Living things take 2 damage a second without air unless they wear a",
                        "space suit with oxygen or stand in an oxygen distributor's bubble; below -50 C they freeze and above 70 C they",
                        "burn without suits made for it. Blocks in airless dimensions react as on Ad Astra's planets: water freezes",
                        "below -20 C and boils off above 70 C (waterlogged blocks dry out); between the two, plants, leaves, torches,",
                        "lanterns and fire are destroyed, campfires and candles go out and grass turns to dirt."))
                .define("enabled", true);
        ATMOSPHERES = b.comment("dimension=air,temperature: air is 'none' or 'breathable', temperature in degrees Celsius.")
                .defineList("atmospheres", DEFAULT_ATMOSPHERES, o -> o instanceof String s && parse(s) != null);
        // ---- 2.1.0
        GRACE_SECONDS = b.comment("Seconds after a player logs in or respawns in a Cosmic Horizons world (or one of the atmospheres above)",
                        "without air or temperature damage: time to put a suit on or reach a bubble. 0 = off.")
                .defineInRange("respawn_grace_seconds", 10, 0, 600);
        LIQUID_OCEANS = b.comment("Airless dimensions whose water never freezes from the cold (Europa's ocean under its ice shell). Ad Astra",
                        "turns water into ice below -20 C wherever a randomly ticking block (kelp, copper, ice...) sits in the same",
                        "16x16x16 section, so building in the ocean froze it. Living things still feel the cold. Empty = off.")
                .defineList("liquid_ocean_dimensions", List.of("cosmos:europa_lands"), o -> o instanceof String s && ResourceLocation.m_135820_(s) != null);
        b.pop();
        b.push("suits");
        SUIT_TANKS = b.comment(says(new String[] {
                        "Cosmic Horizons' suit chestplates hold oxygen. Right-click an Oxygen Distributor, or another machine of this mod that",
                        "holds oxygen, to fill the one you wear. A full suit protects from the cold; the nickel suit also resists heat.",
                        "A suit uses 1 mB of oxygen every 12 ticks outside breathable air: 1,000 mB last 10 minutes."}, "Cosmic Horizons' suit chestplates hold oxygen like Ad Astra's suits (fill them in Ad Astra's Oxygen Loader);",
                        "a full Cosmic Horizons suit counts as an Ad Astra space suit (cold protection; the nickel suit also resists heat).",
                        "A suit uses 1 mB of oxygen every 12 ticks outside breathable air: 1,000 mB last 10 minutes."))
                .define("cosmic_suits_hold_oxygen", true);
        STEEL_TANK = b.comment("Oxygen tank of the steel suit chestplate, mB (Ad Astra's space suit: 1000).")
                .defineInRange("steel_suit_tank_mb", 1000, 1, 1000000);
        TITANIUM_TANK = b.comment("Oxygen tank of the titanium suit chestplate, mB (Ad Astra's netherite space suit: 2000).")
                .defineInRange("titanium_suit_tank_mb", 2000, 1, 1000000);
        NICKEL_TANK = b.comment("Oxygen tank of the nickel suit chestplate, mB (Ad Astra's jet suit: 4000).")
                .defineInRange("nickel_suit_tank_mb", 4000, 1, 1000000);
        AD_SUITS_FLY = b.comment("Ad Astra's space suits give Cosmic Horizons' zero-gravity suit thrust in its space worlds, like its own suits.")
                .define("ad_astra_suits_fly_in_space", true);
        SUIT_HUD = b.comment(says(new String[] {
                        "Client: under the suit's oxygen gauge, show whether the wearer stands in vacuum, in a bubble or in air, and",
                        "the temperature there."}, "Client: under the suit's oxygen gauge, show whether the wearer stands in vacuum, in a bubble or in air, and",
                        "the temperature there (what Ad Astra last sent this client)."))
                .define("suit_hud_air_and_temperature", true);
        // ---- 2.6.0 (space sweep 4 C5)
        CABIN_HUD = b.comment("Client: without a full suit, the same two lines (vacuum, bubble or air, and the temperature) where the gauge",
                        "would be, wherever the world has no breathable air of its own or the player stands on a Valkyrien Skies ship:",
                        "the readout of a cabin crew. The oxygen gauge itself stays with the suit.")
                .define("cabin_hud_air_and_temperature", true);
        b.pop();
        b.push("ships");
        SHIP_BUBBLES = b.comment(says(new String[] {
                        "An Oxygen Distributor on a Valkyrien Skies ship keeps the people on that ship alive: its room lies in the ship's",
                        "own coordinates, so positions on the ship are also looked up there."}, "An Ad Astra oxygen distributor on a Valkyrien Skies ship keeps the people on that ship alive: its bubble",
                        "lies in the ship's own coordinates, so positions on the ship are also looked up there."))
                .define("oxygen_bubbles_on_ships", true);
        CARRY_AIR = b.comment("A ship's cabin air (and the gravity of its gravity normalizers) goes with it when it jumps to another world:",
                        "the new world has it in the same tick, and the machines keep their bubble lists. Ad Astra rebuilt it only at",
                        "the distributor's next refresh, so the crew had no air for up to 5 seconds after every launch and landing.")
                .define("carry_cabin_air", true);
        b.pop();
        b.push("underground");
        WARM_DIMS = b.comment("Dimensions whose temperature follows the depth below the surface (Mars' cave systems): the",
                        "dimension's own temperature at the surface, warmer with depth along depth_warmth_curve, plus the vent heat",
                        "below depth_warmth_vent_below_y. A distributor's or regulator's temperature always wins. Blocks follow it too",
                        "(water deep down stays liquid). Empty list = off.")
                .defineList("depth_warmth_dimensions", List.of("cosmos:marslands"), o -> o instanceof String s && ResourceLocation.m_135820_(s) != null);
        WARM_CURVE = b.comment("depth=temperature points: blocks below the column's surface (its WORLD_SURFACE height) = degrees C, linear",
                        "between points, flat before the first and after the last.")
                .defineList("depth_warmth_curve", List.of("8=-65", "24=-10", "60=8", "120=15"), o -> o instanceof String s && point(s) != null);
        WARM_FALLBACK_SURFACE = b.comment("Surface height used when the column's chunk is not loaded (nothing is ever loaded for this).")
                .defineInRange("depth_warmth_fallback_surface_y", 70, -2048, 2048);
        VENT_BELOW_Y = b.comment("Below this y, vent heat adds depth_warmth_vent_per_block degrees per block deeper (Mars' deep floor).")
                .defineInRange("depth_warmth_vent_below_y", -160, -2048, 2048);
        VENT_PER_BLOCK = b.comment("Vent heat, degrees C per block below depth_warmth_vent_below_y.")
                .defineInRange("depth_warmth_vent_per_block", 2.0, 0.0, 100.0);
        WARM_CAP = b.comment("Highest temperature depth warmth gives, degrees C (Ad Astra burns from 70).")
                .defineInRange("depth_warmth_cap", 45, -300, 1000);
        BREATHABLE_BIOMES = b.comment("Biomes with breathable air in airless dimensions (Mars' Aeronos cathedral caves): Ad Astra's",
                        "oxygen answer is yes inside them, for living things and blocks (torches burn, mushrooms grow). Empty = off.")
                .defineList("breathable_biomes", List.of("bons_space_program:mars_aeronos_cathedral"),
                        o -> o instanceof String s && ResourceLocation.m_135820_(s) != null);
        b.pop();
        // ---- 2.6.4
        b.push("arrivals");
        SHIELD_SECONDS = b.comment("After a player arrives in a world (another dimension, a login, a respawn), nothing can hurt them and no mob",
                        "targets them until their game is back in play there (it has loaded the world and moves the player again), then",
                        "3 seconds more; at most this many seconds. A game builds a shader pack's shaders for each world it enters,",
                        "which froze the screen for up to 30 s while the server went on (for example a knockout on the Moon before",
                        "the Moon was even on screen). The void and /kill still apply. 0 = off.")
                .defineInRange("arrival_shield_seconds", 90, 0, 600);
        // ---- 2.6.8 (space sweep 5 C1)
        SUIT_WARNING = b.comment("A red warning on the action bar for a player without a full space suit with oxygen (or a Space Breathing",
                        "helmet) who rides a rocket high in a world with air, about to leave for space, or stands without air in a",
                        "world that has none (for example a first flight froze in space with the jetpack in the suit's chest slot).")
                .define("suit_warning", true);
        b.pop();
    }

    /** 2.21.0: the Oxygen Distributor this mod brings when Ad Astra is not there, and the place of the gauge, else a setting of Ad Astra's. */
    public static void defineRooms(ForgeConfigSpec.Builder b) {
        b.comment("Rooms with air: the Oxygen Distributor (this section is only there without Ad Astra).").push("rooms");
        ROOM_BLOCKS = b.comment("Most blocks one distributor keeps in air. A room with a hole in it loses its air into the open: the machine then fills",
                        "the blocks nearest to it, this many.").defineInRange("room_blocks", 6000, 64, 60000);
        ROOM_ROUND = b.comment("Ticks between two looks at the room (walls built or broken, doors).").defineInRange("room_round_ticks", 100, 10, 1200);
        ROOM_PER_OXYGEN = b.comment("It uses 1 mB of oxygen a tick for every so many blocks of its room, and never less than 1.")
                .defineInRange("blocks_per_oxygen", 1500, 1, 1000000);
        ROOM_PER_POWER = b.comment("It uses 1 FE a tick for every so many blocks of its room, and never less than 1.").defineInRange("blocks_per_power", 50, 1, 1000000);
        b.pop();
        b.comment("Client: the place and size of the suit's oxygen gauge (this section is only there without Ad Astra).").push("gauge");
        GAUGE_X = b.comment("From the left edge of the screen; the gauge is 62 wide and, with its three lines, 85 high.").defineInRange("gauge_x", 5, 0, 10000);
        GAUGE_Y = b.comment("From the top edge.").defineInRange("gauge_y", 25, 0, 10000);
        GAUGE_SCALE = b.comment("Its size. The two numbers above are multiplied by it.").defineInRange("gauge_scale", 1.0, 0.1, 10.0);
        b.pop();
    }

    /** x, y, scale. */
    static float[] gauge() {
        return new float[] {get(GAUGE_X, 5), get(GAUGE_Y, 25), get(GAUGE_SCALE, 1.0).floatValue()};
    }

    public static int roomBlocks() {
        return get(ROOM_BLOCKS, 6000);
    }

    public static int roomRound() {
        return get(ROOM_ROUND, 100);
    }

    public static int roomBlocksPerOxygen() {
        return get(ROOM_PER_OXYGEN, 1500);
    }

    public static int roomBlocksPerPower() {
        return get(ROOM_PER_POWER, 50);
    }

    private LifeConfig() {
    }

    static Atmosphere parse(String entry) {
        int eq = entry.indexOf('=');
        int comma = entry.lastIndexOf(',');
        if (eq <= 0 || comma <= eq) {
            return null;
        }
        String air = entry.substring(eq + 1, comma).trim();
        if (!air.equals("none") && !air.equals("breathable")) {
            return null;
        }
        if (ResourceLocation.m_135820_(entry.substring(0, eq).trim()) == null) {
            return null;
        }
        try {
            int t = Integer.parseInt(entry.substring(comma + 1).trim());
            return t < Short.MIN_VALUE || t > Short.MAX_VALUE ? null : new Atmosphere(air.equals("breathable"), (short) t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void onConfig(ModConfigEvent event) {
        if (event.getConfig().getSpec() == bons.spaceprogram.SpaceProgramConfig.COMMON) {
            Map<ResourceLocation, Atmosphere> parsed = new HashMap<>();
            for (String entry : ATMOSPHERES.get()) {
                Atmosphere a = parse(entry);
                if (a != null) {
                    parsed.put(new ResourceLocation(entry.substring(0, entry.indexOf('=')).trim()), a);
                }
            }
            table = Map.copyOf(parsed);
            BonsLifeSupport.LOG.info("Bons Space Program [life support]: {}atmospheres for {} dimensions{}", Air.AD_ASTRA ? "Ad Astra " : "", parsed.size(),
                    ATMOSPHERES_ON.get() ? "" : " (switched off)");
            java.util.Set<ResourceKey<Level>> dims = new java.util.HashSet<>();
            for (String s : WARM_DIMS.get()) {
                dims.add(ResourceKey.m_135785_(net.minecraft.core.registries.Registries.f_256858_, new ResourceLocation(s)));
            }
            List<double[]> pts = new java.util.ArrayList<>();
            for (String s : WARM_CURVE.get()) {
                double[] p = point(s);
                if (p != null) {
                    pts.add(p);
                }
            }
            pts.sort(java.util.Comparator.comparingDouble(p -> p[0]));
            java.util.Set<ResourceKey<net.minecraft.world.level.biome.Biome>> bs = new java.util.HashSet<>();
            for (String s : BREATHABLE_BIOMES.get()) {
                bs.add(ResourceKey.m_135785_(net.minecraft.core.registries.Registries.f_256952_, new ResourceLocation(s)));
            }
            java.util.Set<ResourceKey<Level>> oceans = new java.util.HashSet<>();
            for (String s : LIQUID_OCEANS.get()) {
                oceans.add(ResourceKey.m_135785_(net.minecraft.core.registries.Registries.f_256858_, new ResourceLocation(s)));
            }
            warmDims = java.util.Set.copyOf(dims);
            warmCurve = List.copyOf(pts);
            breathable = java.util.Set.copyOf(bs);
            liquidOceans = java.util.Set.copyOf(oceans);
            BonsLifeSupport.LOG.info("Bons Space Program [life support]: depth warmth in {} ({} curve points), breathable biomes {}, liquid oceans {}, "
                    + "respawn grace {} s", dims.size(), pts.size(), bs.size(), oceans.size(), GRACE_SECONDS.get());
        }
    }

    static double[] point(String s) {
        int eq = s.indexOf('=');
        if (eq <= 0) {
            return null;
        }
        try {
            return new double[] {Double.parseDouble(s.substring(0, eq).trim()), Double.parseDouble(s.substring(eq + 1).trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean atmospheresEnabled() {
        return get(ATMOSPHERES_ON, true);
    }

    public static java.util.Set<ResourceKey<Level>> depthWarmthDimensions() {
        return warmDims;
    }

    public static List<double[]> depthWarmthCurve() {
        return warmCurve;
    }

    public static int depthWarmthFallbackSurface() {
        return get(WARM_FALLBACK_SURFACE, 70);
    }

    public static int depthWarmthVentBelowY() {
        return get(VENT_BELOW_Y, -160);
    }

    public static double depthWarmthVentPerBlock() {
        return get(VENT_PER_BLOCK, 2.0);
    }

    public static int depthWarmthCap() {
        return get(WARM_CAP, 45);
    }

    public static java.util.Set<ResourceKey<net.minecraft.world.level.biome.Biome>> breathableBiomes() {
        return breathable;
    }

    /** The configured atmosphere of a dimension, or null (Ad Astra decides as usual). */
    public static Atmosphere atmosphere(ResourceKey<Level> level) {
        Map<ResourceLocation, Atmosphere> t = table;
        if (t.isEmpty() || !get(ATMOSPHERES_ON, true)) {
            return null;
        }
        return t.get(level.m_135782_());
    }

    public static boolean suitTanks() {
        return get(SUIT_TANKS, true);
    }

    public static int steelTank() {
        return get(STEEL_TANK, 1000);
    }

    public static int titaniumTank() {
        return get(TITANIUM_TANK, 2000);
    }

    public static int nickelTank() {
        return get(NICKEL_TANK, 4000);
    }

    public static boolean adSuitsFly() {
        return get(AD_SUITS_FLY, true);
    }

    public static boolean shipBubbles() {
        return get(SHIP_BUBBLES, true);
    }

    public static boolean carryCabinAir() {
        return get(CARRY_AIR, true);
    }

    public static int respawnGraceSeconds() {
        return get(GRACE_SECONDS, 10);
    }

    /** 2.6.8 (C1): the suit warning (SuitCheck). */
    public static boolean suitWarning() {
        return get(SUIT_WARNING, true);
    }

    public static int arrivalShieldSeconds() {
        return get(SHIELD_SECONDS, 90);
    }

    public static java.util.Set<ResourceKey<Level>> liquidOceanDimensions() {
        return liquidOceans;
    }

    public static boolean suitHud() {
        return get(SUIT_HUD, true);
    }

    public static boolean cabinHud() {
        return get(CABIN_HUD, true);
    }

    private static <T> T get(ForgeConfigSpec.ConfigValue<T> value, T fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return fallback;
        }
    }
}
