package bons.spaceprogram.ships.client;

import bons.spaceprogram.ships.space.SpaceWorlds;
import bons.spaceprogram.ships.space.WorldInfo;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * 2.8.10 (B1): how much air an engine blows against, for the look of its flame only: 1 = Earth's sea level, 0 = vacuum.
 * A surface value per world, thinning with height so that about a hundredth is left where the ship leaves for space
 * (Cosmic Horizons' atmosphere height), so a flame opens while the ship climbs.
 */
final class AirPressure {
    private static final double SEA = 64.0;
    /** The giants' air is full down to their top deck (y 192 to 223) and thins above it. */
    private static final double TOP_DECK = 224.0;
    /** From here up a world is a giant: solid worlds have less (Venus 6). */
    private static final float GIANT = 7F;
    /** By dimension id; the giants' decks lie deep in their air. Anything not listed counts as Earth's air. */
    private static final Map<String, Float> SURFACE = Map.ofEntries(
            Map.entry("cosmos:earth_moon", 0F), Map.entry("cosmos:mercury_wasteland", 0F), Map.entry("cosmos:europa_lands", 0F),
            Map.entry("cosmos:plutowastelands", 0.004F), Map.entry("cosmos:marslands", 0.05F), Map.entry("cosmos:venuslands", 6F),
            Map.entry("cosmos:glacio_lands", 0.7F), Map.entry("cosmos:j_1900", 0.35F), Map.entry("bons_space_program:dark_earth", 0.9F),
            Map.entry("cosmos:jupiterlands", 11F), Map.entry("cosmos:saturn_lands", 9F), Map.entry("cosmos:uranus_lands", 8F),
            Map.entry("cosmos:neptune_lands", 8F), Map.entry("cosmos:j_1407blands", 10F), Map.entry("ad_astra:moon", 0F),
            Map.entry("ad_astra:mercury", 0F), Map.entry("ad_astra:mars", 0.05F), Map.entry("ad_astra:venus", 6F),
            Map.entry("ad_astra:glacio", 0.7F), Map.entry("minecraft:the_end", 0F));

    private AirPressure() {
    }

    /** The pressure at height y of this world. */
    static float at(Level level, double y) {
        ResourceLocation id = level.m_46472_().m_135782_();
        WorldInfo info = SpaceWorlds.of(level);
        if (info.isSpace() || info.hasPlanets() || id.m_135815_().endsWith("_orbit")) {
            return 0F;
        }
        float p = SURFACE.getOrDefault(id.toString(), 1F);
        if (p <= 0F || info.upper() == null || info.atmosphereY() <= SEA + 32.0) {
            return p;
        }
        if (p >= GIANT) {
            double thin = Math.max(20.0, (info.atmosphereY() - TOP_DECK) / 4.6);
            return (float) (p * Math.exp(-Math.max(0.0, (y - TOP_DECK) / thin)));
        }
        double scale = (info.atmosphereY() - SEA) / 4.6;   // e^-4.6 = 1 %
        return (float) (p * Math.exp(-Math.max(-1.0, (y - SEA) / scale)));
    }

    /** 0 = a tight jet with shock diamonds (Earth's air or thicker), 1 = the wide bell of a vacuum plume. */
    static float expansion(float pressure) {
        double e = -Math.log10(pressure + 0.0025) / 2.45;
        return (float) Math.max(0.0, Math.min(1.0, e));
    }
}
