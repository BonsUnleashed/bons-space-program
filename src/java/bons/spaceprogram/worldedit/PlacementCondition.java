package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * A spawn condition of {@link DelegatingStructure}, tested at the structure's start position. Ported from Lithostitched
 * 1.4.11's PlacementCondition (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt): the six types our data uses (all_of,
 * not, grid, in_biome, height_filter, sample_density), same fields; a plain list of conditions means all_of.
 */
public interface PlacementCondition {
    Map<String, Supplier<Codec<? extends PlacementCondition>>> TYPES = Map.of(
            "bons_space_program:all_of", () -> Conditions.AllOf.CODEC.codec(),
            "bons_space_program:not", () -> Conditions.Not.CODEC.codec(),
            "bons_space_program:grid", () -> Conditions.Grid.CODEC.codec(),
            "bons_space_program:in_biome", () -> Conditions.InBiome.CODEC.codec(),
            "bons_space_program:height_filter", () -> Conditions.HeightFilter.CODEC.codec(),
            "bons_space_program:sample_density", () -> Conditions.SampleDensity.CODEC.codec());

    Codec<PlacementCondition> BASE_CODEC = Codecs.dispatch("type", "placement condition", TYPES, PlacementCondition::type);

    Codec<PlacementCondition> CODEC = Codecs.withAlternative(BASE_CODEC, BASE_CODEC.listOf(), Conditions.AllOf::new);

    boolean test(Context context, BlockPos pos);

    String type();

    record Context(RegistryAccess registries, ChunkGenerator generator, LevelHeightAccessor heightAccessor, RandomState randomState,
                   BiomeSource biomeSource, long seed) {
        static Context of(Structure.GenerationContext c) {
            return new Context(c.f_226621_(), c.f_226622_(), c.f_226629_(), c.f_226624_(), c.f_226623_(), c.f_226627_());
        }
    }
}
