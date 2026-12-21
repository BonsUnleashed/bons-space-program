package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmic Horizons 0.0.7.3's TesttProcedure is leftover debug code: on every player tick (both sides) it logs the
 * player's entry_world at INFO while the player holds a titanium sword, 20 lines a second. It does nothing else.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.TesttProcedure", remap = false)
public abstract class CosmicDebugLogMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"),
            cancellable = true, remap = false)
    private static void bsp_compat$quiet(Event event, Entity entity, CallbackInfo ci) {
        if (CompatConfig.quiet()) {
            ci.cancel();
        }
    }
}
