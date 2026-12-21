package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmic Horizons' sulphuric acid deletes every neighbouring block not tagged cosmos:nodest when its neighbours change.
 * That is the Venus sea's hazard, but the acid can be carried away in a bucket and then eats blocks in any dimension,
 * bases included. Outside cosmos:venuslands the acid now leaves its neighbours alone (still harmful to touch).
 */
@Mixin(targets = "net.lointain.cosmos.procedures.SulphuricAcidNeighbourBlockChangesProcedure", remap = false)
public abstract class CosmicAcidMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$venusOnly(LevelAccessor world, double x, double y, double z, CallbackInfo ci) {
        if (CompatConfig.acidOnlyOnVenus() && world instanceof Level level
                && !"cosmos:venuslands".equals(level.m_46472_().m_135782_().toString())) {
            ci.cancel();
        }
    }
}
