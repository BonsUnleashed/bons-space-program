package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.SpaceConfig;
import bons.spaceprogram.logistics.StarSystems;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The star-system orbit records exist for stations and launches only; everything else keeps today's behaviour there.
 * Every caller in the 498 server jars (callers.py, 2026-10-13): isPlanet = Lunarian trader spawner (ServerLevelMixin
 * init + trySpawn) and MobMixin's spawn rule; isExtraterrestrial = ServerLevelMixin's night skip; isSpace(Level) = the
 * two station packets (server: unchanged), EntityBelowWorldMixin (server: PlanetOrbitPlanetMixin) and, on the client,
 * SoundManagerMixin's space muffler only. isPlanet(Level) and isExtraterrestrial(Level) delegate to the key overloads.
 */
@Mixin(targets = "earth.terrarium.adastra.common.planets.PlanetApiImpl", remap = false)
public abstract class PlanetApiStarSystemMixin {
    @Inject(method = "isPlanet(Lnet/minecraft/resources/ResourceKey;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$notPlanet(ResourceKey<Level> level, CallbackInfoReturnable<Boolean> cir) {
        if (SpaceConfig.starSystemsNotPlanets() && StarSystems.isCosmicOrbit(level)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isExtraterrestrial(Lnet/minecraft/resources/ResourceKey;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$notExtraterrestrial(ResourceKey<Level> level, CallbackInfoReturnable<Boolean> cir) {
        if (SpaceConfig.starSystemsNotPlanets() && StarSystems.isCosmicOrbit(level)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isSpace(Lnet/minecraft/world/level/Level;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$noMuffler(Level level, CallbackInfoReturnable<Boolean> cir) {
        if (level != null && level.m_5776_() && SpaceConfig.noMuffler() && StarSystems.isCosmicOrbit(level.m_46472_())) {
            cir.setReturnValue(false);
        }
    }
}
