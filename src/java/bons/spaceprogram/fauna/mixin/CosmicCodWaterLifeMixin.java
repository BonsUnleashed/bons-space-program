package bons.spaceprogram.fauna.mixin;

import bons.spaceprogram.fauna.PlanetRules;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Alex's Mobs 1.22.9 makes the cosmic cod water-sensitive like an enderman (isSensitiveToWater = true): in water or
 * rain LivingEntity.aiStep hurts it with "drown" 1.0 and it teleports away (rig F1 #3, 2026-10-14: dead within seconds
 * in Europa's ocean, and in Earth's ocean too). the owner's E9 puts it in Europa's ocean and vents, so on Cosmic Horizons
 * planets it is not water-sensitive; in the End and elsewhere it stays as Alex's Mobs made it.
 */
@Mixin(targets = "com.github.alexthe666.alexsmobs.entity.EntityCosmicCod", remap = false)
public abstract class CosmicCodWaterLifeMixin {
    @Inject(method = "m_6126_()Z", at = @At("HEAD"), cancellable = true, require = 1)
    private void bonsFauna$codLivesInWater(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (PlanetRules.onPlanet(self.m_9236_())) {
            cir.setReturnValue(false);
        }
    }
}
