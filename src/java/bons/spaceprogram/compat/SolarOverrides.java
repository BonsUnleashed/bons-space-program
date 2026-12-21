package bons.spaceprogram.compat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Sweep item T10: Ad Astra solar power for dimensions without a planet record (config solar_power_overrides). Ad Astra
 * answers 16 FE/t where a dimension has no record; Cosmic Horizons' star systems must not get one (a record without an
 * orbit makes a dimension an Ad Astra orbit: things falling out of the world there would be sent to a planet), so their
 * value comes from this hook in PlanetApiImpl.getSolarPower instead. Panels still need day and open sky (Ad Astra's
 * isDay), as on every other world.
 */
public final class SolarOverrides {
    private record Table(List<? extends String> from, Map<ResourceKey<Level>, Long> power) {
    }

    private static volatile Table table = new Table(null, Map.of());

    private SolarOverrides() {
    }

    /** FE per tick for this dimension, or null for Ad Astra's own answer. Asked by every panel every day tick. */
    public static Long get(ResourceKey<Level> dimension) {
        List<? extends String> raw = CompatConfig.solarPowerOverrides();
        Table t = table;
        if (t.from() != raw) {
            t = new Table(raw, parse(raw));
            table = t;
        }
        return t.power().get(dimension);
    }

    private static Map<ResourceKey<Level>, Long> parse(List<? extends String> raw) {
        Map<ResourceKey<Level>, Long> out = new HashMap<>();
        for (String line : raw) {
            int eq = line.lastIndexOf('=');
            try {
                ResourceLocation id = new ResourceLocation(line.substring(0, eq).trim());
                out.put(ResourceKey.m_135785_(Registries.f_256858_, id), Math.max(0L, Long.parseLong(line.substring(eq + 1).trim())));
            } catch (RuntimeException ignored) {
                // a malformed line is skipped
            }
        }
        return Map.copyOf(out);
    }
}
