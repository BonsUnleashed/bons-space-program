package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.AdAstraFastPaths;
import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** T13: Ad Astra's 5-tick planet-data packet to every player is sent only when its content changed (see AdAstraFastPaths). */
@Mixin(targets = "earth.terrarium.adastra.AdAstra", remap = false)
public abstract class AdAstraSyncMixin {
    @Inject(method = "onServerTick(Lnet/minecraft/server/MinecraftServer;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$sync(MinecraftServer server, CallbackInfo ci) {
        if (CompatConfig.adAstraSyncOnChange()) {
            AdAstraFastPaths.syncPlanetData(server);
            ci.cancel();
        }
    }
}
