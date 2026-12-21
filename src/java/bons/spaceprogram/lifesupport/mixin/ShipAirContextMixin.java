package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.lifesupport.ShipSpace;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Marks Ad Astra's air check for an entity (its oxygen damage tick, its suits' oxygen use, ours), the only air question
 * ShipBubbleMixin answers from the ships around a position (see ShipSpace.ENTITY); the entity itself is kept so that its
 * own eye position, not the centre of the block holding it, is what gets mapped into the ships (ShipSpace.SUBJECT).
 */
@Mixin(targets = "earth.terrarium.adastra.common.systems.OxygenApiImpl", remap = false)
public abstract class ShipAirContextMixin {
    @Inject(method = "hasOxygen(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), remap = false)
    private void bsp_life$entityAir(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        ShipSpace.enter(entity);
    }

    @Inject(method = "hasOxygen(Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"), remap = false)
    private void bsp_life$entityAirDone(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        ShipSpace.exit();
    }
}
