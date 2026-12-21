package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/**
 * The placement conditions of {@link DelegatingStructure}. Ported from Lithostitched 1.4.11's AllOf, Not, Grid, InBiome,
 * HeightFilter and SampleDensity placement conditions (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt); fields,
 * defaults and arithmetic are theirs, so the same data places the same structures.
 */
final class Conditions {
    private Conditions() {
    }

    /** All conditions hold (in order, stopping at the first that fails). */
    record AllOf(List<PlacementCondition> conditions) implements PlacementCondition {
        static final MapCodec<AllOf> CODEC = PlacementCondition.BASE_CODEC.listOf().fieldOf("conditions").xmap(AllOf::new, AllOf::conditions);

        AllOf {
            conditions = new ArrayList<>(conditions);
        }

        @Override
        public boolean test(Context context, BlockPos pos) {
            for (PlacementCondition condition : this.conditions) {
                if (!condition.test(context, pos)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public String type() {
            return "bons_space_program:all_of";
        }
    }

    record Not(PlacementCondition condition) implements PlacementCondition {
        static final MapCodec<Not> CODEC = PlacementCondition.BASE_CODEC.fieldOf("condition").xmap(Not::new, Not::condition);

        @Override
        public boolean test(Context context, BlockPos pos) {
            return !this.condition.test(context, pos);
        }

        @Override
        public String type() {
            return "bons_space_program:not";
        }
    }

    /**
     * Counts the points of a square grid around the position (radius, step "distance_between_points", at the position's
     * y) where the condition holds; true when the count is in "allowed_count" (an int or [min, max]).
     */
    record Grid(int radius, int distBetweenPoints, PlacementCondition condition, InclusiveRange<Integer> allowedCount) implements PlacementCondition {
        static final MapCodec<Grid> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ExtraCodecs.f_144629_.fieldOf("radius").forGetter(Grid::radius),
                Codec.intRange(4, 1024).fieldOf("distance_between_points").forGetter(Grid::distBetweenPoints),
                PlacementCondition.BASE_CODEC.fieldOf("condition").forGetter(Grid::condition),
                InclusiveRange.f_184562_.fieldOf("allowed_count").forGetter(Grid::allowedCount)
        ).apply(i, Grid::new));

        @Override
        public boolean test(Context context, BlockPos pos) {
            int count = 0;
            int max = this.allowedCount.f_184564_();
            for (int x = pos.m_123341_() - this.radius; x <= pos.m_123341_() + this.radius; x += this.distBetweenPoints) {
                for (int z = pos.m_123343_() - this.radius; z <= pos.m_123343_() + this.radius; z += this.distBetweenPoints) {
                    if (this.condition.test(context, new BlockPos(x, pos.m_123342_(), z))) {
                        count++;
                        if (max < count) {
                            return false;
                        }
                    }
                }
            }
            return this.allowedCount.m_184578_(count);
        }

        @Override
        public String type() {
            return "bons_space_program:grid";
        }
    }

    /** The biome at the position (the biome source's noise biome, as structures see it) is one of "biomes". */
    record InBiome(HolderSet<Biome> biomes) implements PlacementCondition {
        static final MapCodec<InBiome> CODEC = Biome.f_47432_.fieldOf("biomes").xmap(InBiome::new, InBiome::biomes);

        @Override
        public boolean test(Context context, BlockPos pos) {
            Holder<Biome> biome = context.biomeSource().m_203407_(QuartPos.m_175400_(pos.m_123341_()), QuartPos.m_175400_(pos.m_123342_()),
                    QuartPos.m_175400_(pos.m_123343_()), context.randomState().m_224579_());
            return this.biomes.m_203333_(biome);
        }

        @Override
        public String type() {
            return "bons_space_program:in_biome";
        }
    }

    /**
     * The position's y (no heightmap), the heightmap's height (range_type absolute) or the position's y minus it
     * (heightmap_relative) lies in "permitted_range".
     */
    record HeightFilter(RangeType rangeType, Optional<Heightmap.Types> heightmap, InclusiveRange<Integer> permittedRange) implements PlacementCondition {
        static final MapCodec<HeightFilter> CODEC = RecordCodecBuilder.<HeightFilter>mapCodec(i -> i.group(
                RangeType.CODEC.fieldOf("range_type").forGetter(HeightFilter::rangeType),
                Heightmap.Types.f_64274_.optionalFieldOf("heightmap").forGetter(HeightFilter::heightmap),
                InclusiveRange.f_184562_.fieldOf("permitted_range").forGetter(HeightFilter::permittedRange)
        ).apply(i, HeightFilter::new)).flatXmap(HeightFilter::validate, HeightFilter::validate);

        private DataResult<HeightFilter> validate() {
            if (this.rangeType == RangeType.HEIGHTMAP_RELATIVE && this.heightmap.isEmpty()) {
                return DataResult.error(() -> "Heightmap relative range type must be used with a heightmap");
            }
            return DataResult.success(this);
        }

        @Override
        public boolean test(Context context, BlockPos pos) {
            if (this.heightmap.isEmpty()) {
                return this.permittedRange.m_184578_(pos.m_123342_());
            }
            int heightmapY = context.generator().m_223221_(pos.m_123341_(), pos.m_123343_(), this.heightmap.get(), context.heightAccessor(),
                    context.randomState());
            int y = this.rangeType == RangeType.ABSOLUTE ? heightmapY : pos.m_123342_() - heightmapY;
            return this.permittedRange.m_184578_(y);
        }

        @Override
        public String type() {
            return "bons_space_program:height_filter";
        }

        enum RangeType implements StringRepresentable {
            ABSOLUTE("absolute"),
            HEIGHTMAP_RELATIVE("heightmap_relative");

            static final Codec<RangeType> CODEC = StringRepresentable.m_216439_(RangeType::values);
            private final String name;

            RangeType(String name) {
                this.name = name;
            }

            @Override
            public String m_7912_() {
                return this.name;
            }
        }
    }

    /**
     * The density function's value at the position, wired to this world's noises ({@link NoiseWiring}), lies in
     * [min_inclusive, max_inclusive] (either bound optional). False outside noise-based worlds.
     */
    record SampleDensity(Holder<DensityFunction> densityFunction, Optional<Double> minInclusive, Optional<Double> maxInclusive) implements PlacementCondition {
        static final MapCodec<SampleDensity> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                DensityFunction.f_208217_.fieldOf("density_function").forGetter(SampleDensity::densityFunction),
                Codec.DOUBLE.optionalFieldOf("min_inclusive").forGetter(SampleDensity::minInclusive),
                Codec.DOUBLE.optionalFieldOf("max_inclusive").forGetter(SampleDensity::maxInclusive)
        ).apply(i, SampleDensity::new));

        @Override
        public boolean test(Context context, BlockPos pos) {
            if (!(context.generator() instanceof NoiseBasedChunkGenerator generator)) {
                return false;
            }
            DensityFunction df = this.densityFunction.m_203334_().m_207456_(new NoiseWiring(context, generator.m_224341_().m_203334_()));
            double density = df.m_207386_(new DensityFunction.SinglePointContext(pos.m_123341_(), pos.m_123342_(), pos.m_123343_()));
            boolean min = this.minInclusive.isEmpty() || density >= this.minInclusive.get();
            boolean max = this.maxInclusive.isEmpty() || density <= this.maxInclusive.get();
            return min && max;
        }

        @Override
        public String type() {
            return "bons_space_program:sample_density";
        }
    }
}
