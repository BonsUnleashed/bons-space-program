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

/** Gyroscope: torque about the ship's axes from redstone (per face) or a computer; see GyroBlockEntity. */
public class GyroBlock extends Block implements EntityBlock {
    public GyroBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return new GyroBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModContent.GYRO_BE.get()) {
            return null;
        }
        return level.f_46443_ ? (l, p, s, be) -> ((GyroBlockEntity) be).clientTick()
                : (l, p, s, be) -> ((GyroBlockEntity) be).serverTick((ServerLevel) l);
    }

    @Override
    public void m_6861_(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.m_6861_(state, level, pos, block, from, moving);
        if (!level.f_46443_ && level.m_7702_(pos) instanceof GyroBlockEntity gyro) {
            gyro.neighborChanged();
        }
    }

    @Override
    public void m_5871_(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.m_5871_(stack, level, tooltip, flag);
        tooltip.add(ModContent.energyTooltip("gyro"));
    }
}
