package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.cargo.CargoRockets;
import earth.terrarium.adastra.common.entities.vehicles.Rocket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ad Astra rockets. flightTick's first explode() is the unmanned rocket reaching atmosphereLeave (y 600): deliver the
 * cargo instead (CargoRockets.deliver). initiateLaunchSequence (both the space-bar and the redstone-pad launch):
 * the launch trigger for players aboard and the chunk ticket of an unmanned rocket.
 */
@Mixin(value = Rocket.class, remap = false)
public abstract class RocketCargoMixin {
    @Inject(method = "flightTick()V", at = @At(value = "INVOKE", target = "Learth/terrarium/adastra/common/entities/vehicles/Rocket;explode()V",
            ordinal = 0), cancellable = true, remap = false)
    private void bsp_logistics$deliver(CallbackInfo ci) {
        if (CargoRockets.deliver((Rocket) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "initiateLaunchSequence()V", at = @At("HEAD"), remap = false)
    private void bsp_logistics$launch(CallbackInfo ci) {
        CargoRockets.onLaunch((Rocket) (Object) this);
    }
}
