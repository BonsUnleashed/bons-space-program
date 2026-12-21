package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.3.0: Cosmic Horizons' arrow gravity hook (AbstractArrowProcedure, after every arrow tick, stuck arrows included) starts
 * with this anonymous "is it in the ground?" check: it saves the whole arrow, every attached capability included, into a
 * new CompoundTag and reads "inGround". AbstractArrow writes that key from its inGround field, so read the field: the
 * same answer without one entity save per arrow per tick. (Unlike TNTITEMMINECARTProcedure$1, whose "onGround" key is
 * never written: CosmicEntitySaveMixin.)
 */
@Mixin(targets = "net.lointain.cosmos.procedures.AbstractArrowProcedure$1", remap = false)
public abstract class CosmicArrowGroundMixin {
    @Shadow(remap = false)
    @Final
    Entity val$entity;

    @Inject(method = "getValue()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$inGroundFlag(CallbackInfoReturnable<Boolean> cir) {
        // (2.1.0, COMPAT-03: without the accessor Cosmic Horizons' own check runs, never a failing cast)
        if (CompatConfig.cosmicArrowGroundFlag() && val$entity instanceof AbstractArrow arrow && arrow instanceof AbstractArrowGroundAccessor flag) {
            cir.setReturnValue(flag.bsp_compat$inGround());
        }
    }
}
