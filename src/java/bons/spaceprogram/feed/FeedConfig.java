package bons.spaceprogram.feed;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

/** [feed] section of the common config (the server's copy decides, the injector only runs there). */
public final class FeedConfig {
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> FUELS;
    private static ForgeConfigSpec.IntValue MAX_MB;
    private static ForgeConfigSpec.IntValue METHANE;
    private static ForgeConfigSpec.IntValue BUFFER;
    private static ForgeConfigSpec.IntValue MAX_OUT;
    private static ForgeConfigSpec.BooleanValue ANY_NEIGHBOUR;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> DENYLIST;
    private static ForgeConfigSpec.BooleanValue KELVIN;
    private static ForgeConfigSpec.DoubleValue KELVIN_DRAIN;
    private static ForgeConfigSpec.DoubleValue KELVIN_FE_PER_J;
    private static ForgeConfigSpec.DoubleValue KELVIN_MIN_T;
    private static ForgeConfigSpec.DoubleValue KELVIN_FULL_T;

    // FE per mB, matched to the pack's own generators for that fuel (IE diesel generator 1,024 FE/mB; PneumaticCraft's
    // fuel ladder for kerosene/gasoline/LPG; Mekanism's 2.5 J per FE for hydrogen and ethylene). First matching tag wins.
    static final List<String> DEFAULT_FUELS = List.of(
            "#forge:lpg=1843", "#forge:gasoline=1536", "#ad_astra:efficient_fuel=2048", "#forge:kerosene=1126",
            "#forge:biodiesel=1024", "#forge:diesel=1024", "#ad_astra:fuel=1126", "#forge:ethene=11280",
            "#forge:ethanol=410", "#forge:bioethanol=410", "#forge:crude_oil=205", "#forge:oil=205",
            "#forge:hydrogen=80", "#forge:creosote=82");

    public static void define(ForgeConfigSpec.Builder b) {
        b.push("fluids");
        FUELS = b.comment("Liquid fuels the injector burns: \"#fluid_tag=FE per mB\" or \"namespace:fluid=FE per mB\". First match wins.")
                .defineList("fuels", DEFAULT_FUELS, o -> o instanceof String s && s.contains("="));
        // 2.12.0 (N4): a key of its own, because config files written before 2.12.0 keep their old fuels list
        METHANE = b.comment("FE per mB of liquid methane (#forge:methane, what the gas scoop makes on Uranus and Neptune), when the",
                        "list above does not name it. 0 = the injector does not burn methane.")
                .defineInRange("methane_fe_per_mb", 240, 0, 1_000_000);
        MAX_MB = b.comment("Most fuel burned per tick (mB).").defineInRange("max_fluid_mb_per_tick", 20, 1, 1000);
        b.pop();
        b.push("energy");
        BUFFER = b.comment("Energy the injector holds before it stops burning (FE).").defineInRange("buffer_fe", 32000, 1000, 10_000_000);
        MAX_OUT = b.comment("Most energy pushed into adjacent blocks per tick, all faces together (FE).")
                .defineInRange("max_output_fe_per_tick", 8192, 1, 10_000_000);
        ANY_NEIGHBOUR = b.comment("Also power every other adjacent block that accepts Forge Energy (Ad Astra's oxygen distributor, water",
                        "pump and gravity normalizer, other mods' machines and cables), after the space thrusters and gyros have",
                        "taken what they need. False = the space blocks only.")
                .define("power_any_neighbour", true);
        DENYLIST = b.comment("Blocks never powered by the second pass: block ids (\"mod:block\") or whole mods (\"mod\").")
                .defineList("neighbour_denylist", List.of(), o -> o instanceof String s && !s.isBlank());
        b.pop();
        b.push("kelvin");
        KELVIN = b.comment("Harvest heat from Clockwork's gas network (Kelvin) when a duct connects to the injector.").define("enabled", true);
        KELVIN_DRAIN = b.comment("Most heat taken from the gas per tick at full efficiency (joules; Clockwork's gas engine takes at most 5,000).")
                .defineInRange("max_heat_joules_per_tick", 20000.0, 0.0, 1.0E9);
        KELVIN_FE_PER_J = b.comment("FE made per joule of heat taken.").defineInRange("fe_per_joule", 0.15, 0.0, 100.0);
        KELVIN_MIN_T = b.comment("Gas colder than this gives nothing, and heat is never taken below it (kelvin).")
                .defineInRange("min_temperature", 370.0, 0.0, 100000.0);
        KELVIN_FULL_T = b.comment("Gas at or above this temperature is harvested at full efficiency (kelvin).")
                .defineInRange("full_temperature", 1820.0, 1.0, 100000.0);
        b.pop();
    }

    private FeedConfig() {
    }

    private record Fuel(TagKey<Fluid> tag, ResourceLocation id, int fe) {
    }

    // the config's own list object is the cache key: Forge returns the same instance until the config reloads (2.1.0,
    // LOGISTICS-09: a copy as the key never matched, so the list was parsed again on every lookup, from every tick)
    private static List<? extends String> parsedFrom;
    private static List<Fuel> parsed = List.of();

