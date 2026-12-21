package bons.spaceprogram.fauna.mixin;

import bons.spaceprogram.fauna.PlanetRules;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * the owner's E9 puts Alex's Mobs' cosmic cod in Europa's ocean and vents, which are underwater biomes. The cod breathes
 * water (canBreatheUnderwater = true) but has no checkSpawnObstruction of its own, so Mob's refuses any spot with liquid
 * in its box and it could never spawn there. On Cosmic Horizons planets only, the cod's obstruction check ignores liquid
 * (entities still block it); the spawn placement registered in BonsPlanetFauna then requires water there.
 */
@Mixin(value = Mob.class, remap = false)
public abstract class CosmicCodWaterSpawnMixin {
    @Inject(method = "m_6914_(Lnet/minecraft/world/level/LevelReader;)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private void bonsFauna$codInWater(LevelReader level, CallbackInfoReturnable<Boolean> cir) {
        Mob self = (Mob) (Object) this;
        if (PlanetRules.isCosmicCod(self) && level instanceof LevelAccessor accessor && PlanetRules.onPlanet(accessor)) {
            cir.setReturnValue(level.m_45784_(self));
        }
    }
}
