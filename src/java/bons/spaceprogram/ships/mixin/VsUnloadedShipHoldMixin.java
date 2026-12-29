package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.ShipHold;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.valkyrienskies.mod.common.util.EntityShipCollisionUtils;

/**
 * Valkyrien Skies holds entities still within its ships' whole shipyard chunks while those are not loaded; on the server
 * that hold now applies only near a ship's real hull (ShipHold, server config ships.Misc.vs_hold_near_hull_only). Both
 * of Valkyrien Skies' callers go through this method: its Entity.move hook and its player movement packet check.
 * 2.14.0: whoever is held, by either answer and on either side, stops falling (ShipHold.stopFall).
 */
@Mixin(value = EntityShipCollisionUtils.class, remap = false)
public abstract class VsUnloadedShipHoldMixin {
    @Inject(method = "isCollidingWithUnloadedShips", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_ships$nearHullOnly(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        Boolean held = ShipHold.held(entity);
        if (held != null) {
            if (held) {
                ShipHold.stopFall(entity);
            }
            cir.setReturnValue(held);
        }
    }

    @Inject(method = "isCollidingWithUnloadedShips", at = @At("RETURN"), remap = false)
    private static void bsp_ships$noFasterFall(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            ShipHold.stopFall(entity);
        }
    }
}
