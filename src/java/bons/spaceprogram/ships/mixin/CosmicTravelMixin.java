package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.ShipLightspeed;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmic Horizons' planet selector, Travel button (TravelCProcedure, button 10): besides a player in its rocket seat, it
 * now sends the pilot's Valkyrien Skies ship to the selected planet's travel point (ShipLightspeed; 2.1.0). Hooked at
 * the procedure's first getVehicle() call, its rocket-seat test (javap, Cosmic Horizons 0.0.7.3: offset 439), which it
 * reaches only after its own unlock rule and "in a space world" rule passed. Off any ship, Cosmic Horizons goes on as
 * before (it does nothing for a player outside its rocket seat).
 */
@Mixin(targets = "net.lointain.cosmos.procedures.TravelCProcedure", remap = false)
public abstract class CosmicTravelMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;m_20202_()Lnet/minecraft/world/entity/Entity;", ordinal = 0),
            cancellable = true, remap = false)
    private static void bsp_ships$lightspeed(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (ShipLightspeed.selectorPress(world, entity, false)) {
            ci.cancel();
        }
    }
}
