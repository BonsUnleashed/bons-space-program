package bons.spaceprogram.feed;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidUtil;

/**
 * The Thruster Fuel Injector block: a fuel tank that powers what it touches. 2.8.4: this class no longer names Clockwork;
 * with Clockwork loaded the registered block is its subclass {@link ClockworkInjectorBlock}, which is also a Kelvin node
 * (Clockwork's ducts connect on any face).
 *
 * <p>2.8.9 (the owner 2026-12-19, "remove the create dependency"): a plain vanilla block entity holder, so it loads without
 * Create. Its block entity is the one the game registered ({@link BonsThrusterFeed#INJECTOR_BE}): {@link
 * FuelInjectorBlockEntity} without Create, {@link GoggleInjectorBlockEntity} with Create (the same block entity plus Create's
 * goggle lines), {@link ClockworkInjectorBlockEntity} with Clockwork (whose block overrides the ticker with Create's).
 */
public class FuelInjectorBlock extends Block implements EntityBlock {
    /** Fuels listed in the item tooltip (the rest are counted). */
    private static final int TOOLTIP_FUELS = 5;

    public FuelInjectorBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return BonsThrusterFeed.INJECTOR_BE.get().m_155264_(pos, state);
    }

    /** 2.8.9: the plain and goggle variants tick on the server only (what Create's ticker did: their tick returns on the client). */
    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.f_46443_ || type != BonsThrusterFeed.INJECTOR_BE.get()) {
            return null;
        }
        return (l, pos, st, be) -> {
            if (be instanceof FuelInjectorBlockEntity injector) {
                injector.tick();
            }
        };
    }

    /** JOURNEY-05: the fuels it burns that this pack has, best first, with their FE per mB (from [feed] fuels). */
    @Override
    public void m_5871_(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.m_5871_(stack, level, tooltip, flag);
        List<FeedConfig.FuelLine> fuels = FeedConfig.fuelLines();
        if (fuels.isEmpty()) {
            tooltip.add(Component.m_237115_("tooltip.bons_space_program.injector.none").m_130940_(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.m_237115_("tooltip.bons_space_program.injector.fuels").m_130940_(ChatFormatting.GRAY));
        for (int i = 0; i < Math.min(TOOLTIP_FUELS, fuels.size()); i++) {
            FeedConfig.FuelLine f = fuels.get(i);
            tooltip.add(Component.m_237110_("tooltip.bons_space_program.injector.fuel", f.fluid().getFluidType().getDescription(), f.fePerMb())
                    .m_130940_(ChatFormatting.DARK_GRAY));
        }
        if (fuels.size() > TOOLTIP_FUELS) {
            tooltip.add(Component.m_237110_("tooltip.bons_space_program.injector.more", fuels.size() - TOOLTIP_FUELS).m_130940_(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public InteractionResult m_6227_(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // buckets and other fluid containers pour fuel in (nothing comes back out)
        if (FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.m_82434_())) {
            return InteractionResult.m_19078_(level.f_46443_);
        }
        return InteractionResult.PASS;
    }
}
