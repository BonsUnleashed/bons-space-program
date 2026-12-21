package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/**
 * {@code bons_space_program:condition}: runs the "then" processors (one or a list) on a template block when "if_true"
 * holds, else the "else" ones (default none). Ported from Lithostitched 1.4.11's ConditionProcessor and RandomSettings
 * (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt); the condition's random is derived per block or per piece and
 * from a name, as there.
 */
public final class ConditionProcessor extends StructureProcessor {
    private static final Codec<List<StructureProcessor>> PROCESSORS = Codecs.singleOrList(net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType.f_74465_);
    public static final Codec<ConditionProcessor> CODEC = RecordCodecBuilder.create(i -> i.group(
            RandomSettings.CODEC.fieldOf("random_mode").orElse(new RandomSettings(RandomMode.PER_BLOCK)).forGetter(p -> p.randomSettings),
            ProcessorCondition.CODEC.fieldOf("if_true").forGetter(p -> p.condition),
            PROCESSORS.fieldOf("then").forGetter(p -> p.thenRun),
            PROCESSORS.fieldOf("else").orElse(List.of()).forGetter(p -> p.elseRun)
    ).apply(i, ConditionProcessor::new));

    private final RandomSettings randomSettings;
    private final ProcessorCondition condition;
    private final List<StructureProcessor> thenRun;
    private final List<StructureProcessor> elseRun;

    public ConditionProcessor(RandomSettings randomSettings, ProcessorCondition condition, List<StructureProcessor> thenRun, List<StructureProcessor> elseRun) {
        this.randomSettings = randomSettings;
        this.condition = condition;
        this.thenRun = thenRun;
        this.elseRun = elseRun;
    }

    @Override
    public StructureBlockInfo m_7382_(LevelReader levelReader, BlockPos pos, BlockPos pivot, StructureBlockInfo relative, StructureBlockInfo absolute,
                                      StructurePlaceSettings settings) {
        if (levelReader instanceof WorldGenLevel level) {
            RandomSource random = this.randomSettings.create(level, pos, absolute);
            StructureBlockInfo newInput = new StructureBlockInfo(relative.f_74675_(), absolute.f_74676_(), absolute.f_74677_());
            StructureBlockInfo newLocation = new StructureBlockInfo(absolute.f_74675_(), level.m_8055_(absolute.f_74675_()), absolute.f_74677_());
            boolean passed = this.condition.test(level, new ProcessorCondition.Data(pos, pivot, newInput, newLocation), settings, random);
            StructureBlockInfo processed = absolute;
            for (StructureProcessor processor : passed ? this.thenRun : this.elseRun) {
                processed = processor.m_7382_(levelReader, pos, pivot, relative, processed, settings);
                if (processed == null) {
                    break;
                }
            }
            return processed;
        }
        return absolute;
    }

    @Override
    protected StructureProcessorType<?> m_6953_() {
        return WorldEdits.CONDITION.get();
    }

    /** A random mode and a name ("random_mode": a mode, or {"mode", "name"}); the name salts the seed. */
    public record RandomSettings(RandomMode mode, ResourceLocation name) {
        private static final Codec<RandomSettings> FULL_CODEC = RecordCodecBuilder.create(i -> i.group(
                RandomMode.CODEC.fieldOf("mode").orElse(RandomMode.PER_BLOCK).forGetter(RandomSettings::mode),
                ResourceLocation.f_135803_.fieldOf("name").forGetter(RandomSettings::name)
        ).apply(i, RandomSettings::new));
        public static final Codec<RandomSettings> CODEC = Codecs.withAlternative(FULL_CODEC, RandomMode.CODEC, RandomSettings::new);

        public RandomSettings(RandomMode mode) {
            this(mode, new ResourceLocation("bons_space_program", "default"));
        }

        RandomSource create(WorldGenLevel level, BlockPos piecePos, StructureBlockInfo block) {
            return RandomSource.m_216335_(level.m_7328_() + this.name.hashCode()).m_188582_().m_224542_(this.mode.select(piecePos, block));
        }
    }
}
