package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.rule.blockentity.Passthrough;
import net.minecraft.world.level.levelgen.structure.templatesystem.rule.blockentity.RuleBlockEntityModifier;

/**
 * {@code bons_space_program:set_block}: the template block becomes the state provider's block, keeping the template
 * block's properties with "preserve_state" (default true), and its block entity data goes through "block_entity_modifier"
 * (e.g. minecraft:append_loot). The random is the world seed's positional random at the block (or the piece): the same
 * loot seeds as before. Ported from Lithostitched 1.4.11's SetBlockProcessor (Copyright (c) 2023 Apollo, MIT License:
 * NOTICE.txt).
 */
public final class SetBlockProcessor extends StructureProcessor {
    public static final Codec<SetBlockProcessor> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.f_68747_.fieldOf("state_provider").forGetter(p -> p.stateProvider),
            Codec.BOOL.fieldOf("preserve_state").orElse(true).forGetter(p -> p.preserveState),
            RandomMode.CODEC.fieldOf("random_mode").orElse(RandomMode.PER_BLOCK).forGetter(p -> p.randomMode),
            RuleBlockEntityModifier.f_276484_.fieldOf("block_entity_modifier").orElse(Passthrough.f_276645_).forGetter(p -> p.modifier)
    ).apply(i, SetBlockProcessor::new));

    private final BlockStateProvider stateProvider;
    private final boolean preserveState;
    private final RandomMode randomMode;
    private final RuleBlockEntityModifier modifier;

    public SetBlockProcessor(BlockStateProvider stateProvider, boolean preserveState, RandomMode randomMode, RuleBlockEntityModifier modifier) {
        this.stateProvider = stateProvider;
        this.preserveState = preserveState;
        this.randomMode = randomMode;
        this.modifier = modifier;
    }

    @Override
    public StructureBlockInfo m_7382_(LevelReader levelReader, BlockPos pos, BlockPos pivot, StructureBlockInfo relative, StructureBlockInfo absolute,
                                      StructurePlaceSettings settings) {
        if (levelReader instanceof WorldGenLevel level) {
            BlockPos samplePos = this.randomMode.select(pos, absolute);
            RandomSource random = RandomSource.m_216335_(level.m_7328_()).m_188582_().m_224542_(samplePos);
            BlockState state = this.stateProvider.m_213972_(random, samplePos);
            if (this.preserveState) {
                return withState(random, absolute, state.m_60734_().m_152465_(absolute.f_74676_()));
            }
            return withState(random, absolute, state);
        }
        return absolute;
    }

    private StructureBlockInfo withState(RandomSource random, StructureBlockInfo info, BlockState state) {
        return new StructureBlockInfo(info.f_74675_(), state, this.modifier.m_276854_(random, info.f_74677_()));
    }

    @Override
    protected StructureProcessorType<?> m_6953_() {
        return WorldEdits.SET_BLOCK.get();
    }
}
