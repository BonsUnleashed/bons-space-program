package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ShipsConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.17.0 (EN1, EN5): the fuels of the launch engine and the jet engine (engine_liquid_fuels). An entry says how much of the fuel
 * they burn against diesel (1): a richer fuel lasts longer, in the proportions the Fuel Injector uses. The first entry that
 * names a fluid counts. Parsed once per config list (Forge hands out a new list object on every reload).
 */
public final class LiquidFuel {
    private record Entry(TagKey<Fluid> tag, ResourceLocation id, double volume) {
    }

    private static final TagKey<Fluid> METHANE = TagKey.m_203882_(Registries.f_256808_, new ResourceLocation("forge", "methane"));
    private static volatile List<? extends String> parsedFrom;
    private static volatile List<Entry> parsed = List.of();

    private LiquidFuel() {
    }

    private static List<Entry> entries() {
        List<? extends String> raw = ShipsConfig.get(ShipsConfig.ENGINE_LIQUID_FUELS);
        if (raw != parsedFrom) {
            List<Entry> out = new ArrayList<>();
            for (String s : raw) {
                int eq = s.lastIndexOf('=');
                if (eq <= 0) {
                    continue;
                }
                try {
                    double v = Double.parseDouble(s.substring(eq + 1).trim());
                    String key = s.substring(0, eq).trim();
                    ResourceLocation id = ResourceLocation.m_135820_(key.startsWith("#") ? key.substring(1) : key);
                    if (id != null && v > 0.0 && v < 1.0E6) {
                        out.add(new Entry(key.startsWith("#") ? TagKey.m_203882_(Registries.f_256808_, id) : null, id, v));
                    }
                } catch (NumberFormatException bad) {
                    // a malformed line is skipped
                }
            }
            parsed = List.copyOf(out);
            parsedFrom = raw;
        }
        return parsed;
    }

    /** How much of it is burned against diesel; 0: it is no fuel of these engines. */
    public static double factor(Fluid fluid) {
        if (fluid == null || fluid == Fluids.f_76191_) {
            return 0.0;
        }
        for (Entry e : entries()) {
            if (e.tag() != null ? fluid.m_205067_(e.tag()) : e.id().equals(ForgeRegistries.FLUIDS.getKey(fluid))) {
                return e.volume();
            }
        }
        // 2.19.0: a key of its own, because config files written before keep their list without methane
        return fluid.m_205067_(METHANE) ? bons.spaceprogram.frontier.FrontierConfig.engineMethane() : 0.0;
    }

    /** A fuel of this game: its name and how much of it is burned against diesel. */
    public record Fuel(Component name, double factor) {
    }

    /** The fuels that exist with the mods installed, the richest first (the recipe viewer lists them). */
    public static List<Fuel> present() {
        java.util.Map<String, Fuel> out = new java.util.TreeMap<>();
        for (Fluid f : ForgeRegistries.FLUIDS) {
            double factor = f.m_7444_(f.m_76145_()) ? factor(f) : 0.0;
            if (factor > 0.0) {
                Component name = new net.minecraftforge.fluids.FluidStack(f, 1000).getDisplayName();
                out.merge(name.getString(), new Fuel(name, factor), (a, b) -> a.factor() <= b.factor() ? a : b);
            }
        }
        List<Fuel> list = new ArrayList<>(out.values());
        list.sort(java.util.Comparator.comparingDouble(Fuel::factor));
        return list;
    }
}
