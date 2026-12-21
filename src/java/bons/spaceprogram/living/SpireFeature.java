package bons.spaceprogram.living;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * bons_space_program:spire (2.6.18, space sweep 7 A16 e): a filament of full blocks rising from the ground and leaning
 * the SAME way everywhere (the configured direction), as if combed by a field: J-1900's ferro spires. The column steps
 * one block towards {@code direction} every 1 / lean blocks of height and ends in {@code tip} blocks. It stops early at
 * anything that is not air. Full blocks, so Distant Horizons draws the fields.
 */
public class SpireFeature extends Feature<SpireFeature.Config> {
    public SpireFeature(Codec<Config> codec) {
        super(codec);
    }

    public static final class Config implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.f_61039_.fieldOf("body").forGetter((Config c) -> c.body),
                BlockState.f_61039_.fieldOf("tip").forGetter((Config c) -> c.tip),
                IntProvider.m_146545_(2, 64).fieldOf("height").forGetter((Config c) -> c.height),
                Codec.intRange(1, 4).fieldOf("tip_length").forGetter((Config c) -> c.tipLength),
                Codec.floatRange(0.0F, 1.0F).fieldOf("lean").forGetter((Config c) -> c.lean),
                Direction.f_175356_.fieldOf("direction").forGetter((Config c) -> c.direction)
        ).apply(i, Config::new));

        public final BlockState body;
        public final BlockState tip;
        public final IntProvider height;
        public final int tipLength;
        public final float lean;
        public final Direction direction;

        public Config(BlockState body, BlockState tip, IntProvider height, int tipLength, float lean, Direction direction) {
            this.body = body;
            this.tip = tip;
            this.height = height;
            this.tipLength = tipLength;
            this.lean = lean;
            this.direction = direction;
        }
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.m_159774_();
        RandomSource random = context.m_225041_();
        BlockPos origin = context.m_159777_();
        Config c = context.m_159778_();
        BlockPos below = origin.m_7495_();
        if (!level.m_8055_(below).m_60783_(level, below, Direction.UP)) {
            return false;
        }
        int h = c.height.m_214085_(random);
        // a little jitter in the lean per spire keeps a field from looking ruled, the direction is the field's
        float lean = c.lean * (0.85F + random.m_188501_() * 0.3F);
        int dx = c.direction.m_122429_(), dz = c.direction.m_122431_();
        int free = 0;                                  // first the open height, so a short spire still ends in its tip
        while (free < h) {
            int shift = (int) Math.floor(free * lean);
            BlockPos p = origin.m_7918_(dx * shift, free, dz * shift);
            if (p.m_123342_() >= level.m_151558_() - 1 || !level.m_46859_(p)) {
                break;
            }
            free++;
        }
        if (free < 3) {
            return false;
        }
        for (int i = 0; i < free; i++) {
            int shift = (int) Math.floor(i * lean);
            level.m_7731_(origin.m_7918_(dx * shift, i, dz * shift), i >= free - c.tipLength ? c.tip : c.body, 2);
        }
        return true;
    }
}
