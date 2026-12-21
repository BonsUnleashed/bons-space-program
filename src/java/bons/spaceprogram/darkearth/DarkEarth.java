package bons.spaceprogram.darkearth;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Dark Earth (2.6.18, space sweep 7 A19, "a fourteenth world, built for life from the first block"): a breathable world
 * under Gaia BH-1's accretion disc, reached only from Gaia BH-1's space (Cosmic Horizons' star map: the planet's
 * collision now leads to {@link #WORLD}; no Ad Astra planet record, so no rocket route leads here from anywhere else).
 *
 * <p>Its terrain, biomes and features are data (tools/s7_darkearth_terrain.py writes every file); its sky, light and
 * weather answers are client code (darkearth.client); its creatures are this package's own. Everything lives under its
 * own ids ({@code bons_space_program:dark_earth...}); no file or rule of another world changes.
 */
public final class DarkEarth {
    public static final String ID = "bons_space_program";
    public static final ResourceLocation WORLD_ID = new ResourceLocation(ID, "dark_earth");
    public static final ResourceKey<Level> WORLD = ResourceKey.m_135785_(Registries.f_256858_, WORLD_ID);
    public static final Logger LOG = LogManager.getLogger("Bons Space Program");

    private DarkEarth() {
    }

    /** True in Dark Earth. */
    public static boolean is(Level level) {
        return level != null && WORLD.equals(level.m_46472_());
    }

    public static boolean is(ResourceKey<Level> key) {
        return WORLD.equals(key);
    }
}
