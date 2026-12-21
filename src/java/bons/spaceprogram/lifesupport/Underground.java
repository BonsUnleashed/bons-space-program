package bons.spaceprogram.lifesupport;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Mars underground (the owner, 2026-10-13: Mars life lives in new cave systems; U1=b breathable cathedrals, U2=b deeper Mars):
 * <ul><li>Depth warmth: in depth_warmth_dimensions the temperature follows the depth below the surface (WORLD_SURFACE
 * heightmap of the column; the fallback surface y when that chunk is not loaded, so no chunk is ever loaded here) along
 * depth_warmth_curve, plus a vent term below depth_warmth_vent_below_y, capped. It replaces only the dimension-wide
 * value: a distributor's or regulator's own temperature stays. Blocks get it too, so brine deep down stays liquid under
 * Ad Astra's freezing (which asks per position).</li>
 * <li>Breathable biomes: Ad Astra's oxygen answer is yes inside breathable_biomes (the Aeronos cathedral caves), for
 * entities and blocks alike (torches burn, mushrooms grow). Levels whose biome source cannot produce such a biome are
 * never looked at.</li></ul>
 */
public final class Underground {
    private static volatile Object cacheKey;
    private static volatile Map<ServerLevel, Boolean> breathableLevels = new IdentityHashMap<>();

    private Underground() {
    }

    public static boolean warmLevel(ServerLevel level) {
        return LifeConfig.depthWarmthDimensions().contains(level.m_46472_());
    }

    /**
     * 2.6.12 (space sweep 6 L3-04): a position in Valkyrien Skies' shipyard is a ship's cell, not ground. Its "surface" was
     * the ship's own top block, so the lower decks of a tall ship on Mars counted as deep underground and were warm without
     * a distributor; ship cells keep the world's own temperature (a distributor's or regulator's stays as before).
     */
    public static boolean onShip(ServerLevel level, BlockPos pos) {
        return org.valkyrienskies.mod.common.VSGameUtilsKt.isBlockInShipyard(level, pos);
    }

    /** Ad Astra temperature (C) at pos in a depth-warmth dimension. */
    public static short temperature(ServerLevel level, BlockPos pos) {
        int x = pos.m_123341_(), y = pos.m_123342_(), z = pos.m_123343_();
        LevelChunk chunk = level.m_7726_().m_7131_(x >> 4, z >> 4);
        int surface = chunk != null ? chunk.m_5885_(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) : LifeConfig.depthWarmthFallbackSurface();
        double depth = surface - y;
        double t = curve(LifeConfig.depthWarmthCurve(), depth);
        int ventY = LifeConfig.depthWarmthVentBelowY();
        if (y < ventY) {
            t += (ventY - y) * LifeConfig.depthWarmthVentPerBlock();
        }
        return (short) Math.round(Math.min(t, LifeConfig.depthWarmthCap()));
    }

    /** Piecewise linear through (depth, C) points sorted by depth; flat before the first and after the last point. */
    static double curve(List<double[]> pts, double d) {
        if (pts.isEmpty()) {
            return 0;
        }
        if (d <= pts.get(0)[0]) {
            return pts.get(0)[1];
        }
        for (int i = 1; i < pts.size(); i++) {
            double[] a = pts.get(i - 1), b = pts.get(i);
            if (d <= b[0]) {
                return a[1] + (b[1] - a[1]) * (d - a[0]) / (b[0] - a[0]);
            }
        }
        return pts.get(pts.size() - 1)[1];
    }

    public static boolean breathable(ServerLevel level, BlockPos pos) {
        Set<ResourceKey<Biome>> biomes = LifeConfig.breathableBiomes();
        if (biomes.isEmpty() || !breathableLevel(level, biomes)) {
            return false;
        }
        Holder<Biome> b = level.m_204166_(pos);
        return b.m_203543_().map(biomes::contains).orElse(false);
    }

    /**
     * LIFE-04 (2.1.0): server stopped. The answers are kept per ServerLevel object, and a ServerLevel holds its server,
     * chunks and entities: in single player every world visited would stay in memory until the game closed.
     */
    static void clear() {
        breathableLevels = new IdentityHashMap<>();
        cacheKey = null;
    }

    private static boolean breathableLevel(ServerLevel level, Set<ResourceKey<Biome>> biomes) {
        if (cacheKey != biomes) {  // config reloaded: forget the per-level answers
            breathableLevels = new IdentityHashMap<>();
            cacheKey = biomes;
        }
        Map<ServerLevel, Boolean> map = breathableLevels;
        Boolean known = map.get(level);
        if (known == null) {
            known = false;
            for (Holder<Biome> h : level.m_7726_().m_8481_().m_62218_().m_207840_()) {
                if (h.m_203543_().map(biomes::contains).orElse(false)) {
                    known = true;
                    break;
                }
            }
            Map<ServerLevel, Boolean> copy = new IdentityHashMap<>(map);
            copy.put(level, known);
            breathableLevels = copy;
        }
        return known;
    }
}
