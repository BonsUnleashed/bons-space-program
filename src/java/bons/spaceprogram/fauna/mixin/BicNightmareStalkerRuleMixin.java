package bons.spaceprogram.fauna.mixin;

import bons.spaceprogram.fauna.PlanetRules;
import net.mcreator.borninchaosv.init.BornInChaosV1ModGameRules;
import net.mcreator.borninchaosv.procedures.NightmareStalkerNaturalnoieUsloviiePoiavlieniiaSushchnostiProcedure;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Born in Chaos 1.7.5 nightmare stalker spawn rule (world day time 61000 or later), answered on planets (see PlanetRules). */
@Mixin(value = NightmareStalkerNaturalnoieUsloviiePoiavlieniiaSushchnostiProcedure.class, remap = false)
public abstract class BicNightmareStalkerRuleMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private static void bonsFauna$planetRule(LevelAccessor world, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (PlanetRules.onPlanet(world)) {
            cir.setReturnValue(PlanetRules.answer(PlanetRules.NIGHTMARE_STALKER, world, x, y, z,
                    BornInChaosV1ModGameRules.THEAPPEARANCEOFTHENIGHTMARESTALKER, 61000L));
        }
    }
}
