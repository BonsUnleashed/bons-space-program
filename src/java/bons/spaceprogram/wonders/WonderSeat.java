package bons.spaceprogram.wonders;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Where a wonder stands (2.11.0): its lowest corner in the world, or null when this start chunk has no good place. */
final class WonderSeat {
    /** Chunks around the start chunk that structure references reach. */
    private static final int REACH = 8;

    private WonderSeat() {
    }

    // ---------------------------------------------------------------- afloat

    static BlockPos space(WonderStructure w, Structure.GenerationContext context, Rotation rotation) {
        ChunkPos chunk = context.f_226628_();
        WonderEcho.Plan plan = WonderEcho.plan(context.f_226622_(), context.f_226627_(), chunk.f_45578_, chunk.f_45579_);
        return plan == null ? null : centred(w, rotation, chunk, plan.y() - w.height() / 2);
    }

    static BlockPos sky(WonderStructure w, Structure.GenerationContext context, Rotation rotation) {
        int y = w.seat.yMin() + context.f_226626_().m_188503_(Math.max(1, w.seat.yMax() - w.seat.yMin() + 1));
        LevelHeightAccessor height = context.f_226629_();
        if (y < height.m_141937_() || y + w.height() > height.m_151558_()) {
            return null;
        }
        return centred(w, rotation, context.f_226628_(), y);
    }

    private static BlockPos centred(WonderStructure w, Rotation rotation, ChunkPos chunk, int y) {
        int nx = (Turn.swaps(rotation) ? w.depth() : w.width()) / 16;
        int nz = (Turn.swaps(rotation) ? w.width() : w.depth()) / 16;
        return new BlockPos((chunk.f_45578_ - nx / 2) * 16, y, (chunk.f_45579_ - nz / 2) * 16);
    }

    // ---------------------------------------------------------------- on the ground, under the ice

    /** Lazily sampled terrain at the middle of every chunk the wonder could reach. */
    private static final class Land {
        private final Structure.GenerationContext context;
        private final boolean ice;
        private final int[][] top = new int[2 * REACH + 1][2 * REACH + 1];      // MIN_VALUE + 1 = not asked yet
        private final int[][] floor = new int[2 * REACH + 1][2 * REACH + 1];

        Land(Structure.GenerationContext context, boolean ice) {
            this.context = context;
            this.ice = ice;
            for (int[] row : top) {
                Arrays.fill(row, Integer.MIN_VALUE + 1);
            }
        }

        /** Ground: the top solid block, MIN_VALUE under fluid or over a void. Ice: the lowest ice block over water. */
        int at(int dx, int dz) {
            int v = top[dx + REACH][dz + REACH];
            if (v == Integer.MIN_VALUE + 1) {
                v = top[dx + REACH][dz + REACH] = sample(dx, dz);
            }
            return v;
        }

        /** Ice only: the sea floor under {@link #at}. */
        int floor(int dx, int dz) {
            at(dx, dz);
            return floor[dx + REACH][dz + REACH];
        }

        private int sample(int dx, int dz) {
            ChunkPos chunk = context.f_226628_();
            LevelHeightAccessor height = context.f_226629_();
            NoiseColumn column = context.f_226622_().m_214184_(chunk.m_45604_() + dx * 16 + 8, chunk.m_45605_() + dz * 16 + 8, height,
                    context.f_226624_());
            int y = height.m_151558_() - 1;
            int low = height.m_141937_();
            while (y > low && column.m_183556_(y).m_60795_()) {
                y--;
            }
            if (y <= low || !column.m_183556_(y).m_60819_().m_76178_()) {
                return Integer.MIN_VALUE;                 // a void, or open water, acid, lava
            }
            if (!ice) {
                return y;
            }
            while (y > low && solid(column.m_183556_(y))) {
                y--;
            }
            if (column.m_183556_(y).m_60819_().m_76178_()) {
                return Integer.MIN_VALUE;                 // no sea under this ice
            }
            int under = y + 1;
            while (y > low && !solid(column.m_183556_(y))) {
                y--;
            }
            floor[dx + REACH][dz + REACH] = y;
            return under;
        }

        private static boolean solid(BlockState s) {
            return !s.m_60795_() && s.m_60819_().m_76178_();
        }
    }

