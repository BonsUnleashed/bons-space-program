package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.stations.CrewFlights;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ad Astra's planet menu lists only planets of the rocket's tier. A weaker rocket brought to a planet by ship would then
 * get an empty menu that cannot be closed; the server marks that case (CrewFlights.ANY_TIER) and has hidden everything
 * the rocket cannot reach but the way back down.
 */
@Mixin(targets = "earth.terrarium.adastra.common.menus.PlanetsMenu", remap = false)
public abstract class CrewMenuTierMixin {
    @Shadow
    public abstract Set<ResourceLocation> disabledPlanets();

    @Inject(method = "tier()I", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$crewTier(CallbackInfoReturnable<Integer> cir) {
        if (disabledPlanets().contains(CrewFlights.ANY_TIER)) {
            cir.setReturnValue(100);
        }
    }
}
