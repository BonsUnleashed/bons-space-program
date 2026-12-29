package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CosmicSpaceSize;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2.13.0: the star systems' bodies stand as far apart as this world's space size says ({@link CosmicSpaceSize}). */
@Mixin(targets = "net.lointain.cosmos.procedures.InitialiseregistryProcedure", remap = false)
public abstract class CosmicSpaceSizeMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;)V", at = @At("HEAD"), remap = false)
    private static void bsp_compat$spread(LevelAccessor world, CallbackInfo ci) {
        CosmicSpaceSize.spread(world);
    }

    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;)V", at = @At("RETURN"), remap = false)
    private static void bsp_compat$projector(LevelAccessor world, CallbackInfo ci) {
        CosmicSpaceSize.projector(world);
    }
}
