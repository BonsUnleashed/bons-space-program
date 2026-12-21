package bons.spaceprogram.ships.block;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** A block entity the wrench works on (server side for use; focus runs every tick the player looks at it with a wrench). */
public interface Wrenchable {
    InteractionResult onUseWrench(UseOnContext context);

    default void onFocusWithWrench(ItemStack wrench, Level level, Player player) {
    }
}
