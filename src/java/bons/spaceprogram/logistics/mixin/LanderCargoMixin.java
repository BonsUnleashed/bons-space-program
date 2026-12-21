package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.SpaceConfig;
import bons.spaceprogram.logistics.cargo.CargoLanders;
import earth.terrarium.adastra.common.entities.vehicles.Lander;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cargo landers only (persistent tag from CargoRockets): the end of Lander.tick holds their descent speed and empties
 * them on the ground (CargoLanders.tick); their fall damage never explodes them. Players' landers are untouched (Bons
 * Space Compat brakes those and keeps a crashed one's cargo). Neither hook overlaps compat's: it redirects the space
 * bar read in flightTick and hooks explode(); both mods may cancel causeFallDamage at HEAD (either answer: no blast).
 */
@Mixin(value = Lander.class, remap = false)
public abstract class LanderCargoMixin {
    @Shadow
    private float speed;

    @Inject(method = "m_8119_()V", at = @At("TAIL"), remap = false)
    private void bsp_logistics$cargo(CallbackInfo ci) {
        Lander self = (Lander) (Object) this;
        if (!self.m_9236_().m_5776_() && CargoLanders.isCargo(self)) {
            this.speed = CargoLanders.tick(self, this.speed);
        }
    }

    @Inject(method = "m_142535_(FFLnet/minecraft/world/damagesource/DamageSource;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$noCrash(float distance, float multiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (SpaceConfig.cargoSoftLanding() && CargoLanders.isCargo((Lander) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
