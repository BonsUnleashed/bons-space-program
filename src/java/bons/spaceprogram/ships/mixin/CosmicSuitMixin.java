package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.CosmicHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cosmic Horizons' SpacesuitwornLogicProcedure decides whether its zero-gravity suit thrust works: answered here (space
 * worlds only, not in a rocket seat, a full Cosmic Horizons suit with magnetic boots allowed). Bons Space Life Support's
 * hook (priority 500) runs before this one and answers for Ad Astra's suits.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.SpacesuitwornLogicProcedure", remap = false)
public abstract class CosmicSuitMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_ships$suit(LevelAccessor world, Entity entity, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(CosmicHooks.suitWorn(world, entity));
    }
}
