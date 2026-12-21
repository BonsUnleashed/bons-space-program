package bons.spaceprogram.ships.assembly;

import bons.spaceprogram.ships.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Rocket assembler: a redstone pulse on any side but its front (or a computer) turns the structure standing on its front
 * face into a Valkyrien Skies ship. The side lamp shows the last result. Faces the player when placed (sneak: away).
 */
public class RocketAssemblerBlock extends DirectionalBlock implements EntityBlock {
    public static final EnumProperty<AssembleResult.Led> LED = EnumProperty.m_61587_("led", AssembleResult.Led.class);

    public RocketAssemblerBlock(Properties properties) {
        super(properties);
        m_49959_(m_49965_().m_61090_().m_61124_(f_52588_, Direction.DOWN).m_61124_(LED, AssembleResult.Led.GREEN));
    }

    @Override
    protected void m_7926_(StateDefinition.Builder<Block, BlockState> builder) {
        builder.m_61104_(f_52588_, LED);
    }

    @Override
    public BlockState m_5573_(BlockPlaceContext ctx) {
        Direction dir = ctx.m_7820_().m_122424_();
        if (ctx.m_7078_()) {
            dir = dir.m_122424_();
        }
        return m_49966_().m_61124_(f_52588_, dir);
    }

    @Override
    public BlockState m_6843_(BlockState state, Rotation rotation) {
        return state.m_61124_(f_52588_, rotation.m_55954_(state.m_61143_(f_52588_)));
    }

    @Override
    public BlockState m_6943_(BlockState state, Mirror mirror) {
        return state.m_60717_(mirror.m_54846_(state.m_61143_(f_52588_)));
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return new RocketAssemblerBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.f_46443_ || type != ModContent.ROCKET_ASSEMBLER_BE.get()) {
            return null;
        }
        return (l, p, s, be) -> ((RocketAssemblerBlockEntity) be).serverTick((ServerLevel) l);
    }

    @Override
    public void m_6861_(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.m_6861_(state, level, pos, block, from, moving);
        if (!level.f_46443_ && level.m_7702_(pos) instanceof RocketAssemblerBlockEntity be) {
            be.neighborChanged();
        }
    }

    @Override
    public void m_5871_(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.m_5871_(stack, level, tooltip, flag);
        tooltip.add(ModContent.energyTooltip("assembler"));
    }
}
