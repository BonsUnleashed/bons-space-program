package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.PlanetWeather;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * W12: the weather of the worlds PlanetWeather manages (Cosmic Horizons' worlds) is their own. advanceWeatherCycle
 * (m_184096_, every level every tick) is replaced for them by PlanetWeather.tick, which sends the same per-dimension
 * packets; setWeatherParameters (m_8606_, the /weather command run in that world; vanilla's DerivedLevelData ignored it)
 * sets the world's own storm; resetWeatherCycle (m_184097_, after everyone slept) ends it. Every other level is untouched.
 */
@Mixin(ServerLevel.class)
public abstract class ServerWeatherMixin {
    @Inject(method = "m_184096_()V", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$planetWeather(CallbackInfo ci) {
        if (PlanetWeather.tick((ServerLevel) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "m_8606_(IIZZ)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$weatherCommand(int clearTime, int rainTime, boolean raining, boolean thundering, CallbackInfo ci) {
        if (PlanetWeather.command((ServerLevel) (Object) this, clearTime, rainTime, raining, thundering)) {
            ci.cancel();
        }
    }

    @Inject(method = "m_184097_()V", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$sleepEndsStorm(CallbackInfo ci) {
        if (PlanetWeather.sleep((ServerLevel) (Object) this)) {
            ci.cancel();
        }
    }
}
