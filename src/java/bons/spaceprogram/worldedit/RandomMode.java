package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Where a processor's random comes from: the block's own position or the piece's. Ported from Lithostitched 1.4.11's
 * RandomMode (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt).
 */
public enum RandomMode implements StringRepresentable {
    PER_BLOCK("per_block"),
    PER_PIECE("per_piece");

    public static final Codec<RandomMode> CODEC = StringRepresentable.m_216439_(RandomMode::values);
    private final String name;

    RandomMode(String name) {
        this.name = name;
    }

    public BlockPos select(BlockPos piecePos, StructureTemplate.StructureBlockInfo block) {
        return this == PER_PIECE ? piecePos : block.f_74675_();
    }

    @Override
    public String m_7912_() {
        return this.name;
    }
}
