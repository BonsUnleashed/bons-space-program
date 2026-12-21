package bons.spaceprogram.living;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * bons_space_program:shelf_stair (2.6.18, space sweep 7 A16 a): bracket fungi winding up a pillar or a hall wall, one
 * block higher and one block along at every step, so a player can climb them. From the origin (a floor position) it
 * looks up to 4 blocks out in the four directions for a wall, then walks: along the wall; round a pillar's outer corner
 * (the wall turns away: the path turns with it, a spiral); turning off an inner corner (the path meets a wall). It stops
 * after the drawn number of steps, at a gap it cannot follow, or 12 blocks from the origin (inside the region a feature
 * may write). Breaks where a shelf would not have its wall: the "broken spirals" of the plan.
 */
public class ShelfStairFeature extends Feature<ShelfStairFeature.Config> {
    public ShelfStairFeature(Codec<Config> codec) {
        super(codec);
    }

    public static final class Config implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.f_61039_.fieldOf("shelf").forGetter((Config c) -> c.shelf),
                IntProvider.m_146545_(1, 64).fieldOf("steps").forGetter((Config c) -> c.steps)
        ).apply(i, Config::new));

        public final BlockState shelf;
        public final IntProvider steps;

        public Config(BlockState shelf, IntProvider steps) {
            this.shelf = shelf;
            this.steps = steps;
        }
    }

    private static boolean wallAt(WorldGenLevel level, BlockPos pos, Direction toWall) {
        BlockPos w = pos.m_121945_(toWall);
        return level.m_8055_(w).m_60783_(level, w, toWall.m_122424_());
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.m_159774_();
        RandomSource random = context.m_225041_();
        BlockPos origin = context.m_159777_();
        Config c = context.m_159778_();
        // find a wall next to an open cell, nearest first, the four directions in a random order
        Direction toWall = null;
        BlockPos at = null;
        int first = random.m_188503_(4);
        search:
        for (int d = 0; d < 4; d++) {
            for (int k = 0; k < 4; k++) {
                Direction dir = Direction.m_122407_((first + k) & 3);
                BlockPos p = origin.m_5484_(dir, d);
                if (level.m_46859_(p) && wallAt(level, p, dir)) {
                    toWall = dir;
                    at = p;
                    break search;
                }
            }
        }
        if (toWall == null) {
            return false;
        }
        Direction travel = random.m_188499_() ? toWall.m_122427_() : toWall.m_122428_();
        int steps = c.steps.m_214085_(random);
        int placed = 0;
        BlockPos p = at;
        for (int s = 0; s < steps; s++) {
            if (Math.abs(p.m_123341_() - origin.m_123341_()) > 12 || Math.abs(p.m_123343_() - origin.m_123343_()) > 12
                    || p.m_123342_() >= level.m_151558_() - 1) {
                break;
            }
            if (level.m_46859_(p) && wallAt(level, p, toWall)) {
                level.m_7731_(p, c.shelf.m_61124_(HorizontalDirectionalBlock.f_54117_, toWall.m_122424_()), 2);
                placed++;
            }
            BlockPos next = p.m_7494_().m_121945_(travel);
            if (!level.m_46859_(next)) {
                // an inner corner: a wall across the path; it becomes the wall, the path turns away from the old one
                Direction turned = toWall.m_122424_();
                toWall = travel;
                travel = turned;
                p = p.m_7494_();
            } else if (!wallAt(level, next, toWall)) {
                // an outer corner: the wall ends; step round it (spiral round a pillar)
                BlockPos round = next.m_121945_(toWall);
                Direction turned = travel.m_122424_();
                if (!level.m_46859_(round) || !wallAt(level, round, turned)) {
                    break;                                 // a gap the stair cannot follow
                }
                travel = toWall;
                toWall = turned;
                p = round;
            } else {
                p = next;
            }
        }
        return placed > 0;
    }
}
