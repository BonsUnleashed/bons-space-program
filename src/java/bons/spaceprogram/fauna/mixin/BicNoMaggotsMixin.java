package bons.spaceprogram.fauna.mixin;

import net.mcreator.borninchaosv.procedures.ZombieMaggotsProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Born in Chaos: every dying zombie, zombie villager, zombie horse, husk or beached drowned has a 15 % chance to burst
 * into maggots (a Born in Chaos creature) wherever it dies, Earth included. Planet-only mod, maggots not picked: off.
 */
@Mixin(value = ZombieMaggotsProcedure.class, remap = false)
public abstract class BicNoMaggotsMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void bonsFauna$noMaggots(CallbackInfo ci) {
        ci.cancel();
    }
}
