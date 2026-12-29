package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import java.util.List;
import net.minecraft.ChatFormatting;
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

/** Gravity inducer (Starlance's block; in the creative tab and craftable since 2.1.0): pulls loose entities on its ship down. */
public class GravityInducerBlock extends Block implements EntityBlock {
    public GravityInducerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return new GravityInducerBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != ModContent.GRAVITY_INDUCER_BE.get()) {
            return null;
        }
        if (level.f_46443_) {   // 2.12.0 (N1): it hums
            return (l, p, s, be) -> bons.spaceprogram.sound.ShipSounds.gravity((GravityInducerBlockEntity) be);
        }
        return (l, p, s, be) -> ((GravityInducerBlockEntity) be).serverTick((ServerLevel) l);
    }

    @Override
    public void m_5871_(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.m_5871_(stack, level, tooltip, flag);
        tooltip.add(Component.m_237115_("bons_space_program.tooltip.gravity_inducer").m_130944_(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        tooltip.add(ModContent.energyTooltip("gravity"));
    }
}
