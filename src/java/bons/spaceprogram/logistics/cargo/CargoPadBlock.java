package bons.spaceprogram.logistics.cargo;

import bons.spaceprogram.logistics.Logistics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The cargo pad: a cargo lander aimed at it comes down on top of it and empties into its 27 slots (rocket item
 * included, so it can be sent back); the pad pushes the goods into inventories on its sides and below it. Right-click
 * opens it like a chest; right-click with a flight card binds the card to this pad.
 */
public class CargoPadBlock extends Block implements EntityBlock {
    public CargoPadBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return new CargoPadBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.m_5776_() || type != Logistics.CARGO_PAD_BE.get()) {
            return null;
        }
        return (l, p, s, be) -> ((CargoPadBlockEntity) be).serverTick();
    }

    @Override
    public InteractionResult m_6227_(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.m_21120_(hand).m_41720_() instanceof FlightCardItem) {
            return InteractionResult.PASS; // the card binds itself (FlightCardItem.useOn)
        }
        if (!level.m_5776_() && level.m_7702_(pos) instanceof CargoPadBlockEntity pad) {
            player.m_5893_(pad.menu());
        }
        return InteractionResult.m_19078_(level.m_5776_());
    }

    /** 2.6.0 (space sweep 4 C4): a pad placed from an anvil-named item takes that name (and drops with it: copy_name). */
    @Override
    public void m_6402_(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.m_6402_(level, pos, state, placer, stack);
        if (!level.m_5776_() && stack.m_41788_() && level.m_7702_(pos) instanceof CargoPadBlockEntity pad) {
            pad.setPadName(stack.m_41786_());
        }
    }

    @Override
    public void m_6810_(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.m_60713_(newState.m_60734_()) && level.m_7702_(pos) instanceof CargoPadBlockEntity pad) {
            Containers.m_19002_(level, pos, pad.items());
        }
        super.m_6810_(state, level, pos, newState, moved);
    }
}
