package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.lifesupport.ShipSpace;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Marks Ad Astra's temperature checks for an entity (its freeze / burn tick, which asks at the entity's feet, and the
 * temperature at its eyes), the only temperature questions ShipBubbleMixin answers from the ships around a position. The
 * entity is kept (ShipSpace.SUBJECT) so its own feet and eyes, not block centres, are mapped into the ships; the tick
 * and the lookup it makes nest, which ShipSpace.enter/exit count.
 */
@Mixin(targets = "earth.terrarium.adastra.common.systems.TemperatureApiImpl", remap = false)
public abstract class ShipWarmthContextMixin {
    @Inject(method = "entityTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("HEAD"),
            remap = false)
    private void bsp_life$entityWarmth(ServerLevel level, LivingEntity entity, CallbackInfo ci) {
        ShipSpace.enter(entity, true);   // 2.6.12 (space sweep 6 L3-06): the freeze / burn tick itself
    }

    @Inject(method = "entityTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("RETURN"),
            remap = false)
    private void bsp_life$entityWarmthDone(ServerLevel level, LivingEntity entity, CallbackInfo ci) {
        ShipSpace.exit();
    }

    @Inject(method = "getTemperature(Lnet/minecraft/world/entity/Entity;)S", at = @At("HEAD"), remap = false)
    private void bsp_life$entityTemperature(Entity entity, CallbackInfoReturnable<Short> cir) {
        ShipSpace.enter(entity);
    }

    @Inject(method = "getTemperature(Lnet/minecraft/world/entity/Entity;)S", at = @At("RETURN"), remap = false)
    private void bsp_life$entityTemperatureDone(Entity entity, CallbackInfoReturnable<Short> cir) {
        ShipSpace.exit();
    }
}
