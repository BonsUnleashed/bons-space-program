package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.LanderSafety;
import earth.terrarium.adastra.common.entities.vehicles.Lander;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ad Astra landers: automatic braking near the ground and a crash that keeps the cargo (see LanderSafety). */
@Mixin(value = Lander.class, remap = false)
public abstract class AdAstraLanderMixin {
    @Redirect(method = "flightTick()V", at = @At(value = "INVOKE",
            target = "Learth/terrarium/adastra/common/entities/vehicles/Lander;passengerHasSpaceDown()Z"), remap = false)
    private boolean bsp_compat$brake(Lander self) {
        return self.passengerHasSpaceDown() || LanderSafety.autoBrake(self);
    }

    @Inject(method = "m_142535_(FFLnet/minecraft/world/damagesource/DamageSource;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$soft(float distance, float multiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (LanderSafety.softTouchdown((Lander) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "explode()V", at = @At(value = "INVOKE",
            target = "Learth/terrarium/adastra/common/entities/vehicles/Lander;m_146870_()V"), remap = false)
    private void bsp_compat$wreck(CallbackInfo ci) {
        LanderSafety.keepCargo((Lander) (Object) this);
    }
}
