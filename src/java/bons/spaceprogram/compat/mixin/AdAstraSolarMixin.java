package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.SolarOverrides;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** T10: Ad Astra's solar power answers solar_power_overrides first (Cosmic Horizons' star systems: 32, see SolarOverrides). */
@Mixin(targets = "earth.terrarium.adastra.common.planets.PlanetApiImpl", remap = false)
public abstract class AdAstraSolarMixin {
    @Inject(method = "getSolarPower(Lnet/minecraft/resources/ResourceKey;)J", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$solar(ResourceKey<Level> dimension, CallbackInfoReturnable<Long> cir) {
        Long power = SolarOverrides.get(dimension);
        if (power != null) {
            cir.setReturnValue(power);
        }
    }
}
