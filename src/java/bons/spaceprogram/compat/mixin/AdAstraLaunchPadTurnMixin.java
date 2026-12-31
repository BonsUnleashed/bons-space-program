package bons.spaceprogram.compat.mixin;

import earth.terrarium.adastra.common.blocks.LaunchPadBlock;
import earth.terrarium.adastra.common.blocks.properties.LaunchPadPartProperty;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 2.14.1 (sweep T42). A launch pad is nine blocks and each says which part of the pad it is, counted from the north; only the
 * middle is drawn. Ad Astra's block does not turn its part when a building is turned, so in three of four of our launch sites
 * and outposts the parts pointed at the wrong middle: the pad looked right, but breaking it took four or six of its blocks
 * and left the others standing, unseen. BlockBehaviour.rotate (m_6843_) is not overridden there; this adds it.
 */
@Mixin(targets = "earth.terrarium.adastra.common.blocks.LaunchPadBlock", remap = false)
public abstract class AdAstraLaunchPadTurnMixin {
    public BlockState m_6843_(BlockState state, Rotation rotation) {
        return bsp_compat$turned(state, rotation);
    }

    @Unique
    private static BlockState bsp_compat$turned(BlockState state, Rotation rotation) {
        LaunchPadPartProperty part = state.m_61143_(LaunchPadBlock.PART);
        // where a part lies from the middle: north by xOffset, east by yOffset (LaunchPadBlock.setPlacedBy)
        BlockPos to = StructureTemplate.m_74593_(new BlockPos(part.yOffset(), 0, -part.xOffset()), Mirror.NONE, rotation, BlockPos.f_121853_);
        for (LaunchPadPartProperty p : LaunchPadPartProperty.values()) {
            if (p.yOffset() == to.m_123341_() && -p.xOffset() == to.m_123343_()) {
                return state.m_61124_(LaunchPadBlock.PART, p);
            }
        }
        return state;
    }
}
