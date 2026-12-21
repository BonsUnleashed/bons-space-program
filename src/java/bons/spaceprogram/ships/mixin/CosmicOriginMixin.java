package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.ShipLightspeed;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmic Horizons' planet selector, Origin button (OriginCProcedure, button 7): besides a player in its rocket seat, it
 * now sends the pilot's Valkyrien Skies ship to the selected star system's origin (ShipLightspeed; 2.1.0). Hooked at the
 * procedure's first getVehicle() call, its rocket-seat test (javap, Cosmic Horizons 0.0.7.3: offset 801), which it
 * reaches only after its own unlock rule and "in a space world" rule passed.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.OriginCProcedure", remap = false)
public abstract class CosmicOriginMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;m_20202_()Lnet/minecraft/world/entity/Entity;", ordinal = 0),
            cancellable = true, remap = false)
    private static void bsp_ships$lightspeed(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (ShipLightspeed.selectorPress(world, entity, true)) {
            ci.cancel();
        }
    }
}
