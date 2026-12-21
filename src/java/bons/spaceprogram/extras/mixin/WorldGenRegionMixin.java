package bons.spaceprogram.extras.mixin;

import bons.spaceprogram.extras.TemplateExtras;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Entities a structure template hands to the world during generation (WorldGenRegion.addFreshEntity): while one of our
 * template extras is active, its placed-entity rules may keep the entity from despawning or swap its type.
 */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionMixin {
    // 2.6.12 (space sweep 6 L3-07): require 0 (was 1): a missing target is the extras Plugin's warning, not a stop at load
    @Inject(method = "m_7967_(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void bsp_extras$templateEntity(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        WorldGenRegion self = (WorldGenRegion) (Object) this;
        Entity replacement = TemplateExtras.onTemplateEntity(entity, self);
        if (replacement != entity) {
            cir.setReturnValue(self.m_7967_(replacement));   // re-enters once; the replacement matches no rule
        }
    }
}
