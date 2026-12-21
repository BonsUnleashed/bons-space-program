package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Drag inducer: while powered (any side) it brakes the ship's motion and spin; no energy. */
public class DragInducerBlock extends Block implements EntityBlock {
    public DragInducerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return new DragInducerBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.f_46443_ || type != ModContent.DRAG_INDUCER_BE.get()) {
            return null;
        }
        return (l, p, s, be) -> ((DragInducerBlockEntity) be).serverTick((ServerLevel) l);
    }

    @Override
    public void m_6861_(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.m_6861_(state, level, pos, block, from, moving);
        if (!level.f_46443_ && level.m_7702_(pos) instanceof DragInducerBlockEntity be) {
            be.neighborChanged();
        }
    }

    @Override
    public void m_5871_(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.m_5871_(stack, level, tooltip, flag);
        tooltip.add(ModContent.energyTooltip("drag"));
    }
}
