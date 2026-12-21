package bons.spaceprogram.living;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.material.FluidState;

/**
 * bons_space_program:waterline_rings (2.6.18, HO9 on the Brine Sea): rings of floating mats round what stands in a
 * sea at one waterline: islands, HO6's rock pillars, the salt flats' and the shelf's edge, the dyke's sea side.
 *
 * <p>One pass per chunk, no random numbers: the result depends only on the blocks, the same seed always gives the
 * same rings. The mat layer is {@code y} (the first air layer over the water; the water's top block is {@code y - 1}).
 * A column of the chunk being decorated gets a mat when
 * <ul>
 * <li>its block at {@code y} is air and its block at {@code y - 1} holds a water source (a {@link LivingPadBlock}
 *     floats on it),</li>
 * <li>that water belongs to a 4-connected water area of at least {@code min_body} blocks inside the chunk and
 *     {@code rings + 1} blocks round it (the sea, not a puddle a lake feature left on a dry floor or beyond the dyke),
 *     and</li>
 * <li>land lies within {@code rings + 0.5} blocks at {@code y - 1}: a block holding no water with at least two of its
 *     four neighbours holding none either. So coasts, islands and rock pillars (terrain, present in every neighbour
 *     chunk when this one is decorated) are followed, a lone block in the water (a salt pillar's calcite column, which
 *     a neighbour chunk's feature may place after this chunk's rings) is not: every ring is whole across chunk
 *     borders.</li>
 * </ul>
 * The nearest such land picks the mat: distance d between block centres with k - 0.5 < d <= k + 0.5 gives
 * {@code mats[k - 1]} (k = 1 touches the land). Farther out: nothing (open water stays open). Nothing lies on dry
 * rock (no water under it) and nothing on the vents' side of the dyke (no water at that level there).
 *
 * <p>Reads the fluid of (16 + 2 (rings + 1))^2 blocks at {@code y - 1} (676 for four rings) and the block at
 * {@code y} only where a mat is due; writes only inside its own chunk. Placed once per chunk (no placement modifiers:
 * the origin is the chunk's corner) in the chunks whose 3 x 3 neighbourhood holds the biome it is added to.
 */
public class WaterlineRingsFeature extends Feature<WaterlineRingsFeature.Config> {
    private static final int MAX_RINGS = 8;

    public WaterlineRingsFeature(Codec<Config> codec) {
        super(codec);
    }

