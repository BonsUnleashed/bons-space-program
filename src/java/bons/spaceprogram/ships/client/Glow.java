package bons.spaceprogram.ships.client;

import bons.spaceprogram.compat.client.CoverBuffer;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * 2.8.10 (B1): one batch of light at a time for the engine plumes and the light they throw: Minecraft's eyes shader
 * (unlit; under a shader pack its eyes program, which takes texture x colour as light), blended ONE, ONE, so a quad only
 * ever adds light; depth-tested, no depth writes, both sides drawn. Vertices are camera-relative world positions, as in
 * the particle engine. Unlike particles its vertex colours are interpolated under every shader pack, so gradients may sit
 * in the corners.
 */
final class Glow {
    static final ResourceLocation JET = id("plume_jet");
    static final ResourceLocation CORE = id("plume_core");
    static final ResourceLocation STREAKS = id("plume_streaks");
    static final ResourceLocation STAR = id("plume_star");
    static final ResourceLocation SPLASH = id("plume_splash");
    static final ResourceLocation SOFT = id("air_glow_soft");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static BufferBuilder bb;
    private static boolean open;
    private static boolean offset;
    static long quads;
    static long draws;

    private Glow() {
    }

    private static ResourceLocation id(String name) {
        return new ResourceLocation("bons_space_program", "textures/environment/" + name + ".png");
    }

    /**
     * Starts a batch. {@code onFaces}: the quads lie on block faces (the light on hull and ground): pulled a little toward
     * the camera as vanilla does for the crumbling overlay, and the texture's alpha cuts them (the block atlas).
     * {@code view}: the camera's rotation, {@link EnginePlumes#VIEW}.
     */
    static void begin(Matrix4f view, ResourceLocation texture, boolean onFaces) {
        if (open) {
            end();
        }
        RenderSystem.setShader(GameRenderer::m_172700_);   // getRendertypeEyesShader
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(onFaces ? GlStateManager.SourceFactor.SRC_ALPHA : GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        offset = onFaces;
        if (onFaces) {
            RenderSystem.polygonOffset(-1F, -10F);
            RenderSystem.enablePolygonOffset();
        }
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.m_85836_();   // pushPose
        modelView.m_166856_();  // setIdentity
        modelView.m_252931_(view);   // mulPoseMatrix
        RenderSystem.applyModelViewMatrix();
        bb = Tesselator.m_85913_().m_85915_();
        bb.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85812_);   // NEW_ENTITY
        open = true;
    }

    /** One corner; call four times per quad. r, g, b: the light added (clamped by the format to 0..1). */
    static void v(float x, float y, float z, float u, float v, float r, float g, float b) {
        bb.m_5483_(x, y, z).m_85950_(clamp(r), clamp(g), clamp(b), 1F).m_7421_(u, v).m_7122_(0, 10).m_85969_(FULL_BRIGHT).m_5601_(0F, 1F, 0F)
                .m_5752_();
    }

    /** The vertex format stores a colour in bytes and wraps above 1. */
    private static float clamp(float c) {
        return c < 0F ? 0F : Math.min(c, 1F);
    }

    /** A camera-facing square of half-size h (the camera is the origin). */
    static void facing(float x, float y, float z, float h, float r, float g, float b) {
        float d = (float) Math.sqrt(x * x + y * y + z * z);
        if (d < 1.0E-3F) {
            return;
        }
        float dx = x / d;
        float dy = y / d;
        float dz = z / d;
        float rl = (float) Math.sqrt(dx * dx + dz * dz);
        float rx = rl < 1.0E-3F ? h : -dz / rl * h;
        float rz = rl < 1.0E-3F ? 0F : dx / rl * h;
        float ux = dy * rz;
        float uy = dz * rx - dx * rz;
        float uz = -dy * rx;
        plane(x, y, z, rx, 0F, rz, ux, uy, uz, r, g, b);
    }

    /** A square around x, y, z spanned by the half-edges a and b. */
    static void plane(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, float r, float g, float b) {
        v(x - ax - bx, y - ay - by, z - az - bz, 0F, 1F, r, g, b);
        v(x - ax + bx, y - ay + by, z - az + bz, 0F, 0F, r, g, b);
        v(x + ax + bx, y + ay + by, z + az + bz, 1F, 0F, r, g, b);
        v(x + ax - bx, y + ay - by, z + az - bz, 1F, 1F, r, g, b);
        quads++;
    }

    static void end() {
        if (!open) {
            return;
        }
        open = false;
        CoverBuffer.glow(bb);
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.m_85849_();   // popPose
        RenderSystem.applyModelViewMatrix();
        if (offset) {
            RenderSystem.polygonOffset(0F, 0F);
            RenderSystem.disablePolygonOffset();
            offset = false;
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        draws++;
    }
}
