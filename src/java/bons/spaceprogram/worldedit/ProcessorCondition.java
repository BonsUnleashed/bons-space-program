package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The test of a {@link ConditionProcessor}. Ported from Lithostitched 1.4.11's ProcessorCondition (Copyright (c) 2023
 * Apollo, MIT License: NOTICE.txt); the one type our data uses, {@code bons_space_program:matching_blocks}.
 */
public interface ProcessorCondition {
    Map<String, Supplier<Codec<? extends ProcessorCondition>>> TYPES = Map.of(
            "bons_space_program:matching_blocks", () -> MatchingBlocks.CODEC.codec());

    Codec<ProcessorCondition> CODEC = Codecs.dispatch("type", "processor condition", TYPES, ProcessorCondition::type);

    boolean test(WorldGenLevel level, Data data, StructurePlaceSettings settings, RandomSource random);

    String type();

    /** The position, pivot, the template block as processed so far ("relative") and the block already in the world there. */
    record Data(BlockPos pos, BlockPos pivot, StructureTemplate.StructureBlockInfo relative, StructureTemplate.StructureBlockInfo absolute) {
    }

    /** Which block is tested: the template's (input, the default) or the world's at that spot (location). */
    enum BlockType implements StringRepresentable {
        INPUT("input"),
        LOCATION("location");

        static final Codec<BlockType> CODEC = StringRepresentable.m_216439_(BlockType::values);
        private final String name;

        BlockType(String name) {
            this.name = name;
        }

        BlockState state(Data data) {
            return this == INPUT ? data.relative().f_74676_() : data.absolute().f_74676_();
        }

        @Override
        public String m_7912_() {
            return this.name;
        }
    }

    /**
     * The tested block is one of "blocks" (an id, a list or a #tag). Lithostitched's optional "properties" matcher is
     * not ported (our data never uses it).
     */
    record MatchingBlocks(HolderSet<Block> blocks, BlockType matchType) implements ProcessorCondition {
        static final MapCodec<MatchingBlocks> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RegistryCodecs.m_206277_(Registries.f_256747_).fieldOf("blocks").forGetter(MatchingBlocks::blocks),
                BlockType.CODEC.fieldOf("match_type").orElse(BlockType.INPUT).forGetter(MatchingBlocks::matchType)
        ).apply(i, MatchingBlocks::new));

        @Override
        public boolean test(WorldGenLevel level, Data data, StructurePlaceSettings settings, RandomSource random) {
            return this.matchType.state(data).m_204341_(this.blocks);
        }

        @Override
        public String type() {
            return "bons_space_program:matching_blocks";
        }
    }
}
