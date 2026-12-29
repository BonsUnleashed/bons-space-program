package bons.spaceprogram.living;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

/**
 * bons_space_program:boulder (2.14.0): minecraft:ore for blobs that stand in the air (the boulders of the Moon and Mars, the
 * fallen ice of J-1407b; {@link ColonyFeature} grows the giants' floating reefs with it). The same blocks as minecraft:ore, and the height maps know them afterwards. Vanilla's ore writes
 * straight into the chunk's sections, which is right underground; a blob above the ground stayed unknown to the height maps
 * for good. Ships, landers and cargo rockets then took the ground under a boulder for free, and the wonders, which dig from
 * the height map's top downwards, left the tops of boulders hanging over their pits.
 */
public final class BoulderFeature extends OreFeature {
    public BoulderFeature() {
        super(OreConfiguration.f_67837_);
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<OreConfiguration> context) {
        boolean placed = super.m_142674_(context);
        if (placed) {
            raise(context.m_159774_(), context.m_159777_(), context.m_159778_().f_67839_);
        }
        return placed;
    }

    /** Every column vanilla's blob of that size can reach, from the highest block it can set down to the lowest one or to what the maps know. */
    private static void raise(WorldGenLevel level, BlockPos origin, int size) {
        int round = Mth.m_14167_((size / 16.0F * 2.0F + 1.0F) / 2.0F);
        int reach = Mth.m_14167_(size / 8.0F) + round;
        int high = Math.min(origin.m_123342_() + round + 2, level.m_151558_() - 1);
        int floor = Math.max(origin.m_123342_() - round - 4, level.m_141937_());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int cx = origin.m_123341_() - reach >> 4; cx <= origin.m_123341_() + reach >> 4; cx++) {
            for (int cz = origin.m_123343_() - reach >> 4; cz <= origin.m_123343_() + reach >> 4; cz++) {
                ChunkAccess chunk = level.m_6325_(cx, cz);
                List<Heightmap> maps = new ArrayList<>(4);
                for (Heightmap.Types type : chunk.m_6415_().m_62500_()) {     // the maps a block set here the usual way updates
                    if (chunk.m_187658_(type)) {                              // one that is not there yet reads the blocks when it is made
                        maps.add(chunk.m_6005_(type));
                    }
                }
                for (int x = Math.max(cx << 4, origin.m_123341_() - reach); x <= Math.min((cx << 4) + 15, origin.m_123341_() + reach); x++) {
                    for (int z = Math.max(cz << 4, origin.m_123343_() - reach); z <= Math.min((cz << 4) + 15, origin.m_123343_() + reach); z++) {
                        column(chunk, maps, pos, x, z, high, floor);
                    }
                }
            }
        }
    }

    private static void column(ChunkAccess chunk, List<Heightmap> maps, BlockPos.MutableBlockPos pos, int x, int z, int high, int floor) {
        int low = high + 1;
        for (Heightmap map : maps) {
            low = Math.min(low, map.m_64242_(x & 15, z & 15));
        }
        for (int y = high; y >= Math.max(low, floor); y--) {
            BlockState state = chunk.m_8055_(pos.m_122178_(x, y, z));
            if (!state.m_60795_()) {
                for (Heightmap map : maps) {
                    if (y >= map.m_64242_(x & 15, z & 15)) {
                        map.m_64249_(x & 15, y, z & 15, state);
                    }
                }
            }
        }
    }
}
