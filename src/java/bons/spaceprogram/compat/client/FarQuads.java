package bons.spaceprogram.compat.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * 2.6.18 (space sweep 7 A17 / A18, lane air_big): quads drawn outside the particle engine for the things the 32-block
 * particle range cannot show (walls of haze, dust devil columns, meteor streaks, impact plumes, the horizon's glow). They
 * use the particle shader, vertex format and atlas, so the world's light and fog fall on them as on particles, and a
 * shader pack draws them as it draws particles.
 *
 * <p>Two kinds of use:
 * <ul>
 *   <li>{@link #begin} in a world stage (AFTER_PARTICLES): depth-tested against the terrain, no depth writes, normal or
 *       additive blending, positions relative to the camera;</li>
 *   <li>{@link #beginSky} in AFTER_SKY: no depth test, so all terrain draws over them later ("on the sky"); kept within a
 *       fifth of the render distance so Bons Space Sky's planet folders, which drop sky geometry from a quarter of it
 *       on, never drop them.</li>
 * </ul>
 * The model-view stack is set to the stage's camera rotation for the draw (ParticleEngine's pattern) and restored after,
 * so the stage's own model-view does not matter. Cost: one draw per user per frame, only while something is shown.
 *
 * <p>Sprites (all in the particle atlas, which 1.20.1 stitches from every textures/particle/ file; written by
 * tools/make_dust_texture.py): blobs sample `air_soft` (128 x 128, the dust grain's profile; the 16 x 16 grain showed
 * its pixels on quads 2 to 64 blocks wide, the atlas being sampled nearest without mipmaps); sheets and streaks sample
 * `air_ramp` (256 x 256, alpha = u x v). **The owner's shader pack flat-shades particle vertex colours** (its
 * gbuffers_textured / basic declare the colour `flat`: every triangle takes one vertex's colour and alpha), so every
 * quad here has ONE colour and alpha on all four corners and any gradient comes from the texture coordinates, which are
 * interpolated as usual: the same picture in vanilla and under the pack. Every sprite is mapped onto its first..last
 * texel centres, so no fragment samples a neighbour in the atlas. Without the two sprites (an older resource state) blobs
 * use the 16 x 16 grain and sheets carry per-corner alphas as before.
 *
 * <p>2.6.18 photo review (session C6): {@link #beginTexture} draws with a texture of its own instead of the atlas (the
 * storm front's wall of dust, textures/environment/air_wall.png: linear-filtered and repeating by its .mcmeta, so it
 * magnifies smoothly 40 blocks away and runs on along the wall without a cut); {@link #wall} lays it on a parallelogram,
 * {@link #wallPart} (round 9) a horizontal slice of one, for the rear layer drawn only where the front does not hide it.
 */
final class FarQuads {
    static final int SKY_LIGHT = 0xF00000;          // sky light 15, block light 0: daylight on it, dusk at night
    static final int FULL_BRIGHT = 0xF000F0;
    private static final ResourceLocation SOFT = new ResourceLocation("bons_space_program", "air_soft");
    private static final ResourceLocation RAMP = new ResourceLocation("bons_space_program", "air_ramp");
    private static final ResourceLocation CRUST = new ResourceLocation("bons_space_program", "air_crust");
    private static TextureAtlasSprite crust;
    private static TextureAtlasSprite crustFor;
    private static BufferBuilder bb;
    private static Matrix4f pose;
    private static boolean open;
    /** The open batch is unlit (beginEmissive / beginUnlit): entity vertex format, plain texture coordinates. */
    private static boolean emissive;
    /** ... and additive (beginEmissive): the colour is premultiplied by alpha, the alpha written 1. */
    private static boolean premultiplied;
    /** ... and drawn through CoverBuffer (beginCover). */
    private static boolean cover;
    // the soft grain blobs sample (air_soft, else the 16 x 16 grain), 0..1 mapped onto its texel centres
    private static float u0;
    private static float du;
    private static float v0;
    private static float dv;
    // the 16 x 16 grain's centre: flat() (a smooth colour, its alpha from the vertex only)
    private static float uc;
    private static float vc;
    // the ramp (alpha = u x v), 0..1 mapped onto its texel centres; false = sheets fall back to per-corner alphas
    private static float ru0;
    private static float rdu;
    private static float rv0;
    private static float rdv;
    private static boolean rampOk;
    private static TextureAtlasSprite resolvedFor;
    private static net.minecraft.client.renderer.ShaderInstance soft;
    /** Textures of our own (not in the atlas) looked up once: present in the resources or not. */
    private static final java.util.Map<ResourceLocation, Boolean> PRESENT = new java.util.HashMap<>();
    static long draws;
    static long quads;

    private FarQuads() {
    }

    /** Starts a batch in a world stage; false (nothing to end) when the sprites are not loaded yet. */
    static boolean begin(PoseStack stagePose, boolean additive) {
        return start(stagePose, additive, true);
    }

    /** Starts a batch on the sky (AFTER_SKY): no depth test. */
    static boolean beginSky(PoseStack stagePose, boolean additive) {
        return start(stagePose, additive, false, null, false);
    }

    /**
     * Starts a batch in a world stage drawn with a texture of our own (normal blending, depth-tested); vertices then take
     * plain texture coordinates ({@link #wall}). False (nothing to end) when that texture is not in the resources.
     */
    static boolean beginTexture(PoseStack stagePose, ResourceLocation texture) {
        return hasTexture(texture) && start(stagePose, false, true, texture, false);
    }

    /**
     * 2.6.18 photo review (session C9): starts an EMISSIVE batch: a texture of our own drawn with Minecraft's eyes shader
     * (the glow of spiders' and endermen's eyes) and additive blending (ONE, ONE), depth-tested, no depth writes. The
     * colour given is the colour added, unlit: under the owner's pack the eyes shader is its gbuffers_spidereyes, which
     * takes the texture x vertex colour as light without any lighting, coloured block light, shadow or fog, and keeps every
     * fragment over alpha 0.0001 (no 0.1 cut). For what must stay white whatever the scene's light does to particles there
     * (the warm springs' steam on Glacio) and for glows with soft edges (the impact flash). Vertices take plain texture
     * coordinates; {@link #vertex} premultiplies colour by alpha (the blend adds colour and ignores alpha). False (nothing
     * to end) when the texture is not in the resources.
     */
    static boolean beginEmissive(PoseStack stagePose, ResourceLocation texture) {
        return hasTexture(texture) && start(stagePose, true, true, texture, true);
    }

    /**
     * Round 7 (the springs' steam on Glacio): the same unlit eyes-shader batch with normal ALPHA blending (SRC_ALPHA,
     * ONE_MINUS_SRC_ALPHA) and straight colours: the vertex colour is the colour shown (the pack's gbuffers_spidereyes
     * turns a neutral grey c into about c), the texture's alpha x the vertex alpha how much of it covers what is behind.
     * Unlike the additive batch it can darken as well as lighten, so a pale cool steam reads against bright snow too.
     * Depth-tested, no depth writes (the pack's haze behind is not darkened). False when the texture is missing.
     *
     * <p>2.8.10: found that Iris / Oculus replace this blend with SRC_ALPHA, ONE while a pack's gbuffers_spidereyes is
     * bound ({@link CoverBuffer}), so under a pack this batch adds light after all. The springs' colours were chosen on
     * photos of exactly that, so they keep it; what has to cover uses {@link #beginCover}.
     */
    static boolean beginUnlit(PoseStack stagePose, ResourceLocation texture) {
        return hasTexture(texture) && start(stagePose, false, true, texture, true);
    }

    /** 2.8.10: as {@link #beginUnlit}, really alpha-blended also under a shader pack: it can darken (CoverBuffer). */
    static boolean beginCover(PoseStack stagePose, ResourceLocation texture) {
        cover = beginUnlit(stagePose, texture);
        return cover;
    }

    /** Whether a texture of our own is in the resources (looked up once; a missing one would draw the purple checker). */
    static boolean hasTexture(ResourceLocation texture) {
        return PRESENT.computeIfAbsent(texture, t -> Minecraft.m_91087_().m_91098_().m_213713_(t).isPresent());   // getResourceManager().getResource
    }

    private static boolean start(PoseStack stagePose, boolean additive, boolean depth) {
        return start(stagePose, additive, depth, null, false);
    }

    private static boolean start(PoseStack stagePose, boolean additive, boolean depth, ResourceLocation texture, boolean glow) {
        if (open) {
            return false;
        }
        if (texture == null) {
            TextureAtlasSprite s = AirParticle.softSprite();
            if (s == null) {
                return false;
            }
            resolve(s);
        }
        emissive = glow;
        pose = stagePose.m_85850_().m_252922_();
        Minecraft mc = Minecraft.m_91087_();
        LightTexture light = mc.f_91063_.m_109154_();
        light.m_109896_();   // turnOnLightLayer
        if (glow) {
            RenderSystem.setShader(GameRenderer::m_172700_);   // getRendertypeEyesShader: unlit, the pack's gbuffers_spidereyes
        } else {
            // 2.14.0 (bug sweep T16): Minecraft's particle shader drops every fragment under alpha 0.1, so without a shader pack
            // haze and dust had hard edges, and an impact's plume was a pile of plates. A pack has a program of its own for it,
            // drawn without its cut in end() (T20).
            net.minecraft.client.renderer.ShaderInstance own = AirEffects.shaderPackInUse() ? null : soft;
            RenderSystem.setShader(own != null ? () -> own : GameRenderer::m_172829_);   // the particle shader
        }
        RenderSystem.setShaderTexture(0, texture != null ? texture : TextureAtlas.f_118260_);   // ours, or the particle atlas
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableBlend();
        premultiplied = glow && additive;
        if (premultiplied) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        } else if (additive) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        if (depth && additive) {
            WorldPicture.in();
        } else if (depth && Minecraft.m_91085_() && !AirEffects.shaderPackInUse()) {
            onALayer();
        }
        RenderSystem.depthMask(false);
        if (depth) {
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.disableDepthTest();
        }
        RenderSystem.disableCull();
        // the model-view = the stage's camera rotation, as ParticleEngine.render sets it: the vertices stay camera-relative world
        // positions, so vanilla's (cylindrical) fog and a shader pack see them exactly as they see particles
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.m_85836_();   // pushPose
        modelView.m_166856_();  // setIdentity
        modelView.m_252931_(pose);   // mulPoseMatrix
        RenderSystem.applyModelViewMatrix();
        bb = Tesselator.m_85913_().m_85915_();
        // the eyes shader takes the entity format (position, colour, uv, overlay, light, normal), particles their own
        bb.m_166779_(VertexFormat.Mode.QUADS, glow ? DefaultVertexFormat.f_85812_ : DefaultVertexFormat.f_85813_);
        open = true;
        return true;
    }

    /**
     * "Fabulous" graphics draw particles into a picture of their own, which is laid over the world afterwards by its alpha: the
     * soft edge of one puff cut away the alpha of the puff behind it. Here alpha adds up as cover does. What only adds light
     * goes onto the world's picture instead ({@link WorldPicture}).
     */
    private static void onALayer() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }

    /** Mod bus: the particle shader without its cut (assets/bons_space_program/shaders/core/soft_particle). */
    static void shaders(net.minecraftforge.client.event.RegisterShadersEvent event) {
        soft = null;
        try {
            event.registerShader(new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation("bons_space_program", "soft_particle"), DefaultVertexFormat.f_85813_), made -> soft = made);
        } catch (java.io.IOException | RuntimeException e) {
            org.apache.logging.log4j.LogManager.getLogger("Bons Space Program").warn("Bons Space Program [compat]: no shader for soft haze and dust; their edges stay hard", e);
        }
    }

    /**
     * The sprites' atlas coordinates, looked up again whenever the grain's sprite object changes (a resource reload
     * re-stitches the atlas and rebinds the sprite sets).
     */
    private static void resolve(TextureAtlasSprite grain) {
        if (grain == resolvedFor) {
            return;
        }
        resolvedFor = grain;
        uc = (grain.m_118409_() + grain.m_118410_()) * 0.5F;
        vc = (grain.m_118411_() + grain.m_118412_()) * 0.5F;
        TextureAtlasSprite soft = sprite(SOFT);
        float[] in = inset(soft != null ? soft : grain);
        u0 = in[0];
        du = in[1];
        v0 = in[2];
        dv = in[3];
        TextureAtlasSprite ramp = sprite(RAMP);
        rampOk = ramp != null;
        if (rampOk) {
            float[] r = inset(ramp);
            ru0 = r[0];
            rdu = r[1];
            rv0 = r[2];
            rdv = r[3];
        }
    }

    /** The lava sea's crust plate (air_crust), else the soft grain; null before the sprites load. */
    static TextureAtlasSprite crustSprite() {
        TextureAtlasSprite grain = AirParticle.softSprite();
        if (grain == null) {
            return null;
        }
        if (grain != crustFor) {
            crustFor = grain;
            TextureAtlasSprite c = sprite(CRUST);
            crust = c != null ? c : grain;
        }
        return crust;
    }

    /** A sprite of the particle atlas, or null when the atlas does not hold it. */
    private static TextureAtlasSprite sprite(ResourceLocation id) {
        AbstractTexture t = Minecraft.m_91087_().m_91097_().m_118506_(TextureAtlas.f_118260_);   // getTextureManager().getTexture
        if (!(t instanceof TextureAtlas atlas)) {
            return null;
        }
        TextureAtlasSprite s = atlas.m_118316_(id);   // getSprite: the missing sprite when absent
        return s == null || MissingTextureAtlasSprite.m_118071_().equals(s.m_245424_().m_246162_()) ? null : s;
    }

    /** u0, du, v0, dv such that 0..1 maps onto the sprite's first..last texel centres (never over its border). */
    private static float[] inset(TextureAtlasSprite s) {
        int w = Math.max(1, s.m_245424_().m_246492_());   // contents().width()
        int h = Math.max(1, s.m_245424_().m_245330_());   // contents().height()
        float tu = (s.m_118410_() - s.m_118409_()) / w;   // one texel in atlas u
        float tv = (s.m_118412_() - s.m_118411_()) / h;
        return new float[] {s.m_118409_() + tu * 0.5F, tu * (w - 1), s.m_118411_() + tv * 0.5F, tv * (h - 1)};
    }

    /**
     * One vertex, camera-relative, sampling the soft grain at u, v (0..1); in an emissive batch the batch's own texture at
     * u, v, with the colour premultiplied by a (what is added) and alpha 1 (the texture's alpha alone meets the test).
     */
    static void vertex(float x, float y, float z, float u, float v, float r, float g, float b, float a, int light) {
        if (emissive) {
            // position, colour, uv0, overlay (none: 0, 10), light, normal: DefaultVertexFormat.NEW_ENTITY's order
            if (premultiplied) {
                bb.m_5483_(x, y, z).m_85950_(r * a, g * a, b * a, 1F).m_7421_(u, v).m_7122_(0, 10).m_85969_(FULL_BRIGHT).m_5601_(0F, 1F, 0F).m_5752_();
            } else {
                bb.m_5483_(x, y, z).m_85950_(r, g, b, a).m_7421_(u, v).m_7122_(0, 10).m_85969_(FULL_BRIGHT).m_5601_(0F, 1F, 0F).m_5752_();
            }
            return;
        }
        bb.m_5483_(x, y, z).m_7421_(u0 + du * u, v0 + dv * v).m_85950_(r, g, b, a).m_85969_(light).m_5752_();
    }

    /** One vertex sampling the grain's opaque centre: a smooth colour, its alpha from the vertex only. */
    static void flat(float x, float y, float z, float r, float g, float b, float a, int light) {
        bb.m_5483_(x, y, z).m_7421_(uc, vc).m_85950_(r, g, b, a).m_85969_(light).m_5752_();
    }

    /**
     * One vertex sampling the ramp at u, v (0..1, clamped): the texture's alpha there is u x v, the vertex alpha a scales
     * it. Give all four corners of a quad the same colour and a. Without the ramp the vertex carries a x u x v itself.
     */
    static void ramp(float x, float y, float z, float u, float v, float r, float g, float b, float a, int light) {
        float cu = Math.max(0F, Math.min(1F, u));
        float cv = Math.max(0F, Math.min(1F, v));
        if (rampOk) {
            bb.m_5483_(x, y, z).m_7421_(ru0 + rdu * cu, rv0 + rdv * cv).m_85950_(r, g, b, a).m_85969_(light).m_5752_();
        } else {
            flat(x, y, z, r, g, b, a * cu * cv, light);
        }
    }

    /**
     * A camera-facing soft blob (the whole grain) of half-size h at camera-relative x, y, z; rx/rz (unit, horizontal)
     * and ux, uy, uz (unit) span it.
     */
    static void blob(float x, float y, float z, float h, float rx, float rz, float ux, float uy, float uz, float r, float g, float b, float a,
                     int light) {
        float ax = rx * h;
        float az = rz * h;
        float bx = ux * h;
        float by = uy * h;
        float bz = uz * h;
        vertex(x - ax - bx, y - by, z - az - bz, 0F, 1F, r, g, b, a, light);
        vertex(x - ax + bx, y + by, z - az + bz, 0F, 0F, r, g, b, a, light);
        vertex(x + ax + bx, y + by, z + az + bz, 1F, 0F, r, g, b, a, light);
        vertex(x + ax - bx, y - by, z + az - bz, 1F, 1F, r, g, b, a, light);
        quads++;
    }

    /** A blob facing the camera from any direction (the camera is at the origin): a streak's head, a glint on the sky. */
    static void facing(float x, float y, float z, float h, float r, float g, float b, float a, int light) {
        float d = (float) Math.sqrt(x * x + y * y + z * z);
        if (d < 1.0E-3F) {
            return;
        }
        float dx = x / d;
        float dy = y / d;
        float dz = z / d;
        float rl = (float) Math.sqrt(dx * dx + dz * dz);
        float rx = rl < 1.0E-3F ? 1F : -dz / rl;
        float rz = rl < 1.0E-3F ? 0F : dx / rl;
        // up = dir x right
        float ux = dy * rz;
        float uy = dz * rx - dx * rz;
        float uz = -dy * rx;
        blob(x, y, z, h, rx, rz, ux, uy, uz, r, g, b, a, light);
    }

    /** A vertical camera-facing blob (upright: up = +y), the common case for columns and plumes. */
    static void upright(float x, float y, float z, float halfW, float halfH, float r, float g, float b, float a, int light) {
        float d = (float) Math.sqrt(x * x + z * z);
        float rx = d < 1.0E-3F ? 1F : -z / d;
        float rz = d < 1.0E-3F ? 0F : x / d;
        float ax = rx * halfW;
        float az = rz * halfW;
        vertex(x - ax, y - halfH, z - az, 0F, 1F, r, g, b, a, light);
        vertex(x - ax, y + halfH, z - az, 0F, 0F, r, g, b, a, light);
        vertex(x + ax, y + halfH, z + az, 1F, 0F, r, g, b, a, light);
        vertex(x + ax, y - halfH, z + az, 1F, 1F, r, g, b, a, light);
        quads++;
    }

    /**
     * A quad from four camera-relative corners (the bottom pair at y0 / y1, the top pair at topY0 / topY1) whose alpha is
     * separable: a x (along it, end 0 -> end 1: l0 -> l1) x (up it, bottom -> top: h0 -> h1). One colour and alpha on all
     * four corners (a x max l x max h); each corner samples the ramp at (l / max l, h / max h), so the texture makes the
     * gradient and the quad looks the same in vanilla and under a pack that flat-shades particle colours.
     */
    static void sheet(float x0, float y0, float z0, float x1, float y1, float z1, float topY0, float topY1, float r, float g, float b, float a,
                      float l0, float l1, float h0, float h1, int light) {
        float lm = Math.max(l0, l1);
        float hm = Math.max(h0, h1);
        if (a <= 0F || lm <= 0F || hm <= 0F) {
            return;
        }
        float all = a * lm * hm;
        float ua = l0 / lm;
        float ub = l1 / lm;
        float va = h0 / hm;
        float vb = h1 / hm;
        ramp(x0, y0, z0, ua, va, r, g, b, all, light);
        ramp(x0, topY0, z0, ua, vb, r, g, b, all, light);
        ramp(x1, topY1, z1, ub, vb, r, g, b, all, light);
        ramp(x1, y1, z1, ub, va, r, g, b, all, light);
        quads++;
    }

    /**
     * One quad of the wall of dust (a {@link #beginTexture} batch): a parallelogram standing in a vertical plane, its bottom
     * corners at (x0, y0, z0) and (x1, y1, z1), its top ones h higher at both ends, so the texture lies on it without a
     * crease along the diagonal; u runs from ua to ub along it (the texture repeats), v from 0 at the top to 1 at the
     * bottom. One colour and alpha.
     */
    static void wall(float x0, float y0, float z0, float x1, float y1, float z1, float h, float ua, float ub, float r, float g, float b, float a,
                     int light) {
        wallPart(x0, y0, z0, x1, y1, z1, h, ua, ub, 0F, 1F, r, g, b, a, light);
    }

    /**
     * Round 9: a horizontal slice of a {@link #wall} quad: the same parallelogram (bottom corners at y0 / y1, top ones h
     * higher) carrying the texture's rows vTop (top edge) to vBottom (bottom edge), so the slice shows those rows exactly
     * where the whole quad would have put them (the rest of the quad is simply not drawn).
     */
    static void wallPart(float x0, float y0, float z0, float x1, float y1, float z1, float h, float ua, float ub, float vTop, float vBottom, float r,
                         float g, float b, float a, int light) {
        bb.m_5483_(x0, y0, z0).m_7421_(ua, vBottom).m_85950_(r, g, b, a).m_85969_(light).m_5752_();
        bb.m_5483_(x0, y0 + h, z0).m_7421_(ua, vTop).m_85950_(r, g, b, a).m_85969_(light).m_5752_();
        bb.m_5483_(x1, y1 + h, z1).m_7421_(ub, vTop).m_85950_(r, g, b, a).m_85969_(light).m_5752_();
        bb.m_5483_(x1, y1, z1).m_7421_(ub, vBottom).m_85950_(r, g, b, a).m_85969_(light).m_5752_();
        quads++;
    }

    static void end() {
        if (!open) {
            return;
        }
        open = false;
        boolean unlit = emissive;
        emissive = false;
        premultiplied = false;
        if (cover) {
            cover = false;
            CoverBuffer.cover(bb);
        } else if (unlit) {
            CoverBuffer.glow(bb);   // under a pack only the picture is written: the surface behind keeps its shine
        } else if (AirEffects.shaderPackInUse()) {
            CoverBuffer.soft(bb);   // 2.14.0 (bug sweep T20): without the particle program's cut at alpha 0.1
        } else {
            BufferUploader.m_231202_(bb.m_231175_());
        }
        WorldPicture.out();
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.m_85849_();   // popPose
        RenderSystem.applyModelViewMatrix();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        Minecraft.m_91087_().f_91063_.m_109154_().m_109891_();   // turnOffLightLayer
        draws++;
    }

    /** The render distance in blocks (at least 64). */
    static float farDistance() {
        return Math.max(64F, Minecraft.m_91087_().f_91063_.m_109152_());   // getRenderDistance, in blocks
    }
}
