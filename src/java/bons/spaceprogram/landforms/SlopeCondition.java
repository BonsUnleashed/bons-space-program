package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceRules;

/**
 * Surface condition {@code bons_space_program:slope}: true where the ground drops or rises at least "min" blocks (and
 * at most "max") to a neighbour column "step" blocks away, in any of the four directions. Vanilla's "steep" looks one
 * way only (north and east faces) and at one fixed drop. Like vanilla it reads the chunk's own height map, so a
 * neighbour across the chunk border is replaced by the column on this side; on a face that continues across the
 * border the other direction still sees the drop, so borders do not show.
 * "heightmap": "surface" (world surface, fluids count) or "floor" (the ground under fluids).
 */
public final class SlopeCondition implements SurfaceRules.ConditionSource {
    private static final String[] MAPS = {"surface", "floor"};
    public static final KeyDispatchDataCodec<SlopeCondition> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(1, 512).fieldOf("min").forGetter(c -> c.min),
            Codec.INT.optionalFieldOf("max", Integer.MAX_VALUE).forGetter(c -> c.max),
            Codec.intRange(1, 8).optionalFieldOf("step", 1).forGetter(c -> c.step),
            Landforms.names(MAPS).optionalFieldOf("heightmap", 0).forGetter(c -> c.map)
    ).apply(i, SlopeCondition::new)));

    private final int min, max, step, map;

    SlopeCondition(int min, int max, int step, int map) {
        this.min = min;
        this.max = max;
        this.step = step;
        this.map = map;
    }

    @Override
    public SurfaceRules.Condition apply(SurfaceRules.Context context) {
        return new Test(context, min, max, step, map == 0 ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.OCEAN_FLOOR_WG);
    }

    private static final class Test implements SurfaceRules.Condition {
        private final SurfaceRules.Context context;
        private final int min, max, step;
        private final Heightmap.Types type;
        private int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        private boolean last;

        Test(SurfaceRules.Context context, int min, int max, int step, Heightmap.Types type) {
            this.context = context;
            this.min = min;
            this.max = max;
            this.step = step;
            this.type = type;
        }

        @Override
        public boolean m_183475_() {
            int x = context.f_189546_, z = context.f_189547_;
            if (x != lastX || z != lastZ) {
                ChunkAccess chunk = context.f_189540_;
                int lx = x & 15, lz = z & 15;
                int here = chunk.m_5885_(type, lx, lz);
                int w = chunk.m_5885_(type, Math.max(lx - step, 0), lz), e = chunk.m_5885_(type, Math.min(lx + step, 15), lz);
                int n = chunk.m_5885_(type, lx, Math.max(lz - step, 0)), s = chunk.m_5885_(type, lx, Math.min(lz + step, 15));
                int drop = Math.max(Math.max(Math.abs(here - w), Math.abs(here - e)), Math.max(Math.abs(here - n), Math.abs(here - s)));
                last = drop >= min && drop <= max;
                lastX = x;
                lastZ = z;
            }
            return last;
        }
    }

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> m_213794_() {
        return CODEC;
    }
}
