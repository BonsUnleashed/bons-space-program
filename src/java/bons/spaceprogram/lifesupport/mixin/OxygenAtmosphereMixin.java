package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.lifesupport.LifeConfig;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ad Astra's dimension-wide oxygen answer: from the atmosphere table for listed dimensions (its default is breathable). */
@Mixin(targets = "earth.terrarium.adastra.common.systems.OxygenApiImpl", remap = false)
public abstract class OxygenAtmosphereMixin {
    @Inject(method = "hasOxygen(Lnet/minecraft/resources/ResourceKey;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_life$air(ResourceKey<Level> level, CallbackInfoReturnable<Boolean> cir) {
        LifeConfig.Atmosphere a = LifeConfig.atmosphere(level);
        if (a != null) {
            cir.setReturnValue(a.oxygen());
        }
    }
}
