package bons.spaceprogram.darkearth.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.lointain.cosmos.procedures.SetupProcedure;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Dark Earth's dimension effects (A19). It extends Cosmic Horizons' own planet effects class, so the planet sky works
 * as on every Cosmic Horizons world: its sky hook (renderSky, inherited) reads Dark Earth's cosmic_data
 * (data/cosmos/cosmic_data/bons_dark_earth.json: sky_objects false = no vanilla sun, moon or stars; the Gaia skybox; a
 * violet dusk glow from sunlight_color) and its AFTER_SKY pass draws the Far Sun and the planet's ring. On top of that:
 * <ul>
 *   <li>light: the sky's part of every light-map texel is tinted to a cool violet dusk and dimmed (red 0.66, green
 *       0.68, blue 0.90 of vanilla); block light (the glowing plants, torches) stays vanilla's warm white. Only the
 *       picture changes: mobs and plants still see vanilla light levels.</li>
 *   <li>fog: the biome's violet haze, darkening at night to a floor of 0.14 (0.20 blue), the Disc's glow in the air.</li>
 *   <li>clouds and rain: vanilla's (clouds at y 214). Cosmic Horizons' weather and cloud hooks only draw its own planet
 *       weather and would otherwise hide vanilla rain here; Dark Earth's rain follows the overworld's weather.</li>
 * </ul>
 * Client only (DarkEarthClient registers it).
 */
public final class DarkEarthEffects extends SetupProcedure.CosmosModDimensionSpecialEffects {
    static final float CLOUD_HEIGHT = 214.0F;
    /** What the sky's part of the light keeps, per channel. */
    static final float SKY_R = 0.66F;
    static final float SKY_G = 0.68F;
    static final float SKY_B = 0.90F;
    private final float[] dusk = new float[4];

    public DarkEarthEffects() {
        super(CLOUD_HEIGHT, true, DimensionSpecialEffects.SkyType.NORMAL, false, false);
    }

    /** getBrightnessDependentFogColor: the haze keeps a violet floor at night. */
    @Override
    public Vec3 m_5927_(Vec3 color, float brightness) {
        double k = brightness * 0.86F + 0.14F;
        return color.m_82542_(k, k, brightness * 0.80F + 0.20F);
    }

    /** isFoggyAt: never (no close fog). */
    @Override
    public boolean m_5781_(int x, int z) {
        return false;
    }

    /** getSunriseColor: a violet-rose dusk instead of vanilla's orange (used where Cosmic Horizons' sky does not draw). */
    @Override
    public float[] m_7518_(float timeOfDay, float partialTicks) {
        float c = (float) Math.cos(timeOfDay * Math.PI * 2.0);
        if (c < -0.4F || c > 0.4F) {
            return null;
        }
        float t = c / 0.4F * 0.5F + 0.5F;
        float a = 1.0F - (1.0F - (float) Math.sin(t * Math.PI)) * 0.99F;
        dusk[0] = 0.45F + t * 0.25F;
        dusk[1] = 0.20F + t * t * 0.20F;
        dusk[2] = 0.62F + t * 0.20F;
        dusk[3] = a * a * 0.85F;
        return dusk;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, double camX, double camY,
                                double camZ, Matrix4f projectionMatrix) {
        return false;
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture lightTexture, double camX,
                                     double camY, double camZ) {
        return false;
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return false;
    }

    /**
     * Forge calls this for each light-map texel after vanilla's sum: block light + (lerp((skyDarken, skyDarken, 1),
     * (1, 1, 1), 0.35) x skyLight), then 4 % toward grey (LightTexture.updateLightTexture). The sky's part is taken out
     * again and put back tinted; Cosmic Horizons' own light consumers run first (super).
     */
    @Override
    public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightRedFlicker,
                                     float skyLight, int pixelX, int pixelY, Vector3f colors) {
        super.adjustLightmapColors(level, partialTicks, skyDarken, blockLightRedFlicker, skyLight, pixelX, pixelY, colors);
        float skyRG = (skyDarken * 0.65F + 0.35F) * skyLight * 0.96F;
        float skyB = skyLight * 0.96F;
        colors.set(Math.max(0F, colors.x() - skyRG * (1F - SKY_R)), Math.max(0F, colors.y() - skyRG * (1F - SKY_G)),
                Math.max(0F, colors.z() - skyB * (1F - SKY_B)));
    }
}
