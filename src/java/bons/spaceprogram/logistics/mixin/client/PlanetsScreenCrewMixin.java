package bons.spaceprogram.logistics.mixin.client;

import earth.terrarium.adastra.api.planets.Planet;
import earth.terrarium.adastra.client.screens.PlanetsScreen;
import earth.terrarium.adastra.common.menus.PlanetsMenu;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * With one star system to show, Ad Astra's planet menu skips the list of systems and opens Earth's. Since crews only
 * fly within one star system (CrewFlights) that one system may be another: from Glacio the menu would be
 * empty, and in survival it cannot be closed. Open the system there is.
 */
@Mixin(value = PlanetsScreen.class, remap = false)
public abstract class PlanetsScreenCrewMixin {
    @Shadow
    @Final
    private boolean hasMultipleSolarSystems;

    @Shadow
    private ResourceLocation selectedSolarSystem;

    @Inject(method = "<init>(Learth/terrarium/adastra/common/menus/PlanetsMenu;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/chat/Component;)V",
            at = @At("RETURN"), remap = false)
    private void bsp_logistics$onlySystem(PlanetsMenu menu, Inventory inventory, Component title, CallbackInfo ci) {
        if (hasMultipleSolarSystems) {
            return;
        }
        List<Planet> planets = menu.getSortedPlanets();
        if (!planets.isEmpty()) {
            selectedSolarSystem = planets.get(0).solarSystem();
        }
    }
}
