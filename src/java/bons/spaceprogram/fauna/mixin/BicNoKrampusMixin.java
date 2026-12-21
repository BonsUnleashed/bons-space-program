package bons.spaceprogram.fauna.mixin;

import net.mcreator.borninchaosv.procedures.KillingVillagersProcedure;
import net.mcreator.borninchaosv.procedures.KillinganimalsProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Born in Chaos' naughtiness mechanic: killing animals or villagers raises a player's naughtiness until Krampus and his
 * henchmen are summoned next to the player, in any dimension (Earth included). Born in Chaos is planet-only here and
 * Krampus is not one of the picked creatures, so the worker method (behind both the death event and the public entry)
 * never runs.
 */
@Mixin(value = {KillinganimalsProcedure.class, KillingVillagersProcedure.class}, remap = false)
public abstract class BicNoKrampusMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void bonsFauna$noKrampus(CallbackInfo ci) {
        ci.cancel();
    }
}
