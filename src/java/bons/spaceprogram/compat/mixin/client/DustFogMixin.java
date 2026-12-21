package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.PlanetWeatherRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.6.14 (the owner 2026-11-19, the photo survey's "4. fix it": the Mars dust storm's haze did not thicken). Distant Horizons
 * with its vanilla fog off (enableVanillaFog = false, this pack's setting) moves Minecraft's terrain fog to 4e19 blocks
 * in its own hook at the end of FogRenderer.setupFog, after Forge's RenderFog event, so the storm's fog
 * (PlanetWeatherRenderer.fog) never showed, and a shader pack reading the fog end (Bons Space Sky's dust haze) saw none
 * either. This hook runs at the same point after Distant Horizons' (priority 1100 over its default 1000) and puts the
 * storm's fog back while a storm blows; at any other time it does nothing. Distant Horizons' own far fog is untouched.
 */
@Mixin(value = FogRenderer.class, priority = 1100, remap = false)
public abstract class DustFogMixin {
    @Inject(method = "m_234172_", at = @At("RETURN"), remap = false)
    private static void bsp_compat$dustFog(Camera camera, FogRenderer.FogMode mode, float farPlane, boolean thickFog, float partialTick,
                                           CallbackInfo ci) {
        // 2.6.18 fog_cost: on Distant Horizons' path the densest of the three fogs below hands DH its ramp
        PlanetWeatherRenderer.beginTerrainFog(mode, farPlane);
        PlanetWeatherRenderer.reapplyDustFog(mode, farPlane);
        // 2.6.17 (bug sweep): the gas giants' layered fog had the same fault (GasGiantFog.reapply)
        bons.spaceprogram.compat.client.GasGiantFog.reapply(camera, mode, farPlane);
        // 2.6.18 (space sweep 7 A18 a / g, lane air_big): a storm front's haze, a storm's haze, Mars' pale coat after a storm
        bons.spaceprogram.compat.client.StormFronts.reapplyFog(mode, farPlane);
    }
}
