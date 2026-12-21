package bons.spaceprogram.logistics.stations;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import earth.terrarium.adastra.api.planets.Planet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;

/**
 * After Ad Astra read its planet records (and Bons Space Compat dropped those of missing dimensions): without Cosmic
 * Horizons, this jar's three star-system records are removed again; with it, a record whose orbit dimension no longer
 * exists gets the configured orbit (Earth: ad_astra:earth_orbit -> cosmos:solar_system). Ad Astra syncs the map to
 * clients, so their planet menus agree.
 */
public final class OrbitRecords {
    static final List<String> OWN_ORBITS = List.of("cosmos:solar_system", "cosmos:alpha_system", "cosmos:b_1400_centauri");

    private OrbitRecords() {
    }

    public static void apply(Map<ResourceKey<Level>, Planet> planets, Map<ResourceKey<Level>, ResourceKey<Level>> launchable) {
        if (!ModList.get().isLoaded("cosmos")) {
            for (String id : OWN_ORBITS) {
                ResourceKey<Level> key = key(id);
                planets.remove(key);
                launchable.remove(key);
            }
            return;
        }
        for (String rule : SpaceConfig.orbitRewrites()) {
            int eq = rule.indexOf('=');
            ResourceKey<Level> planetKey = key(rule.substring(0, eq).trim());
            ResourceKey<Level> orbitKey = key(rule.substring(eq + 1).trim());
            if (planetKey == null || orbitKey == null) {
                continue;
            }
            Planet p = planets.get(planetKey);
            Planet orbit = planets.get(orbitKey);
            if (p == null || orbit == null || !orbit.isSpace() || orbitKey.equals(p.orbit().orElse(null))) {
                continue;
            }
            if (p.orbit().isPresent() && planets.containsKey(p.orbit().get())) {
                continue; // its own orbit still exists: leave it
            }
            planets.put(planetKey, new Planet(p.dimension(), p.oxygen(), p.temperature(), p.gravity(), p.solarPower(), p.solarSystem(),
                    Optional.of(orbitKey), p.tier(), p.additionalLaunchDimensions()));
            Logistics.LOG.info("Bons Space Program [logistics]: Ad Astra planet {} now orbits {} (was {})", planetKey.m_135782_(), orbitKey.m_135782_(),
                    p.orbit().map(k -> k.m_135782_().toString()).orElse("none"));
        }
    }

    private static ResourceKey<Level> key(String id) {
        ResourceLocation rl = ResourceLocation.m_135820_(id);
        return rl == null ? null : ResourceKey.m_135785_(Registries.f_256858_, rl);
    }
}
