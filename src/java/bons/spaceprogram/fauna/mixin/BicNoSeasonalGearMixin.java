package bons.spaceprogram.fauna.mixin;

import net.mcreator.borninchaosv.procedures.ChaoticSpringEventSpawnProcedure;
import net.mcreator.borninchaosv.procedures.ChillingHorrorEventSpawnProcedure;
import net.mcreator.borninchaosv.procedures.HalloweenEventSpawnProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Born in Chaos' seasonal events run on the real calendar (Halloween 25 Oct - 7 Nov, Chilling Horror 21 Dec - 10 Jan,
 * Chaotic Spring 10-22 Apr) and dress every newly spawned vanilla zombie and skeleton, Earth included, in the mod's
 * pumpkin heads, nutcracker heads, rabbit ears and weapons. Planet-only mod: the dressing never runs (the event drops
 * need that gear, so they stop with it).
 */
@Mixin(value = {HalloweenEventSpawnProcedure.class, ChillingHorrorEventSpawnProcedure.class, ChaoticSpringEventSpawnProcedure.class},
        remap = false)
public abstract class BicNoSeasonalGearMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void bonsFauna$noSeasonalGear(CallbackInfo ci) {
        ci.cancel();
    }
}
