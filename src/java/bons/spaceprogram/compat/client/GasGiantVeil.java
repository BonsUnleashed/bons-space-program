package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 2.6.18 (space sweep 7 JU8, "No stars under your feet"): inside the five gas giants, without a shader pack, Cosmic Horizons'
 * starry sky took no fog, so the Milky Way showed between and below the cloud decks while the decks themselves faded into
 * the layered fog (GasGiantFog; photo web/img/fog-jupiter-y62.jpg). Right after that sky is drawn (Forge's AFTER_SKY stage,
 * priority LOW: Cosmic Horizons draws its whole sky in its NORMAL-priority AFTER_SKY listener) this draws a dome around
 * the camera in the fog's colour (the colour distant terrain fades to, RenderSystem's fog colour at that moment):
 * <ul>
 *   <li>above the horizon as thick as the layered fog at the camera's height: straight up the sky keeps T = (1 - share)
 *       ^ gas_giant_sky_veil_strength of its light (share = GasGiantFog.veilShare: 0 above the top deck, 0.35 at y 150,
 *       0.66 at y 62, 1 at the bottom), along a line of sight at elevation e it keeps T ^ (1 / sin e), so the horizon,
 *       where the fogged decks end, is all fog and the stars overhead go last;</li>
 *   <li>below the horizon opaque (gas_giant_sky_veil_below, default 1): murk in the planet's colour, no stars under your
 *       feet, at every height in the giant;</li>
 *   <li>a soft band from 0.04 above to 0.08 below the horizon (in sin e) joins the two.</li>
 * </ul>
 * Nothing with a shader pack on (AirEffects.shaderPackInUse; under the owner's pack Bons Space Sky draws the giants' haze
 * and an abyss of cloud below the decks) and nothing outside the five giants. The dome is drawn without depth test or
 * depth writes, before any terrain, so everything in the world still draws over it. Cost: one draw of 336 quads
 * (15 rings x 24 segments, colours computed per ring) per frame in a giant.
 */
public final class GasGiantVeil {
    private static final int SEGMENTS = 24;
    /** sin(elevation) of the dome's rings, zenith to nadir; dense near the horizon, where the veil changes fastest. */
    private static final float[] RINGS = {1.0F, 0.85F, 0.65F, 0.45F, 0.30F, 0.20F, 0.12F, 0.07F, 0.035F, 0.0F, -0.04F, -0.10F, -0.25F,
            -0.60F, -1.0F};
    private static final float RADIUS = 64F;
    private static final float[] COS = new float[SEGMENTS + 1];
    private static final float[] SIN = new float[SEGMENTS + 1];
    private static final float[] ALPHA = new float[RINGS.length];
    private static final float[] RING_C = new float[RINGS.length];
    private static long frames;
    private static long nanos;

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double a = i * Math.PI * 2.0 / SEGMENTS;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
        for (int k = 0; k < RINGS.length; k++) {
            RING_C[k] = (float) Math.sqrt(Math.max(0.0, 1.0 - RINGS[k] * RINGS[k]));
        }
    }

    private GasGiantVeil() {
    }

    static String report() {
        return frames == 0 ? "" : "sky veil " + frames + " frames, mean " + (nanos / frames / 1000) + " us";
    }

    private static float smooth(float edge0, float edge1, float v) {
        float t = Math.max(0F, Math.min(1F, (v - edge0) / (edge1 - edge0)));
        return t * t * (3F - 2F * t);
    }

    /**
     * The veil's alpha per ring for zenith transmittance tz and the below-horizon opacity: 1 - tz^(1/sin e) above the
     * horizon, blended into {@code below} between sin e = 0.04 and -0.08. Package-visible for the preview twin.
     */
    static boolean alphas(float tz, float below, float[] out) {
        boolean any = false;
        for (int k = 0; k < RINGS.length; k++) {
            float s = RINGS[k];
            float up = tz >= 0.9999F ? 0F : 1F - (float) Math.pow(tz, 1.0 / Math.max(s, 0.02F));
            float t = smooth(0.04F, -0.08F, s);
            out[k] = Math.max(0F, Math.min(1F, up + (below - up) * t));
            any |= out[k] > 0.002F;
        }
        return any;
    }

    /** AFTER_SKY (AirEffects.stage, priority LOW). */
    static void draw(RenderLevelStageEvent event) {
        if (!CompatConfig.gasGiantSkyVeil()) {
            return;
        }
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (!GasGiantFog.isGiant(level) || AirEffects.shaderPackInUse()) {
            return;
        }
        float share = GasGiantFog.veilShare(event.getCamera().m_90583_().f_82480_);
        float strength = (float) CompatConfig.gasGiantSkyVeilStrength();
        float below = (float) CompatConfig.gasGiantSkyVeilBelow();
        float tz = share >= 0.9999F ? 0F : (float) Math.pow(1.0 - share, strength);
        if (!alphas(tz, below, ALPHA)) {
            return;
        }
        long t0 = System.nanoTime();
        float[] fog = RenderSystem.getShaderFogColor();
        float r = fog[0];
        float g = fog[1];
        float b = fog[2];
        Matrix4f pose = event.getPoseStack().m_85850_().m_252922_();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.setShader(GameRenderer::m_172811_);   // position_color: no fog of its own, it is the fog
        // the vertices carry the camera rotation (as Minecraft's own sunrise fan does); the model-view stays identity
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.m_85836_();
        modelView.m_166856_();
        RenderSystem.applyModelViewMatrix();
        BufferBuilder bb = Tesselator.m_85913_().m_85915_();
        bb.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85815_);
        for (int k = 0; k + 1 < RINGS.length; k++) {
            float y0 = RADIUS * RINGS[k];
            float y1 = RADIUS * RINGS[k + 1];
            float h0 = RADIUS * RING_C[k];
            float h1 = RADIUS * RING_C[k + 1];
            float a0 = ALPHA[k];
            float a1 = ALPHA[k + 1];
            for (int i = 0; i < SEGMENTS; i++) {
                bb.m_252986_(pose, h0 * COS[i], y0, h0 * SIN[i]).m_85950_(r, g, b, a0).m_5752_();
                bb.m_252986_(pose, h1 * COS[i], y1, h1 * SIN[i]).m_85950_(r, g, b, a1).m_5752_();
                bb.m_252986_(pose, h1 * COS[i + 1], y1, h1 * SIN[i + 1]).m_85950_(r, g, b, a1).m_5752_();
                bb.m_252986_(pose, h0 * COS[i + 1], y0, h0 * SIN[i + 1]).m_85950_(r, g, b, a0).m_5752_();
            }
        }
        BufferUploader.m_231202_(bb.m_231175_());
        modelView.m_85849_();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        frames++;
        nanos += System.nanoTime() - t0;
    }
}
