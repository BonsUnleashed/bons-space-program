package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.lifesupport.SuitTanks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ad Astra reads a suit's oxygen only from its own chestplate class; this answers for Cosmic Horizons' chestplates from
 * their oxygen tank (SuitTanks), so a full Cosmic Horizons suit with oxygen protects like Ad Astra's.
 */
@Mixin(targets = "earth.terrarium.adastra.common.items.armor.SpaceSuitItem", remap = false)
public abstract class SuitOxygenMixin {
    @Inject(method = "getOxygenAmount(Lnet/minecraft/world/entity/Entity;)J", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_life$cosmicSuit(Entity entity, CallbackInfoReturnable<Long> cir) {
        if (entity instanceof LivingEntity living) {
            ItemStack chest = living.m_6844_(EquipmentSlot.CHEST);
            if (SuitTanks.capacity(chest) > 0) {
                cir.setReturnValue(SuitTanks.amount(chest));
            }
        }
    }
}
