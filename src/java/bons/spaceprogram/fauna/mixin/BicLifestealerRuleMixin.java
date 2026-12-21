package bons.spaceprogram.fauna.mixin;

import bons.spaceprogram.fauna.PlanetRules;
import net.mcreator.borninchaosv.init.BornInChaosV1ModGameRules;
import net.mcreator.borninchaosv.procedures.LifestealerSpawnProProcedure;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Born in Chaos 1.7.5 lifestealer spawn rule (world day time 228400 or later), answered on planets (see PlanetRules). */
@Mixin(value = LifestealerSpawnProProcedure.class, remap = false)
public abstract class BicLifestealerRuleMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDD)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private static void bonsFauna$planetRule(LevelAccessor world, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (PlanetRules.onPlanet(world)) {
            cir.setReturnValue(PlanetRules.answer(PlanetRules.LIFESTEALER, world, x, y, z, BornInChaosV1ModGameRules.LIFESTEALER_SPAWN,
                    228400L));
        }
    }
}
