package bons.spaceprogram.landforms;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceRules;

/**
 * Surface condition {@code bons_space_program:top_run} (no fields; 2.6.18, the Mars surface pass of 2026-11-23): true
 * for the blocks of a column's topmost run of solid blocks, the ground under the open sky when the surface pass runs.
 * A block's run reaches up to y {@code blockY + stoneDepthAbove - 1} (the surface pass counts the run's blocks from its
 * top down, this one included: SurfaceRules$Context.stoneDepthAbove), and the column's highest block is the chunk's
 * WORLD_SURFACE_WG height map, the one SurfaceSystem.buildSurface starts each column from; the run is the topmost when
 * its top is that block. Under a fluid the top run is the fluid's bed, whose top is below the height map: false there.
 *
 * <p>Made for MA6's ice-filled craters: their packed ice goes from the fill's surface down by the fill's depth
 * (stone_depth floor), and without this test the floor of every cave under the crater, which restarts stone_depth, took
 * the same ice. An absolute y_above(G, add_stone_depth) guard cannot tell the two apart on Mars: lava tubes are open up
 * to y 48 and crater fills lie as low as y 11 (and on the great basin's floor at y -80).
 */
public final class TopRunCondition implements SurfaceRules.ConditionSource {
    public static final TopRunCondition INSTANCE = new TopRunCondition();
    public static final KeyDispatchDataCodec<TopRunCondition> CODEC = KeyDispatchDataCodec.m_216238_(MapCodec.unit(INSTANCE));

    private TopRunCondition() {
    }

    @Override
    public SurfaceRules.Condition apply(SurfaceRules.Context context) {
        return new Test(context);
    }

    private static final class Test implements SurfaceRules.Condition {
        private final SurfaceRules.Context context;
        private int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE, top;

        Test(SurfaceRules.Context context) {
            this.context = context;
        }

        @Override
        public boolean m_183475_() {
            int x = context.f_189546_, z = context.f_189547_;
            if (x != lastX || z != lastZ) {
                top = context.f_189540_.m_5885_(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15);
                lastX = x;
                lastZ = z;
            }
            return context.f_189557_ + context.f_189560_ - 1 >= top;
        }
    }

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> m_213794_() {
        return CODEC;
    }
}
