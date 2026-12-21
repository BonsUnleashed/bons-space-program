package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/**
 * {@code bons_space_program:delegating}: another structure ("delegate", inline or by id) that starts only where its
 * "spawn_condition" holds at the start position the delegate found (and the biome there is still valid). Biomes, spawn
 * overrides, step and terrain adaptation are the delegate's. Ported from Lithostitched 1.4.11's DelegatingStructure and
 * DelegatingConfig (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt): the same checks in the same order.
 */
public final class DelegatingStructure extends Structure {
    public static final Codec<DelegatingStructure> CODEC = RecordCodecBuilder.<DelegatingStructure>mapCodec(i -> i.group(
            Structure.f_226554_.fieldOf("delegate").forGetter(s -> s.delegate),
            PlacementCondition.CODEC.fieldOf("spawn_condition").forGetter(s -> s.spawnCondition)
    ).apply(i, DelegatingStructure::new)).codec();

    private final Holder<Structure> delegate;
    private final PlacementCondition spawnCondition;

    public DelegatingStructure(Holder<Structure> delegate, PlacementCondition spawnCondition) {
        super(settingsOf(delegate.m_203334_()));
        this.delegate = delegate;
        this.spawnCondition = spawnCondition;
    }

    private static Structure.StructureSettings settingsOf(Structure delegate) {
        return new Structure.StructureSettings(delegate.m_226559_(), delegate.m_226612_(), delegate.m_226619_(), delegate.m_226620_());
    }

    /** findValidGenerationPoint: the delegate's own valid point, then the spawn condition and the biome there. */
    @Override
    public Optional<Structure.GenerationStub> m_262864_(Structure.GenerationContext context) {
        return this.m_214086_(context).filter(stub -> valid(stub, context));
    }

    private boolean valid(Structure.GenerationStub stub, Structure.GenerationContext context) {
        BlockPos pos = stub.f_226669_();
        if (!this.spawnCondition.test(PlacementCondition.Context.of(context), pos)) {
            return false;
        }
        return context.f_226630_().test(context.f_226622_().m_62218_().m_203407_(QuartPos.m_175400_(pos.m_123341_()),
                QuartPos.m_175400_(pos.m_123342_()), QuartPos.m_175400_(pos.m_123343_()), context.f_226624_().m_224579_()));
    }

    /** findGenerationPoint: the delegate's VALID point (Lithostitched's order). */
    @Override
    protected Optional<Structure.GenerationStub> m_214086_(Structure.GenerationContext context) {
        return this.delegate.m_203334_().m_262864_(context);
    }

    /** afterPlace: the delegate's. */
    @Override
    public void m_214110_(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box,
                          ChunkPos chunk, PiecesContainer pieces) {
        this.delegate.m_203334_().m_214110_(level, structures, generator, random, box, chunk, pieces);
    }

    @Override
    public StructureType<?> m_213658_() {
        return WorldEdits.DELEGATING.get();
    }
}
