package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.helm.HelmSeat;
import earth.terrarium.adastra.common.items.armor.JetSuitItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 2.10.0: Space at a helm lifts the ship. Ad Astra's jet suit hears the same key and would burn its energy, and its flames,
 * for a pilot who sits: at a helm it rests.
 */
@Mixin(value = JetSuitItem.class, remap = false)
public abstract class AdAstraJetSuitMixin {
    @Inject(method = "canFly(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"),
            cancellable = true, remap = false)
    private void bsp_ships$atHelm(Player player, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (player.m_20202_() instanceof HelmSeat) {
            cir.setReturnValue(false);
        }
    }
}
