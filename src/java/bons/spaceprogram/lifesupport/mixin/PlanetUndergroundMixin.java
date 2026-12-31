package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.lifesupport.LifeConfig;
import bons.spaceprogram.lifesupport.Underground;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mars underground (see Underground): Ad Astra's per-position answers. Temperature: where the answer is still the
 * dimension-wide value of a depth-warmth dimension, it becomes the depth temperature. Oxygen: a "no" inside a breathable
 * biome becomes yes. Both for entities and blocks.
 */
@Mixin(targets = "earth.terrarium.adastra.common.handlers.PlanetHandler", remap = false)
public abstract class PlanetUndergroundMixin {
    @Inject(method = "getTemperature(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)S", at = @At("RETURN"),
            cancellable = true, remap = false)
    private static void bsp_life$depthWarmth(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Short> cir) {
        if (!LifeConfig.atmospheresEnabled() || !Underground.warmLevel(level) || Underground.onShip(level, pos)
                || bons.spaceprogram.wonders.Wonders.air(level, pos)) {                    // 2.16.0: its rooms are warm by themselves (below)
            return;
        }
        LifeConfig.Atmosphere a = LifeConfig.atmosphere(level.m_46472_());
        if (a != null && cir.getReturnValueS() == a.temperature()) {
            cir.setReturnValue(Underground.temperature(level, pos));
        }
    }

    @Inject(method = "hasOxygen(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Z", at = @At("RETURN"),
            cancellable = true, remap = false)
    private static void bsp_life$breathableBiome(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && LifeConfig.atmospheresEnabled() && Underground.breathable(level, pos)) {
            cir.setReturnValue(true);
        }
    }

    /** 2.11.0: the rooms of a wonder hold air at room temperature, for people and for what grows and burns there. */
    @Inject(method = "hasOxygen(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Z", at = @At("RETURN"),
            cancellable = true, remap = false)
    private static void bsp_life$wonderAir(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && bons.spaceprogram.wonders.Wonders.air(level, pos)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getTemperature(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)S", at = @At("RETURN"),
            cancellable = true, remap = false)
    private static void bsp_life$wonderWarmth(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Short> cir) {
        if ((cir.getReturnValueS() < 5 || cir.getReturnValueS() > 40) && bons.spaceprogram.wonders.Wonders.air(level, pos)) {
            cir.setReturnValue((short) 20);
        }
    }
}
