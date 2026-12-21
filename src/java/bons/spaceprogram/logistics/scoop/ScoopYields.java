package bons.spaceprogram.logistics.scoop;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * What the scoop makes from a gas block (config scoop.yields). Default: each Cosmic Horizons gas its own fluid -
 * hydrogen = the pack's #forge:hydrogen (Mekanism's liquid hydrogen first), methane/helium/ammonia/fluorine/nitrogen/
 * argon = this mod's liquids, icy vapour = water, boron = liquid boron at a quarter rate (2.1.0; nothing before). On
 * today's terrain that is the research's per-world picture (Jupiter's helium skin, Saturn's hydrogen seas,
 * Uranus/Neptune methane seas); on the cloud-deck terrain each
 * deck gives its own gas. "dimension@block" and "dimension@*" rules override per world, "*N" scales the rate.
 */
public final class ScoopYields {
    public static final TagKey<Block> SCOOPABLE = TagKey.m_203882_(Registries.f_256747_, new ResourceLocation(Logistics.MOD_ID, "scoopable"));

    public record Yield(Fluid fluid, double multiplier) {
    }

    private record Rule(String fluid, double multiplier) {
    }

    private static volatile List<? extends String> parsedFrom;
    private static volatile Map<String, Rule> rules = Map.of();
    private static final Map<String, Fluid> FLUIDS = new ConcurrentHashMap<>();

    private ScoopYields() {
    }

    /** Tags were reloaded: tag-based fluids are picked again. */
    public static void invalidate() {
        FLUIDS.clear();
    }

    public static Yield resolve(ResourceKey<Level> dimension, Block block) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
        if (id == null) {
            return null;
        }
        Map<String, Rule> r = rules();
        String dim = dimension.m_135782_().toString();
        Rule rule = r.get(dim + "@" + id);
        if (rule == null) {
            rule = r.get(dim + "@*");
        }
        if (rule == null) {
            rule = r.get(id.toString());
        }
        if (rule == null || rule.multiplier() <= 0) {
            return null;
        }
        Fluid fluid = fluid(rule.fluid());
        return fluid == null ? null : new Yield(fluid, rule.multiplier());
    }

    private static Map<String, Rule> rules() {
        List<? extends String> raw = SpaceConfig.scoopYields();
        if (raw != parsedFrom) {
            Map<String, Rule> out = new HashMap<>();
            for (String line : raw) {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                double mult = 1.0;
                int star = value.lastIndexOf('*');
                if (star > 0) {
                    try {
                        mult = Double.parseDouble(value.substring(star + 1).trim());
                    } catch (NumberFormatException e) {
                        Logistics.LOG.warn("Bons Space Program [logistics]: bad scoop yield multiplier in \"{}\"", line);
                        continue;
                    }
                    value = value.substring(0, star).trim();
                }
                out.put(key, new Rule(value, mult));
            }
            rules = Map.copyOf(out);
            parsedFrom = raw;
            FLUIDS.clear();
        }
        return rules;
    }

    /** A fluid id, or "#tag": the tag's source fluid of the first preferred mod (then by id). */
    private static Fluid fluid(String spec) {
        Fluid cached = FLUIDS.get(spec);
        if (cached != null) {
            return cached == Fluids.f_76191_ ? null : cached;
        }
        Fluid found = null;
        if (spec.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.m_135820_(spec.substring(1));
            if (tagId != null && ForgeRegistries.FLUIDS.tags() != null) {
                List<Fluid> members = new ArrayList<>();
                for (Fluid f : ForgeRegistries.FLUIDS.tags().getTag(TagKey.m_203882_(Registries.f_256808_, tagId))) {
                    if (f != Fluids.f_76191_ && f.m_7444_(f.m_76145_())) {
                        members.add(f);
                    }
                }
                List<? extends String> prefer = SpaceConfig.preferredNamespaces();
                members.sort(Comparator.comparingInt((Fluid f) -> {
                    int i = prefer.indexOf(ForgeRegistries.FLUIDS.getKey(f).m_135827_());
                    return i < 0 ? Integer.MAX_VALUE : i;
                }).thenComparing(f -> ForgeRegistries.FLUIDS.getKey(f).toString()));
                found = members.isEmpty() ? null : members.get(0);
            }
        } else {
            ResourceLocation fid = ResourceLocation.m_135820_(spec);
            Fluid f = fid == null ? null : ForgeRegistries.FLUIDS.getValue(fid);
            found = f == null || f == Fluids.f_76191_ ? null : f;
        }
        FLUIDS.put(spec, found == null ? Fluids.f_76191_ : found);
        return found;
    }
}
