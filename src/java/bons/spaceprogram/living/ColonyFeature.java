package bons.spaceprogram.living;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;

/**
 * bons_space_program:colony (2.6.18, space sweep 7 JU7 and A16 d): a spore colony that carries its own tassels.
 *
 * <p>First the colony itself: vanilla's ore feature grown into air (the 2.6.17 colony was exactly that configured feature,
 * so with blobs = 1 the same random draws give the same blob, block for block). Then every colony block with open air
 * below it gets, by chance, a hanging strand of tassel fibre (a column of {@code strand} ending in {@code strand_tip},
 * cut short where it meets anything but air) or a flat tassel face ({@code face}, a ceiling lichen). Sky reefs use the
 * same feature with several blobs spread round the origin and long strands: tassel curtains.
 *
 * <p>Generation only: no block entity, no tick. Reads one box round the blob(s) once.
 */
public class ColonyFeature extends Feature<ColonyFeature.Config> {
    public ColonyFeature(Codec<Config> codec) {
        super(codec);
    }

    public static final class Config implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.f_61039_.fieldOf("state").forGetter((Config c) -> c.state),
                Codec.intRange(1, 64).fieldOf("size").forGetter((Config c) -> c.size),
                IntProvider.m_146545_(1, 12).optionalFieldOf("blobs", (IntProvider) ConstantInt.m_146483_(1))
                        .forGetter((Config c) -> c.blobs),
                Codec.intRange(0, 16).optionalFieldOf("spread", 0).forGetter((Config c) -> c.spread),
                Codec.intRange(0, 8).optionalFieldOf("vertical_spread", 0).forGetter((Config c) -> c.verticalSpread),
                BlockState.f_61039_.optionalFieldOf("strand").forGetter((Config c) -> c.strand),
                BlockState.f_61039_.optionalFieldOf("strand_tip").forGetter((Config c) -> c.strandTip),
                Codec.floatRange(0.0F, 1.0F).optionalFieldOf("strand_chance", 0.0F).forGetter((Config c) -> c.strandChance),
                IntProvider.m_146545_(1, 64).optionalFieldOf("strand_length", (IntProvider) ConstantInt.m_146483_(3))
                        .forGetter((Config c) -> c.strandLength),
                BlockState.f_61039_.optionalFieldOf("face").forGetter((Config c) -> c.face),
                Codec.floatRange(0.0F, 1.0F).optionalFieldOf("face_chance", 0.0F).forGetter((Config c) -> c.faceChance)
        ).apply(i, Config::new));

        public final BlockState state;
        public final int size;
        public final IntProvider blobs;
        public final int spread;
        public final int verticalSpread;
        public final Optional<BlockState> strand;
        public final Optional<BlockState> strandTip;
        public final float strandChance;
        public final IntProvider strandLength;
        public final Optional<BlockState> face;
        public final float faceChance;

        public Config(BlockState state, int size, IntProvider blobs, int spread, int verticalSpread, Optional<BlockState> strand,
                      Optional<BlockState> strandTip, float strandChance, IntProvider strandLength, Optional<BlockState> face,
                      float faceChance) {
            this.state = state;
            this.size = size;
            this.blobs = blobs;
            this.spread = spread;
            this.verticalSpread = verticalSpread;
            this.strand = strand;
            this.strandTip = strandTip;
            this.strandChance = strandChance;
            this.strandLength = strandLength;
            this.face = face;
            this.faceChance = faceChance;
        }
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.m_159774_();
        RandomSource random = context.m_225041_();
        BlockPos origin = context.m_159777_();
        ChunkGenerator generator = context.m_159775_();
        Config c = context.m_159778_();
        OreConfiguration ore = new OreConfiguration(
                List.of(OreConfiguration.m_161021_(new BlockMatchTest(Blocks.f_50016_), c.state)), c.size, 0.0F);
        // the box vanilla's ore feature writes into, round each blob centre (OreFeature.place: ceil(size / 8) + i)
        int reach = Mth.m_14167_(c.size / 8.0F) + Mth.m_14167_((c.size / 16.0F * 2.0F + 1.0F) / 2.0F) + 1;
        int count = c.blobs.m_214085_(random);          // ConstantInt draws nothing: the plain colony stays seed-identical
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        boolean placed = false;
        for (int b = 0; b < count; b++) {
            BlockPos at = origin;
            if (b > 0) {
                int dx = c.spread > 0 ? random.m_188503_(2 * c.spread + 1) - c.spread : 0;
                int dy = c.verticalSpread > 0 ? random.m_188503_(2 * c.verticalSpread + 1) - c.verticalSpread : 0;
                int dz = c.spread > 0 ? random.m_188503_(2 * c.spread + 1) - c.spread : 0;
                at = origin.m_7918_(dx, dy, dz);
            }
            // Feature.place(config, level, generator, random, pos): the path ConfiguredFeature.place takes (ensureCanWrite)
            // 2.14.0: vanilla ore's own blocks, and the height maps know the reef (BoulderFeature)
            if (LivingFeatures.BOULDER.m_225028_(ore, level, generator, random, at)) {
                placed = true;
                minX = Math.min(minX, at.m_123341_() - reach);
                maxX = Math.max(maxX, at.m_123341_() + reach);
                minY = Math.min(minY, at.m_123342_() - reach - 3);
                maxY = Math.max(maxY, at.m_123342_() + reach + 3);
                minZ = Math.min(minZ, at.m_123343_() - reach);
                maxZ = Math.max(maxZ, at.m_123343_() + reach);
            }
        }
        if (!placed || (c.strand.isEmpty() && c.face.isEmpty())) {
            return placed;
        }
        minY = Math.max(minY, level.m_141937_() + 1);
        maxY = Math.min(maxY, level.m_151558_() - 1);
        // only what this chunk may write: a neighbour's colony can touch the edge of the box two chunks away (2.11.0)
        int chunkX = origin.m_123341_() & ~15;
        int chunkZ = origin.m_123343_() & ~15;
        minX = Math.max(minX, chunkX - 16);
        maxX = Math.min(maxX, chunkX + 31);
        minZ = Math.max(minZ, chunkZ - 16);
        maxZ = Math.min(maxZ, chunkZ + 31);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = maxY; y >= minY; y--) {
                    pos.m_122178_(x, y, z);
                    if (!level.m_8055_(pos).m_60713_(c.state.m_60734_())) {
                        continue;
                    }
                    below.m_122178_(x, y - 1, z);
                    if (!level.m_8055_(below).m_60795_()) {
                        continue;
                    }
                    float roll = random.m_188501_();
                    if (c.strand.isPresent() && roll < c.strandChance) {
                        hang(level, random, c, below);
                    } else if (c.face.isPresent() && roll < c.strandChance + c.faceChance) {
                        level.m_7731_(below, c.face.get(), 2);
                    }
                }
            }
        }
        return true;
    }

    /** A strand straight down from {@code top}: body blocks, then the tip; shortened to the open air below. */
    private static void hang(WorldGenLevel level, RandomSource random, Config c, BlockPos top) {
        int length = c.strandLength.m_214085_(random);
        BlockPos.MutableBlockPos p = top.m_122032_();
        int free = 0;
        while (free < length && p.m_123342_() > level.m_141937_() && level.m_8055_(p).m_60795_()) {
            free++;
            p.m_122173_(net.minecraft.core.Direction.DOWN);
        }
        if (free == 0) {
            return;
        }
        BlockState body = c.strand.get();
        BlockState tip = c.strandTip.orElse(body);
        p.m_122190_(top);
        for (int n = 0; n < free; n++) {
            level.m_7731_(p, n == free - 1 ? tip : body, 2);
            p.m_122173_(net.minecraft.core.Direction.DOWN);
        }
    }
}
