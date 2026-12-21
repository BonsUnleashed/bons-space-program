package bons.spaceprogram.living;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A gas giant cloud bank block (C3). Translucent like glass, so like glass (HalfTransparentBlock) it hides each face
 *  that touches the same cloud: a bank renders as one sheet with a rim. 2.4.0's plain Block drew every face of every
 *  block, the inside ones too (a lattice in the cloud and stacked translucent overdraw; space sweep 4, 2026-10-26).
 *  SRG names, no refmap (the pack's toolchain). */
public class LivingCloudBlock extends Block {
    public LivingCloudBlock(Properties properties) {
        super(properties);
    }

    @Override
    public boolean m_6104_(BlockState state, BlockState adjacent, Direction side) {   // skipRendering
        return adjacent.m_60713_(this) || super.m_6104_(state, adjacent, side);
    }
}
