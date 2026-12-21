package bons.spaceprogram.darkearth.client;

import bons.spaceprogram.darkearth.DarkEarth;
import com.mojang.blaze3d.platform.GlStateManager;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The Disc (A19): Gaia BH1's accretion disc in Dark Earth's sky, fixed low in the south (azimuth 180, 38 degrees up, 26
 * degrees across, tilted 20), the one thing on Dark Earth that never moves: "south" is "toward the Disc". Cosmic
 * Horizons' sky objects cannot carry its black-hole model in a planet sky (its sky pass never enables that mesh), so it
 * is drawn here, right after Cosmic Horizons' AFTER_SKY pass: first the hole (black over the stars, the skybox and the
 * Far Sun when it passes behind), then the light (added). Both textures are drawn by code (tools/s7_darkearth_art.py).
 * Rain hides most of it. Drawn without depth test or depth writes before any terrain, so the world and the clouds still
 * draw over it. Cost: two quads a frame in Dark Earth, nothing elsewhere.
 */
public final class DarkEarthSky {
    static final ResourceLocation DISC = new ResourceLocation(DarkEarth.ID, "textures/environment/dark_earth_disc.png");
    static final ResourceLocation SHADOW = new ResourceLocation(DarkEarth.ID, "textures/environment/dark_earth_disc_shadow.png");
    static final double AZIMUTH = 180.0;
    static final double ALTITUDE = 38.0;
    static final double TILT = 20.0;
    /** Degrees of sky the textured quad spans (the disc itself is 26 across; the rest is its glow). */
    static final double SIZE = 34.0;
    static final float DISTANCE = 100.0F;
    private static final float[][] CORNERS = new float[4][3];
    private static final float[][] UV = {{0F, 0F}, {0F, 1F}, {1F, 1F}, {1F, 0F}};

    static {
        double az = Math.toRadians(AZIMUTH);
        double alt = Math.toRadians(ALTITUDE);
        double tilt = Math.toRadians(TILT);
        // the centre direction (+x east, +z south; azimuth from north, clockwise)
        double cx = Math.sin(az) * Math.cos(alt);
        double cy = Math.sin(alt);
        double cz = -Math.cos(az) * Math.cos(alt);
        // screen right = c x up, screen up = right x c, both turned by TILT about c
        double rx = -cz;
        double rz = cx;
        double rl = Math.sqrt(rx * rx + rz * rz);
        rx /= rl;
        rz /= rl;
        double ux = -rz * cy;
        double uy = rz * cx - rx * cz;
        double uz = rx * cy;
        double ct = Math.cos(tilt);
        double st = Math.sin(tilt);
        double r2x = rx * ct + ux * st;
        double r2y = uy * st;
        double r2z = rz * ct + uz * st;
        double u2x = -rx * st + ux * ct;
        double u2y = uy * ct;
        double u2z = -rz * st + uz * ct;
        double h = Math.tan(Math.toRadians(SIZE / 2.0)) * DISTANCE;
        double[][] signs = {{-1, 1}, {-1, -1}, {1, -1}, {1, 1}};   // (right, up): top left, bottom left, bottom right, top right
        for (int i = 0; i < 4; i++) {
            double sr = signs[i][0];
            double su = signs[i][1];
            CORNERS[i][0] = (float) (cx * DISTANCE + (r2x * sr + u2x * su) * h);
            CORNERS[i][1] = (float) (cy * DISTANCE + (r2y * sr + u2y * su) * h);
            CORNERS[i][2] = (float) (cz * DISTANCE + (r2z * sr + u2z * su) * h);
        }
    }

    private DarkEarthSky() {
    }

    /** RenderLevelStageEvent, Forge bus, priority LOW (DarkEarthClient). */
    static void stage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (!DarkEarth.is(level)) {
            return;
        }
        float alpha = 1.0F - 0.8F * level.m_46722_(event.getPartialTick());
        if (alpha <= 0.01F) {
            return;
        }
        Matrix4f pose = event.getPoseStack().m_85850_().m_252922_();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        // the vertices carry the camera rotation (as the sunrise fan does); the model-view stays identity
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.m_85836_();
        modelView.m_166856_();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(GameRenderer::m_172820_);           // position_tex_color
        RenderSystem.defaultBlendFunc();                            // the hole: black where the stars were
        RenderSystem.setShaderTexture(0, SHADOW);
        quad(pose, 0F, 0F, 0F, alpha);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);   // the light: added
        RenderSystem.setShaderTexture(0, DISC);
        quad(pose, 1F, 1F, 1F, alpha);
        modelView.m_85849_();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void quad(Matrix4f pose, float r, float g, float b, float a) {
        BufferBuilder bb = Tesselator.m_85913_().m_85915_();
        bb.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85819_);
        for (int i = 0; i < 4; i++) {
            bb.m_252986_(pose, CORNERS[i][0], CORNERS[i][1], CORNERS[i][2]).m_7421_(UV[i][0], UV[i][1]).m_85950_(r, g, b, a).m_5752_();
        }
        BufferUploader.m_231202_(bb.m_231175_());
    }
}
