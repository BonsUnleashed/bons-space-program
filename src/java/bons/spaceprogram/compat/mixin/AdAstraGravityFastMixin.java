package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.AdAstraFastPaths;
import earth.terrarium.adastra.common.config.AdAstraConfig;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * T13: Ad Astra's gravity for an entity (asked every travel tick of every mob, every tick of every item, cart and lit
 * TNT, and for fall damage) skips the BlockPos and the PlanetHandler lookup where its level has no per-position entry:
 * the answer there is the level's value. Same value, same EntityGravityEvent (see AdAstraFastPaths).
 */
@Mixin(targets = "earth.terrarium.adastra.common.systems.GravityApiImpl", remap = false)
public abstract class AdAstraGravityFastMixin {
    @Inject(method = "getGravity(Lnet/minecraft/world/entity/Entity;)F", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$fast(Entity entity, CallbackInfoReturnable<Float> cir) {
        if (!AdAstraConfig.disableGravity && AdAstraFastPaths.shortcutGravity(entity)) {
            cir.setReturnValue(AdAstraFastPaths.levelGravity(entity));
        }
    }
}