    private static synchronized List<Fuel> fuels() {
        List<? extends String> raw = get(FUELS, DEFAULT_FUELS);
        if (raw != parsedFrom) {
            List<Fuel> out = new ArrayList<>();
            for (String s : raw) {
                int eq = s.lastIndexOf('=');
                try {
                    int fe = Integer.parseInt(s.substring(eq + 1).trim());
                    String key = s.substring(0, eq).trim();
                    if (key.startsWith("#")) {
                        out.add(new Fuel(TagKey.m_203882_(Registries.f_256808_, new ResourceLocation(key.substring(1))), null, fe));
                    } else {
                        out.add(new Fuel(null, new ResourceLocation(key), fe));
                    }
                } catch (RuntimeException ignored) {
                    // a malformed line is skipped
                }
            }
            parsed = List.copyOf(out);
            parsedFrom = raw;
        }
        return parsed;
    }

    private static final TagKey<Fluid> METHANE_TAG = TagKey.m_203882_(Registries.f_256808_, new ResourceLocation("forge", "methane"));

    /** One configured fuel this pack has: a fluid that entry burns (its first one) and the entry's FE per mB. */
    public record FuelLine(Fluid fluid, int fePerMb) {
    }

    /**
     * The configured fuels this pack has, best first (JOURNEY-05, the injector's tooltip). Each fluid counts for the
     * first entry that names it, as when burning; an entry whose tag holds no fluid here is left out.
     */
    public static List<FuelLine> fuelLines() {
        List<FuelLine> lines = new ArrayList<>();
        java.util.Set<Fluid> taken = new java.util.HashSet<>();
        for (Fuel f : fuels()) {
            Fluid shown = null;
            for (Fluid c : members(f)) {
                if (taken.add(c) && shown == null) {
                    shown = c;
                }
            }
            if (shown != null) {
                lines.add(new FuelLine(shown, f.fe()));
            }
        }
        Fluid methane = ForgeRegistries.FLUIDS.getValue(new ResourceLocation("bons_space_program", "methane"));
        if (methane != null && !taken.contains(methane) && get(METHANE, 240) > 0) {
            lines.add(new FuelLine(methane, get(METHANE, 240)));
        }
        lines.sort(java.util.Comparator.comparingInt(FuelLine::fePerMb).reversed());
        return lines;
    }

    private static List<Fluid> members(Fuel f) {
        List<Fluid> out = new ArrayList<>();
        if (f.tag() != null) {
            var tags = ForgeRegistries.FLUIDS.tags();
            if (tags != null) {
                for (Fluid c : tags.getTag(f.tag())) {
                    if (c != net.minecraft.world.level.material.Fluids.f_76191_ && c.m_7444_(c.m_76145_())) {
                        out.add(c);
                    }
                }
            }
        } else {
            Fluid c = ForgeRegistries.FLUIDS.getValue(f.id());
            if (c != null && c != net.minecraft.world.level.material.Fluids.f_76191_) {
                out.add(c);
            }
        }
        return out;
    }

    /** FE per mB for this fluid, 0 if it is not a configured fuel. */
    public static int fePerMb(FluidStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        Fluid fluid = stack.getFluid();
        ResourceLocation id = ForgeRegistries.FLUIDS.getKey(fluid);
        for (Fuel f : fuels()) {
            if (f.tag() != null ? fluid.m_205067_(f.tag()) : f.id().equals(id)) {
                return f.fe();
            }
        }
        return fluid.m_205067_(METHANE_TAG) ? get(METHANE, 240) : 0;
    }

    public static int maxFluidPerTick() {
        return get(MAX_MB, 20);
    }

    public static int bufferFe() {
        return get(BUFFER, 32000);
    }

    public static int maxOutput() {
        return get(MAX_OUT, 8192);
    }

    public static boolean powerAnyNeighbour() {
        return get(ANY_NEIGHBOUR, true);
    }

    /** neighbour_denylist names this block (its id) or its mod (its namespace). */
    public static boolean deniedNeighbour(net.minecraft.world.level.block.Block block) {
        List<? extends String> deny = get(DENYLIST, List.of());
        if (deny.isEmpty()) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
        return id != null && (deny.contains(id.toString()) || deny.contains(id.m_135827_()));
    }

    public static boolean kelvin() {
        return get(KELVIN, true);
    }

    public static double kelvinMaxDrain() {
        return get(KELVIN_DRAIN, 20000.0);
    }

    public static double kelvinFePerJoule() {
        return get(KELVIN_FE_PER_J, 0.15);
    }

    public static double kelvinMinTemperature() {
        return get(KELVIN_MIN_T, 370.0);
    }

    public static double kelvinFullTemperature() {
        return get(KELVIN_FULL_T, 1820.0);
    }

    private static <T> T get(ForgeConfigSpec.ConfigValue<T> value, T fallback) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return fallback;
        }
    }
}
