package bons.spaceprogram.darkearth;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Places Grovewalkers while Dark Earth's chunks generate (feature bons_space_program:dark_earth_grovewalker, placed in
 * the Mirror Fens' top-layer step): one in sight of the arrival, in the bay's fens 600 blocks east of the landing
 * point (the bay is a fixed landmark of the terrain recipe, so this spot is fens in every world), and elsewhere one in
 * {@value #ODDS} fens chunks (about one per 2.5 km2 of world). A spot needs fens, at most 5 blocks of water and a
 * clear 3 x 3 column 10 blocks high (no tree in the legs); the home spot tries the chunk's other columns before giving up.
 * Never anywhere but Dark Earth.
 */
public final class GrovewalkerFeature extends Feature<NoneFeatureConfiguration> {
    static final int HOME_X = 600;
    static final int HOME_Z = 136;
    static final int ODDS = 1500;

    public GrovewalkerFeature() {
        super(NoneFeatureConfiguration.f_67815_);
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<NoneFeatureConfiguration> context) {   // place
        WorldGenLevel level = context.m_159774_();
        if (!DarkEarth.is(level.m_6018_())) {
            return false;
        }
        BlockPos origin = context.m_159777_();
        RandomSource random = context.m_225041_();
        int cx = origin.m_123341_() >> 4;
        int cz = origin.m_123343_() >> 4;
        boolean home = cx == (HOME_X >> 4) && cz == (HOME_Z >> 4);
        if (!home && random.m_188503_(ODDS) != 0) {
            return false;
        }
        int tries = home ? 24 : 4;
        for (int i = 0; i < tries; i++) {
            int x = home && i == 0 ? HOME_X : (cx << 4) + 1 + random.m_188503_(14);
            int z = home && i == 0 ? HOME_Z : (cz << 4) + 1 + random.m_188503_(14);
            BlockPos spot = spot(level, x, z);
            if (spot != null) {
                spawn(level, spot, random);
                return true;
            }
        }
        return false;
    }

    /** The floor position at (x, z) when it suits a Grovewalker, else null. */
    private static BlockPos spot(WorldGenLevel level, int x, int z) {
        int y = level.m_6924_(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
        if (y < 58 || y > 72) {
            return null;
        }
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.m_204166_(pos).m_203565_(Grovewalker.FENS)) {
            return null;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy < 10; dy++) {
                    if (level.m_8055_(pos.m_7918_(dx, dy, dz)).m_280555_()) {   // blocksMotion: a trunk, roots, leaves
                        return null;
                    }
                }
            }
        }
        return pos;
    }

    private static void spawn(WorldGenLevel level, BlockPos pos, RandomSource random) {
        Grovewalker g = DarkEarthLife.GROVEWALKER.m_20615_(level.m_6018_());
        if (g == null) {
            return;
        }
        float yaw = random.m_188501_() * 360.0F;
        g.m_7678_(pos.m_123341_() + 0.5, pos.m_123342_(), pos.m_123343_() + 0.5, yaw, 0.0F);
        g.m_5616_(yaw);                                          // setYHeadRot
        g.m_5618_(yaw);                                          // setYBodyRot
        // T34 (2.14.1): not CHUNK_GENERATION. Respawning Animals refuses every creature marked that way while the game rule persistentAnimals is false
        // (its default), persistent or not, so with that mod there was never a Grovewalker. STRUCTURE = put there on purpose, and it stays.
        g.m_6518_(level, level.m_6436_(pos), MobSpawnType.STRUCTURE, null, null);
        level.m_47205_(g);                                       // addFreshEntityWithPassengers
    }
}
