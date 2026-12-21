package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;

/** 2.6.18 (HO9 on the Brine Sea): a mat that floats on still water, as a lily pad does. Vanilla's WaterlilyBlock keeps
 *  it where the block below holds water and its own cell holds no fluid (it pops off, dropping itself, when that water
 *  goes), its outline is the lily pad's thin plate, and its item (a PlaceOnWaterBlockItem, LivingBlocks) puts it on the
 *  water's surface. The pad kind's properties give it no collision (a swimmer comes up through it, a boat or a
 *  Cradleback swims over it), no occlusion and no random ticks; it makes no current and touches nothing below the
 *  water. One change from the lily pad: a boat does not break it (a film the hull slides over), so a boat along a
 *  ringed shore leaves no trail of dropped mats. SRG names, no refmap (the pack's toolchain). */
public class LivingPadBlock extends WaterlilyBlock {
    public LivingPadBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void m_7892_(BlockState state, Level level, BlockPos pos, Entity entity) {   // entityInside
        // nothing: WaterlilyBlock's override destroys the block when a boat touches it
    }
}
