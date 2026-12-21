package bons.spaceprogram.logistics.scoop;

import bons.spaceprogram.logistics.Logistics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidUtil;

/**
 * The gas scoop (sweep T11): its intake (FACING, the side the player looked at when placing it) draws Cosmic Horizons'
 * gas blocks up to scoop.reach blocks ahead, on Valkyrien Skies ships through the air in front of the hull. Fluid out
 * of every other side (pipes, tanks, buckets), Forge Energy in on any side. Right-click with an empty hand: status.
 */
public class GasScoopBlock extends DirectionalBlock implements EntityBlock {
    public GasScoopBlock(Properties properties) {
        super(properties);
        m_49959_(this.f_49792_.m_61090_().m_61124_(f_52588_, Direction.NORTH));
    }

    @Override
    protected void m_7926_(StateDefinition.Builder<Block, BlockState> builder) {
        builder.m_61104_(f_52588_);
    }

    @Override
    public BlockState m_5573_(BlockPlaceContext context) {
        return m_49966_().m_61124_(f_52588_, context.m_7820_());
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
        return new GasScoopBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.m_5776_() || type != Logistics.GAS_SCOOP_BE.get()) {
            return null;
        }
        return (l, p, s, be) -> ((GasScoopBlockEntity) be).serverTick(s);
    }

    @Override
    public void m_6402_(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.m_6402_(level, pos, state, placer, stack);
        if (!level.m_5776_() && placer instanceof Player player && level.m_7702_(pos) instanceof GasScoopBlockEntity scoop) {
            scoop.setOwner(player.m_20148_());
        }
    }

    @Override
    public InteractionResult m_6227_(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!player.m_21120_(hand).m_41619_()) {
            // 2.6.12 (space sweep 6 LG2): on the client a fluid container always counts as used here. The client asked its
            // own copy of the tank, which was never synced (empty), answered PASS and so also sent the item-use packet: the
            // server filled a lone empty bucket from the scoop and then poured that full bucket out beside it. The server
            // alone decides; the tank is synced now too (GasScoopBlockEntity), for gauges and Jade.
            if (level.m_5776_()) {
                return FluidUtil.getFluidHandler(player.m_21120_(hand)).isPresent() ? InteractionResult.SUCCESS : InteractionResult.PASS;
            }
            // a bucket or another fluid container takes fluid out (any face but the intake)
            Direction face = hit.m_82434_() == state.m_61143_(f_52588_) ? state.m_61143_(f_52588_).m_122424_() : hit.m_82434_();
            if (FluidUtil.interactWithFluidHandler(player, hand, level, pos, face)) {
                return InteractionResult.m_19078_(level.m_5776_());
            }
            return InteractionResult.PASS;
        }
        if (!level.m_5776_() && level.m_7702_(pos) instanceof GasScoopBlockEntity scoop) {
            player.m_5661_(scoop.status(), false);
        }
        return InteractionResult.m_19078_(level.m_5776_());
    }
}
