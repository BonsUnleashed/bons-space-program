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
 * The planet menu greys out the station "+" when the player's chunk in the LAUNCH world is within 2 chunks of a station
 * chunk in the orbit world (Ad Astra's orbit X/Z = planet X/Z model). Stations in star systems sit on rings around
 * their planets, unrelated to where the player launched: that comparison means nothing there.
 */
@Mixin(targets = "earth.terrarium.adastra.common.menus.PlanetsMenu", remap = false)
public abstract class PlanetsMenuStationMixin {
    @Inject(method = "isInSpaceStation(Lnet/minecraft/resources/ResourceKey;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$ringStations(ResourceKey<Level> dimension, CallbackInfoReturnable<Boolean> cir) {
        if (SpaceConfig.stations() && StarSystems.isCosmicOrbit(dimension)) {
            cir.setReturnValue(false);
        }
    }
}
