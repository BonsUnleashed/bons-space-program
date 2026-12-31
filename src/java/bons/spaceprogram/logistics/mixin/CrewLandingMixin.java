package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.stations.CrewFlights;
import earth.terrarium.adastra.api.planets.Planet;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ad Astra's test behind every request of its planet menu: a rocket with crew serves its own world, its moon or planet, and their stations (CrewFlights). */
@Mixin(targets = "earth.terrarium.adastra.common.utils.ModUtils", remap = false)
public abstract class CrewLandingMixin {
    @Inject(method = "canTeleportToPlanet(Lnet/minecraft/world/entity/player/Player;Learth/terrarium/adastra/api/planets/Planet;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_logistics$crewLanding(Player player, Planet target, CallbackInfoReturnable<Boolean> cir) {
        Boolean ruling = CrewFlights.ruling(player, target);
        if (ruling != null) {
            cir.setReturnValue(ruling);
        }
    }
}
