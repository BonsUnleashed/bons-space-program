package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.AdAstraFastPaths;
import bons.spaceprogram.compat.CompatConfig;
import earth.terrarium.adastra.api.systems.PlanetData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * T13 client fix. Ad Astra's travel hook takes the local player's gravity from ClientData.getLocalData() and falls back
 * to 9.807 while it is null (before the first planet-data packet after joining): 9.8 times normal gravity. Readers get
 * air, 15 C and 1 g (Ad Astra's defaults) until then. The field itself stays null, so the first real packet is stored
 * exactly as before (no oxygen-change sound from the stand-in).
 */
@Mixin(targets = "earth.terrarium.adastra.client.utils.ClientData", remap = false)
public abstract class AdAstraClientDataMixin {
    @Shadow(remap = false)
    private static PlanetData localData;

    @Inject(method = "getLocalData()Learth/terrarium/adastra/api/systems/PlanetData;", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$seed(CallbackInfoReturnable<PlanetData> cir) {
        if (localData == null && CompatConfig.adAstraJoinGravityFix()) {
            cir.setReturnValue(AdAstraFastPaths.JOIN_SEED);
        }
    }
}