    static BlockPos ground(WonderStructure w, Structure.GenerationContext context, Rotation rotation) {
        Land land = new Land(context, false);
        ChunkPos chunk = context.f_226628_();
        int[][] feet = tiles(w, rotation, true);
        int[] best = null;
        int bestRelief = Integer.MAX_VALUE;
        for (int[] o : offsets(w, rotation)) {
            int[] h = new int[feet.length];
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            boolean ok = true;
            for (int i = 0; i < feet.length && ok; i++) {
                h[i] = land.at(o[0] + feet[i][0], o[1] + feet[i][1]);
                if (h[i] == Integer.MIN_VALUE) {
                    ok = false;
                } else {
                    low = Math.min(low, h[i]);
                    high = Math.max(high, h[i]);
                    ok = high - low < Math.min(bestRelief, w.seat.maxRelief() + 1);
                }
            }
            if (!ok) {
                continue;
            }
            Arrays.sort(h);
            bestRelief = high - low;
            best = new int[]{o[0], o[1], h[h.length / 2]};
            if (bestRelief <= w.seat.maxRelief() / 3) {   // flat enough: no need to look further away
                break;
            }
        }
        if (best == null) {
            return null;
        }
        return new BlockPos((chunk.f_45578_ + best[0]) * 16, best[2] - w.shape.ground(), (chunk.f_45579_ + best[1]) * 16);
    }

    /**
     * Hung from an ice shell: the ground layer of the model (its ceiling) goes to the underside, or up to 12 blocks into the
     * ice where the sea below is too shallow for the middle of it. clear_below = the model layer that must stay above the
     * sea floor under the middle tiles; a tile that starts higher up only needs its own lowest layer clear.
     */
    static BlockPos ice(WonderStructure w, Structure.GenerationContext context, Rotation rotation) {
        Land land = new Land(context, true);
        ChunkPos chunk = context.f_226628_();
        int[][] all = tiles(w, rotation, false);
        int nx = (Turn.swaps(rotation) ? w.depth() : w.width()) / 16;
        int nz = (Turn.swaps(rotation) ? w.width() : w.depth()) / 16;
        for (int[] o : offsets(w, rotation)) {
            int open = 0;
            int need = Integer.MIN_VALUE;                 // the lowest height for layer 0 that keeps the middle off the sea floor
            int[] under = new int[all.length];
            int n = 0;
            boolean ok = true;
            for (int[] t : all) {
                int u = land.at(o[0] + t[0], o[1] + t[1]);
                boolean middle = Math.abs(2 * t[0] + 1 - nx) <= 3 && Math.abs(2 * t[1] + 1 - nz) <= 3;
                if (u == Integer.MIN_VALUE) {
                    open++;
                    if (middle || open * 8 > all.length) {
                        ok = false;
                        break;
                    }
                    continue;
                }
                under[n++] = u;
                if (middle) {
                    need = Math.max(need, land.floor(o[0] + t[0], o[1] + t[1]) + 2 - Math.max(w.seat.clearBelow(), t[2] - 1));
                }
            }
            if (!ok || n == 0) {
                continue;
            }
            Arrays.sort(under, 0, n);
            int y = under[n / 2] - w.shape.ground();
            int lift = Math.max(0, need - y);
            if (lift <= 12) {
                return new BlockPos((chunk.f_45578_ + o[0]) * 16, y + lift, (chunk.f_45579_ + o[1]) * 16);
            }
        }
        return null;
    }

    /** The wonder's tiles after rotation (x, z, lowest layer); {@code feet} = only those that stand on the ground. */
    private static int[][] tiles(WonderStructure w, Rotation rotation, boolean feet) {
        int nx = w.width() / 16;
        int nz = w.depth() / 16;
        return w.shape.tiles().stream().filter(t -> !feet || t.size() < 5 || t.get(4) == 1)
                .map(t -> new int[]{Turn.x(rotation, t.get(0), t.get(1), nx, nz), Turn.z(rotation, t.get(0), t.get(1), nx, nz), t.get(2)})
                .toArray(int[][]::new);
    }

    /** Every place (in chunks from the start chunk) that keeps all pieces within reach, the most central first. */
    private static int[][] offsets(WonderStructure w, Rotation rotation) {
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (int[] t : tiles(w, rotation, false)) {
            x0 = Math.min(x0, t[0]);
            z0 = Math.min(z0, t[1]);
            x1 = Math.max(x1, t[0]);
            z1 = Math.max(z1, t[1]);
        }
        double cx = (x0 + x1) / 2.0;
        double cz = (z0 + z1) / 2.0;
        List<int[]> out = new java.util.ArrayList<>();
        for (int x = -REACH - x0; x <= REACH - x1; x++) {
            for (int z = -REACH - z0; z <= REACH - z1; z++) {
                out.add(new int[]{x, z});
            }
        }
        out.sort(java.util.Comparator.comparingDouble(o -> (o[0] + cx) * (o[0] + cx) + (o[1] + cz) * (o[1] + cz)));
        return out.toArray(new int[0][]);
    }
}
