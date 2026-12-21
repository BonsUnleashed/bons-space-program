package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.ShipsConfig;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmic Horizons' "Press Y to open GUI" hint at login (TempoProcedure), off with supressess_press_y_hint. */
@Mixin(targets = "net.lointain.cosmos.procedures.TempoProcedure", remap = false)
public abstract class CosmicHintsMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true,
            remap = false)
    private static void bsp_ships$pressY(Event event, Entity entity, CallbackInfo ci) {
        if (ShipsConfig.on(ShipsConfig.SUPPRESS_PRESS_Y_HINT)) {
            ci.cancel();
        }
    }
}
