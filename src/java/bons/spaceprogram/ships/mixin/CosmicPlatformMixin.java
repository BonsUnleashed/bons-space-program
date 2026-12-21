package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.CosmicHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmic Horizons' platform key (N): the held block becomes a one-block ship in front of the player (see CosmicHooks). */
@Mixin(targets = "net.lointain.cosmos.procedures.PlaceplatformOnKeyPressedProcedure", remap = false)
public abstract class CosmicPlatformMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_ships$platform(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (CosmicHooks.platformKey(world, entity)) {
            ci.cancel();
        }
    }
}
