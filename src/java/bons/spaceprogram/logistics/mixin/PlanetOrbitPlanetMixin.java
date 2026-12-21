package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.SpaceConfig;
import earth.terrarium.adastra.api.planets.Planet;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Planet.getOrbitPlanet() is read only by Ad Astra's EntityBelowWorldMixin: something below an orbit world is sent to
 * that orbit's first planet at y 600. Cosmic Horizons' star systems keep their own floor (cosmos:height_limiter at
 * y -496) and their own travel rules: no Ad Astra fall-out there.
 */
@Mixin(value = Planet.class, remap = false)
public abstract class PlanetOrbitPlanetMixin {
    @Inject(method = "getOrbitPlanet()Ljava/util/Optional;", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$noFallOut(CallbackInfoReturnable<Optional<ResourceKey<Level>>> cir) {
        if (SpaceConfig.keepCosmicFloor() && "cosmos".equals(((Planet) (Object) this).dimension().m_135782_().m_135827_())) {
            cir.setReturnValue(Optional.empty());
        }
    }
}
