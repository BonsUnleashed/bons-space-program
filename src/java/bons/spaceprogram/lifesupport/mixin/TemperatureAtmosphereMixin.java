package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.lifesupport.LifeConfig;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ad Astra's dimension-wide temperature: from the atmosphere table for listed dimensions (its default is 15 C). */
@Mixin(targets = "earth.terrarium.adastra.common.systems.TemperatureApiImpl", remap = false)
public abstract class TemperatureAtmosphereMixin {
    @Inject(method = "getTemperature(Lnet/minecraft/resources/ResourceKey;)S", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_life$temperature(ResourceKey<Level> level, CallbackInfoReturnable<Short> cir) {
        LifeConfig.Atmosphere a = LifeConfig.atmosphere(level);
        if (a != null) {
            cir.setReturnValue(a.temperature());
        }
    }
}