    public static final class Config implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.f_61039_.listOf().fieldOf("mats").forGetter((Config c) -> c.mats),
                Codec.intRange(-2032, 2031).fieldOf("y").forGetter((Config c) -> c.y),
                Codec.intRange(1, 1024).optionalFieldOf("min_body", 40).forGetter((Config c) -> c.minBody)
        ).apply(i, Config::new));

        public final List<BlockState> mats;
        public final int y;
        public final int minBody;
        /** offsets (dx, dz, ring) with 0.5 < distance <= rings + 0.5, nearest first */
        final int[] offsets;

        public Config(List<BlockState> mats, int y, int minBody) {
            this.mats = mats;
            this.y = y;
            this.minBody = minBody;
            int n = Math.min(mats.size(), MAX_RINGS);
            List<int[]> list = new ArrayList<>();
            for (int dx = -n - 1; dx <= n + 1; dx++) {
                for (int dz = -n - 1; dz <= n + 1; dz++) {
                    int d2 = dx * dx + dz * dz;
                    double d = Math.sqrt(d2);
                    if (d > 0.5 && d <= n + 0.5) {
                        list.add(new int[] {dx, dz, (int) Math.ceil(d - 0.5), d2});
                    }
                }
            }
            list.sort((a, b) -> a[3] != b[3] ? Integer.compare(a[3], b[3])
                    : a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
            offsets = new int[list.size() * 3];
            for (int k = 0; k < list.size(); k++) {
                offsets[3 * k] = list.get(k)[0];
                offsets[3 * k + 1] = list.get(k)[1];
                offsets[3 * k + 2] = list.get(k)[2];
            }
        }
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.m_159774_();
        Config c = context.m_159778_();
        BlockPos origin = context.m_159777_();
        int n = Math.min(c.mats.size(), MAX_RINGS);
        if (n == 0) {
            return false;
        }
        int m = n + 1;                             // the rings' reach + 1 for the land rule
        int w = 16 + 2 * m;
        int x0 = (origin.m_123341_() & ~15) - m;   // the window's corner
        int z0 = (origin.m_123343_() & ~15) - m;
        int y = c.y;
        // 0 = no water at y - 1, 1 = water, 2 = a water source (a mat can float on it)
        byte[] cell = new byte[w * w];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean core = false;
        for (int dz = 0; dz < w; dz++) {
            for (int dx = 0; dx < w; dx++) {
                FluidState f = level.m_6425_(p.m_122178_(x0 + dx, y - 1, z0 + dz));
                if (f.m_205070_(FluidTags.f_13131_)) {
                    boolean source = f.m_76170_();
                    cell[dz * w + dx] = (byte) (source ? 2 : 1);
                    if (source && dx >= m && dx < m + 16 && dz >= m && dz < m + 16) {
                        core = true;
                    }
                }
            }
        }
        if (!core) {
            return false;
        }
        // land the rings follow: no water, and none in at least two of the four neighbours
        boolean[] land = new boolean[w * w];
        boolean anyLand = false;
        for (int dz = 1; dz < w - 1; dz++) {
            for (int dx = 1; dx < w - 1; dx++) {
                int i = dz * w + dx;
                if (cell[i] == 0) {
                    int k = (cell[i - 1] == 0 ? 1 : 0) + (cell[i + 1] == 0 ? 1 : 0)
                            + (cell[i - w] == 0 ? 1 : 0) + (cell[i + w] == 0 ? 1 : 0);
                    if (k >= 2) {
                        land[i] = true;
                        anyLand = true;
                    }
                }
            }
        }
        if (!anyLand) {
            return false;                          // open water all round
        }
        // the window's water areas (4-connected) and their sizes
        int[] area = new int[w * w];
        int[] size = new int[w * w + 1];
        int[] queue = new int[w * w];
        int areas = 0;
        for (int i = 0; i < w * w; i++) {
            if (cell[i] == 0 || area[i] != 0) {
                continue;
            }
            areas++;
            int head = 0;
            int tail = 0;
            queue[tail++] = i;
            area[i] = areas;
            while (head < tail) {
                int j = queue[head++];
                int jx = j % w;
                int jz = j / w;
                if (jx > 0 && cell[j - 1] != 0 && area[j - 1] == 0) {
                    area[j - 1] = areas;
                    queue[tail++] = j - 1;
                }
                if (jx < w - 1 && cell[j + 1] != 0 && area[j + 1] == 0) {
                    area[j + 1] = areas;
                    queue[tail++] = j + 1;
                }
                if (jz > 0 && cell[j - w] != 0 && area[j - w] == 0) {
                    area[j - w] = areas;
                    queue[tail++] = j - w;
                }
                if (jz < w - 1 && cell[j + w] != 0 && area[j + w] == 0) {
                    area[j + w] = areas;
                    queue[tail++] = j + w;
                }
            }
            size[areas] = tail;
        }
        boolean placed = false;
        int[] off = c.offsets;
        for (int dz = m; dz < m + 16; dz++) {
            for (int dx = m; dx < m + 16; dx++) {
                int i = dz * w + dx;
                if (cell[i] != 2 || size[area[i]] < c.minBody) {
                    continue;
                }
                int ring = 0;
                for (int k = 0; k < off.length; k += 3) {
                    if (land[i + off[k + 1] * w + off[k]]) {
                        ring = off[k + 2];
                        break;
                    }
                }
                if (ring == 0) {
                    continue;                      // open water: no land within reach
                }
                p.m_122178_(x0 + dx, y, z0 + dz);
                if (!level.m_8055_(p).m_60795_()) {
                    continue;                      // no air over the water here (or something already there)
                }
                level.m_7731_(p, c.mats.get(ring - 1), 2);
                placed = true;
            }
        }
        return placed;
    }
}
