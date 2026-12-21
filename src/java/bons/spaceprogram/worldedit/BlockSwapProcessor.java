package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * {@code bons_space_program:block_swap}: every block of a template whose id is a key of "blocks" becomes the block of
 * the value, keeping the properties both blocks have (stairs keep their facing). Ported from Lithostitched 1.4.11's
 * BlockSwapStructureProcessor (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt).
 */
public final class BlockSwapProcessor extends StructureProcessor {
    public static final Codec<BlockSwapProcessor> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(ResourceLocation.f_135803_, ResourceLocation.f_135803_).fieldOf("blocks").forGetter(p -> p.swaps)
    ).apply(i, BlockSwapProcessor::new));

    private final Map<ResourceLocation, ResourceLocation> swaps;

    public BlockSwapProcessor(Map<ResourceLocation, ResourceLocation> swaps) {
        this.swaps = swaps;
    }

    @Override
    public StructureTemplate.StructureBlockInfo m_7382_(LevelReader level, BlockPos pos, BlockPos pivot, StructureTemplate.StructureBlockInfo relative,
                                                        StructureTemplate.StructureBlockInfo current, StructurePlaceSettings settings) {
        Block block = current.f_74676_().m_60734_();
        ResourceLocation key = BuiltInRegistries.f_256975_.m_7981_(block);
        if (this.swaps.containsKey(key)) {
            return new StructureTemplate.StructureBlockInfo(current.f_74675_(),
                    BuiltInRegistries.f_256975_.m_7745_(this.swaps.get(key)).m_152465_(current.f_74676_()), current.f_74677_());
        }
        return current;
    }

    @Override
    protected StructureProcessorType<?> m_6953_() {
        return WorldEdits.BLOCK_SWAP.get();
    }
}
