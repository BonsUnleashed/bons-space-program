package bons.spaceprogram.compat;

import earth.terrarium.adastra.api.planets.Planet;
import earth.terrarium.adastra.api.planets.PlanetApi;
import earth.terrarium.adastra.common.handlers.LaunchingDimensionHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Where an Ad Astra lander comes down on a Cosmic Horizons planet. Ad Astra drops it at the player's own launch spot on
 * that planet if there is one, else straight below the rocket's position, with no look at the ground: Ad Astra's own
 * planets had no seas, Cosmic Horizons' have acid (Venus), lava (Mercury), water (Europa) and powder snow (Glacio).
 * Away from a launch spot, the lander now comes down on the nearest column whose generated surface is solid, searched
 * in rings 32 blocks apart out to dry_landing_search_radius. The search reads the terrain noise only (no chunk is
 * generated), so lakes and player builds are not seen; at most MAX_COLUMNS columns, once per landing.
 */
public final class DryLanding {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final int RING_STEP = 32;
    private static final int POINT_SPACING = 64;
    private static final int MAX_COLUMNS = 400;

    private DryLanding() {
    }

    public static Vec3 adjust(ServerPlayer player, ServerLevel target, Vec3 pos) {
        if (!CompatConfig.dryLanding() || !"cosmos".equals(target.m_46472_().m_135782_().m_135827_())) {
            return pos;
        }
        int x0 = Mth.m_14107_(pos.f_82479_);
        int z0 = Mth.m_14107_(pos.f_82481_);
        if (ownLaunchSpot(player, target, x0, z0)) {
            return pos;
        }
        long start = System.nanoTime();
        ChunkGenerator generator = target.m_7726_().m_8481_();
        RandomState random = target.m_7726_().m_214994_();
        if (dry(generator, random, target, x0, z0)) {
            return pos;
        }
        int radius = CompatConfig.dryLandingRadius();
        int columns = 1;
        for (int r = RING_STEP; r <= radius && columns < MAX_COLUMNS; r += RING_STEP) {
            int points = Math.max(8, (int) Math.round(2 * Math.PI * r / POINT_SPACING));
            double turn = (r / RING_STEP) * 0.4;
            for (int i = 0; i < points && columns < MAX_COLUMNS; i++) {
                double a = turn + i * 2 * Math.PI / points;
                int x = x0 + (int) Math.round(Math.cos(a) * r);
                int z = z0 + (int) Math.round(Math.sin(a) * r);
                columns++;
                if (dry(generator, random, target, x, z)) {
                    LOG.info("Bons Space Program [compat]: Ad Astra landing on {} moved {} blocks to dry ground ({} {} -> {} {}; {} columns, {} ms)",
                            target.m_46472_().m_135782_(), r, x0, z0, x, z, columns, (System.nanoTime() - start) / 1_000_000);
                    return new Vec3(x, pos.f_82480_, z);
                }
            }
        }
        LOG.info("Bons Space Program [compat]: no dry ground within {} blocks of {} {} on {} ({} columns); landing where Ad Astra chose",
                radius, x0, z0, target.m_46472_().m_135782_(), columns);
        return pos;
    }

    /** True when the generated surface of this column is a solid block (not air, a fluid or powder snow). */
    public static boolean dry(ChunkGenerator generator, RandomState random, ServerLevel level, int x, int z) {
        NoiseColumn column = generator.m_214184_(x, z, level, random);
        for (int y = level.m_151558_() - 1; y >= level.m_141937_(); y--) {
            BlockState state = column.m_183556_(y);
            if (!state.m_60795_()) {
                return state.m_60819_().m_76178_() && !(state.m_60734_() instanceof PowderSnowBlock);
            }
        }
        return false;
    }

    private static boolean ownLaunchSpot(ServerPlayer player, ServerLevel target, int x, int z) {
        Planet planet = PlanetApi.API.getPlanet(target.m_46472_());
        if (planet == null || !(player.m_9236_() instanceof ServerLevel from)) {
            return false;
        }
        return LaunchingDimensionHandler.getSpawningLocation(player, from, planet)
                .map(spot -> spot.m_122646_().m_123341_() == x && spot.m_122646_().m_123343_() == z).orElse(false);
    }
}
