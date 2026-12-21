package bons.spaceprogram.fauna.mixin;

import bons.spaceprogram.fauna.PlanetRules;
import net.mcreator.borninchaosv.init.BornInChaosV1ModGameRules;
import net.mcreator.borninchaosv.procedures.DarkVortexSProcedure;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Born in Chaos 1.7.5 dark vortex spawn rule, answered on Cosmic Horizons planets (see PlanetRules). It also refuses a
 * spot where the vortex would vanish at once under the (clock's) sun, so daytime spawns do not churn.
 */
@Mixin(value = DarkVortexSProcedure.class, remap = false)
public abstract class BicDarkVortexRuleMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private static void bonsFauna$planetRule(LevelAccessor world, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (PlanetRules.onPlanet(world)) {
            cir.setReturnValue(!PlanetRules.vanishesUnderSun(world, x, y, z, BornInChaosV1ModGameRules.DISAPPEARANCEOFSPIRITSUNDERTHESUN)
                    && PlanetRules.answer(PlanetRules.DARK_VORTEX, world, x, y, z, BornInChaosV1ModGameRules.DARKVORTEXSPAWN, 0L));
        }
    }
}
