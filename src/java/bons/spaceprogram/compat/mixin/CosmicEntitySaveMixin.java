package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cosmic Horizons' zero-gravity hook for dropped items, minecarts and lit TNT (its GravityEntityMixin at the end of their
 * tick, then TNTITEMMINECARTProcedure) runs for every such entity in every dimension, on both sides, and starts with this
 * anonymous "is it on the ground?" check: it saves the whole entity, item and its NBT included, into a new CompoundTag and
 * reads "onGround". Minecraft writes that flag as "OnGround", so the check is always false. Answer false directly: the
 * procedure behaves exactly as before, without one entity save per entity per tick (2026-10-12 sweep).
 */
@Mixin(targets = "net.lointain.cosmos.procedures.TNTITEMMINECARTProcedure$1", remap = false)
public abstract class CosmicEntitySaveMixin {
    @Inject(method = "getValue()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$noSave(CallbackInfoReturnable<Boolean> cir) {
        if (CompatConfig.skipEntitySave()) {
            cir.setReturnValue(false);
        }
    }
}
