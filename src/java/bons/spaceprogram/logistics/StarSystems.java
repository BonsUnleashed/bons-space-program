package bons.spaceprogram.logistics;

import bons.spaceprogram.lifesupport.Air;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Cosmic Horizons' star systems as Ad Astra orbits, and the names shown for planets. */
public final class StarSystems {
    private StarSystems() {
    }

    /**
     * A Cosmic Horizons dimension that has an Ad Astra record without an orbit (this jar's orbit records for Sol, Alpha
     * and B-1400). Reads Ad Astra's record map directly (static, not the API) so the API hooks never recurse. Without Ad
     * an assistant (2.21.0) there are no records and no orbits.
     */
    public static boolean isCosmicOrbit(ResourceKey<Level> key) {
        return Air.AD_ASTRA && key != null && "cosmos".equals(key.m_135782_().m_135827_()) && CosmicOrbits.isOrbit(key);
    }

    /** "Moon", "Earth", ...: Ad Astra's own planet name key, with a title-cased fallback like its planet menu. */
    public static MutableComponent planetName(ResourceKey<Level> key) {
        ResourceLocation id = key.m_135782_();
        return Component.m_264568_("planet." + id.m_135827_() + "." + id.m_135815_(), title(id.m_135815_()));
    }

    public static String title(String path) {
        StringBuilder out = new StringBuilder();
        boolean up = true;
        for (char c : path.replace('_', ' ').toCharArray()) {
            out.append(up ? Character.toUpperCase(c) : c);
            up = c == ' ';
        }
        return out.toString();
    }
}
