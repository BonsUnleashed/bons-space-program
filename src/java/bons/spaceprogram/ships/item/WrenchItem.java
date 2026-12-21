package bons.spaceprogram.ships.item;

import bons.spaceprogram.ships.block.Wrenchable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Wrench: right-click a thruster to switch its group between POSITION and GLOBAL thrust (the creative thruster's
 * maximum with sneak), a gyro to step its strength, a magnet to switch generator mode. Held in the main hand and
 * pointed at such a block, it shows the block's mode above the hotbar (client only, every 5 ticks: Starlance ray-cast on
 * both sides every tick).
 */
public class WrenchItem extends Item {
    public WrenchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult m_6225_(UseOnContext ctx) {
        BlockEntity be = ctx.m_43725_().m_7702_(ctx.m_8083_());
        if (be instanceof Wrenchable w) {
            return ctx.m_43725_().f_46443_ ? InteractionResult.SUCCESS : w.onUseWrench(ctx);
        }
        return super.m_6225_(ctx);
    }

    @Override
    public void m_6883_(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.f_46443_ || !selected || !(entity instanceof Player player) || player.f_19797_ % 5 != 0) {
            return;
        }
        HitResult hit = player.m_19907_(5.0, 0.0F, false);
        if (hit.m_6662_() == HitResult.Type.BLOCK && hit instanceof BlockHitResult b && level.m_7702_(b.m_82425_()) instanceof Wrenchable w) {
            w.onFocusWithWrench(stack, level, player);
        }
    }
}
