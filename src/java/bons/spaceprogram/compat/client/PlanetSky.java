package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.ships.space.SpaceWorlds;
import bons.spaceprogram.ships.space.WorldInfo;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.ref.WeakReference;
import java.util.concurrent.CompletableFuture;
import net.lointain.cosmos.network.CosmosModVariables;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Matrix4f;

/**
 * 2.8.10 (B3, the owner 2026-12-22): a real sky for every world with air when no shader pack is on. Until now such a player saw
 * the biome's one flat colour with the Milky Way glued on it, day and night.
 *
 * <p>Three steps in Forge's AFTER_SKY stage:
 * <ol>
 *   <li>before Cosmic Horizons draws (priority HIGH) the flat vanilla sky is painted black: space is behind the air;</li>
 *   <li>Cosmic Horizons draws its stars, sun, moons and planets; its star box is handed out dimmed ({@link #stars}, from
 *       CosmicRenderCopyMixin) by how bright the sky is, so stars fade in at dusk and out at dawn on their own;</li>
 *   <li>after it (priority LOW) a dome of light goes over everything: {@link SkyModel}'s colour for each direction, and
 *       behind it only the share of sun and planets that the air lets through.</li>
 * </ol>
 * The dome's picture is small (half the sky, 128 x 96; the other half mirrors it) and computed on a worker thread each time
 * the sun has moved a fifth of a degree. The terrain fog takes the sky's colour at the horizon the camera looks at, so far
 * hills sink into the sky behind them. Climbing toward space the air thins and the sky turns black by day.
 *
 * <p>Nothing with a shader pack on (it draws its own sky), nothing on the Moon, Mercury and Europa (no air: black sky) and
 * nothing on worlds that are not ours. Switch: planet_sky.
 */
public final class PlanetSky {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final ResourceLocation ID = new ResourceLocation("bons_space_program", "planet_sky");
    private static final int W = 128;
    private static final int H = 96;
    private static final int SEGMENTS = 48;
    private static final int RINGS = 26;
    private static final float RADIUS = 60F;

    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static SkyModel model;
    private static boolean active;
    private static DynamicTexture texture;
    private static CompletableFuture<int[]> pending;
    private static boolean ready;
    private static float shownSun = Float.NaN;
    private static float shownThin = Float.NaN;
    private static float askedSun;
    private static float askedThin;
    /** How much the sky outshines the stars, 0 (night) to 1 (bright day). */
    private static float bright;
    private static CompoundTag starsFrom;
    private static CompoundTag starsDimmed;
    private static double starsAlpha;
    private static CompoundTag skybox;
    private static final double[] S = new double[4];
    /** fogColor: red, green, blue and brightness of five places on the horizon, darkest first. */
    private static final double[][] ACROSS = new double[5][4];
    private static long frames;
    private static long nanos;
    private static long built;

    private PlanetSky() {
    }

    static void reset() {
        world = new WeakReference<>(null);
        model = null;
        active = ready = false;
        pending = null;
        shownSun = shownThin = Float.NaN;
        starsFrom = starsDimmed = skybox = null;
    }

    static String report() {
        return frames == 0 ? "" : "planet sky " + frames + " frames, mean " + (nanos / frames / 1000) + " us, " + built + " skies computed";
    }

    /** Once per client tick (AirEffects, after it asked for the shader pack). */
    static void tick(Minecraft mc, ClientLevel level) {
        if (level != world.get()) {
            reset();
            world = new WeakReference<>(level);
            SkyModel.Air air = SkyModel.WORLDS.get(level.m_46472_().m_135782_().toString());
            model = air == null ? null : new SkyModel(air);
        }
        active = model != null && CompatConfig.planetSky() && !AirEffects.shaderPackInUse();
        if (!active) {
            return;
        }
        Tag box = CosmosModVariables.WorldVariables.get(level).skybox_data_map.m_128423_(level.m_46472_().m_135782_().toString());
        skybox = box instanceof CompoundTag c ? c : null;
        // the sky overhead decides about the stars; looked at straight up and halfway up, away from the sun
        float sun = SkyClient.sunHeight(level, 1F);
        double thin = thin(level, mc.f_91063_.m_109153_().m_90583_().f_82480_);
        model.show(0.94, Math.PI / 2.0, sun, thin, S);
        double up = 0.30 * S[0] + 0.55 * S[1] + 0.15 * S[2];
        model.show(0.45, Math.PI / 2.0, sun, thin, S);
        double half = 0.30 * S[0] + 0.55 * S[1] + 0.15 * S[2];
        float target = (float) smooth(0.07, 0.34, 0.5 * (up + half));
        bright += (target - bright) * (ready ? 0.10F : 1F);
    }

    /** The share of the air above height y: all of it at the ground, none where Cosmic Horizons' space begins. */
    private static double thin(ClientLevel level, double y) {
        WorldInfo info = SpaceWorlds.of(level);
        double top = info.atmosphereY();
        if (info.upper() == null || top <= 64.0) {
            return 1.0;
        }
        return 1.0 - smooth(Math.max(100.0, top - 330.0), top - 20.0, y);
    }

    private static double smooth(double a, double b, double v) {
        double t = Math.max(0.0, Math.min(1.0, (v - a) / (b - a)));
        return t * t * (3.0 - 2.0 * t);
    }

    /**
     * CosmicRenderCopyMixin: the tag Cosmic Horizons is about to read. For this world's star box it answers with one that
     * is dimmed to the sky's brightness and no longer fades by Cosmic Horizons' own day and night (Glacio's and Dark
     * Earth's stars shone by day and went out at night); null = nothing of ours, use the tag as it is.
     */
    public static CompoundTag stars(CompoundTag tag) {
        if (!active || tag != skybox || tag == null) {
            return null;
        }
        double a = tag.m_128459_("alpha") * (1.0 - bright);
        if (starsFrom != tag) {
            starsFrom = tag;
            starsDimmed = tag.m_6426_();
            starsDimmed.m_128473_("fade");
            starsAlpha = -1.0;
        }
        if (Math.abs(a - starsAlpha) > 0.25) {
            starsAlpha = a;
            starsDimmed.m_128347_("alpha", a);
        }
        return starsDimmed;
    }

    private static boolean drawing(RenderLevelStageEvent event) {
        return active && event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY && Minecraft.m_91087_().f_91073_ == world.get()
                && event.getCamera().m_167685_() == FogType.NONE;
    }

    /** Blindness or Darkness: Minecraft leaves its sky out then. */
    private static boolean blinded(Camera camera) {
        return camera.m_90592_() instanceof LivingEntity e && (e.m_21023_(MobEffects.f_19610_) || e.m_21023_(MobEffects.f_216964_));
    }

    /** AFTER_SKY, priority HIGH: black behind Cosmic Horizons' stars and planets. */
    static void backdrop(RenderLevelStageEvent event) {
        if (!drawing(event) || !ready || blinded(event.getCamera())) {
            return;
        }
        RenderSystem.clearColor(0F, 0F, 0F, 1F);
        RenderSystem.clear(16384, Minecraft.f_91002_);   // the colour buffer only: nothing but the flat sky is in it yet
        float[] fog = RenderSystem.getShaderFogColor();
        RenderSystem.clearColor(fog[0], fog[1], fog[2], 1F);
    }

    /** AFTER_SKY, priority LOW, before the gas giants' veil: the air itself. */
    static void draw(RenderLevelStageEvent event) {
        if (!drawing(event)) {
            return;
        }
        if (blinded(event.getCamera())) {   // nothing but sky is in the picture yet: the dark takes its place
            float[] dark = RenderSystem.getShaderFogColor();
            RenderSystem.clearColor(dark[0], dark[1], dark[2], 1F);
            RenderSystem.clear(16384, Minecraft.f_91002_);
            return;
        }
        long t0 = System.nanoTime();
        ClientLevel level = world.get();
        Vec3 cam = event.getCamera().m_90583_();
        float pt = event.getPartialTick();
        float sun = SkyClient.sunHeight(level, pt);
        boolean west = SkyClient.sunX(level, pt) < 0F;
        update(sun, (float) thin(level, cam.f_82480_));
        if (!ready) {
            return;
        }
        // a dust storm or a storm's front hangs in front of the sky as it does in front of the hills
        float storm = Math.max(0F, Math.min(0.92F, PlanetWeatherRenderer.dustStrength() * 0.92F));
        float[] fog = RenderSystem.getShaderFogColor();
        Matrix4f pose = event.getPoseStack().m_85850_().m_252922_();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.setShader(GameRenderer::m_172817_);   // position_tex: no fog of its own
        RenderSystem.setShaderTexture(0, ID);
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.m_85836_();
        modelView.m_166856_();
        RenderSystem.applyModelViewMatrix();
        BufferBuilder bb = Tesselator.m_85913_().m_85915_();
        bb.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85817_);
        for (int k = 0; k < RINGS; k++) {
            float v0 = (float) k / RINGS;
            float v1 = (float) (k + 1) / RINGS;
            float y0 = (float) elevation(v0);
            float y1 = (float) elevation(v1);
            float h0 = (float) Math.sqrt(Math.max(0F, 1F - y0 * y0));
            float h1 = (float) Math.sqrt(Math.max(0F, 1F - y1 * y1));
            for (int i = 0; i < SEGMENTS; i++) {
                corner(bb, pose, i, y0, h0, v0, west);
                corner(bb, pose, i, y1, h1, v1, west);
                corner(bb, pose, i + 1, y1, h1, v1, west);
                corner(bb, pose, i + 1, y0, h0, v0, west);
            }
        }
        BufferUploader.m_231202_(bb.m_231175_());
        if (storm > 0.01F) {
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::m_172811_);   // position_color
            bb.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85815_);
            for (int k = 0; k < 6; k++) {
                float y0 = 1F - k / 3F;
                float y1 = 1F - (k + 1) / 3F;
                float h0 = (float) Math.sqrt(Math.max(0F, 1F - y0 * y0));
                float h1 = (float) Math.sqrt(Math.max(0F, 1F - y1 * y1));
                for (int i = 0; i < 24; i++) {
                    double a0 = i * Math.PI / 12.0;
                    double a1 = (i + 1) * Math.PI / 12.0;
                    veil(bb, pose, a0, y0, h0, fog, storm);
                    veil(bb, pose, a0, y1, h1, fog, storm);
                    veil(bb, pose, a1, y1, h1, fog, storm);
                    veil(bb, pose, a1, y0, h0, fog, storm);
                }
            }
            BufferUploader.m_231202_(bb.m_231175_());
        }
        modelView.m_85849_();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        frames++;
        nanos += System.nanoTime() - t0;
    }

    private static void veil(BufferBuilder bb, Matrix4f pose, double a, float y, float h, float[] fog, float alpha) {
        bb.m_252986_(pose, (float) Math.cos(a) * h * RADIUS, y * RADIUS, (float) Math.sin(a) * h * RADIUS).m_85950_(fog[0], fog[1], fog[2], alpha).m_5752_();
    }

    /** One corner of the dome: segment i counts the azimuth from the sun (it crosses the sky in the x-y plane). */
    private static void corner(BufferBuilder bb, Matrix4f pose, int i, float y, float h, float v, boolean west) {
        double az = i * Math.PI * 2.0 / SEGMENTS;
        float x = (float) Math.cos(az) * h;
        float z = (float) Math.sin(az) * h;
        double u = az <= Math.PI ? az / Math.PI : 2.0 - az / Math.PI;
        // texel centres at both ends: azimuth 0 and pi are drawn exactly
        float tu = (float) ((0.5 + u * (W - 1)) / W);
        float tv = (0.5F + v * (H - 1)) / H;
        bb.m_252986_(pose, (west ? -x : x) * RADIUS, y * RADIUS, z * RADIUS).m_7421_(tu, tv).m_5752_();
    }

    /** The picture's rows: v 0 = zenith, 0.875 = horizon, 1 = nadir; close together at the horizon, where a sky changes most. */
    private static double elevation(double v) {
        if (v <= 0.875) {
            double t = 1.0 - v / 0.875;
            return Math.sin(Math.PI / 2.0 * t * t);
        }
        return -Math.sin(Math.PI / 2.0 * (v - 0.875) / 0.125);
    }

    /** Takes a finished picture and asks for the next one when the sun or the height has moved. */
    private static void update(float sun, float thin) {
        if (pending != null && pending.isDone()) {
            int[] px;
            try {
                px = pending.join();
            } catch (RuntimeException e) {
                pending = null;
                active = false;
                model = null;
                LOG.error("Bons Space Program [compat]: the planet sky could not be computed; Cosmic Horizons' own sky stays", e);
                return;
            }
            pending = null;
            upload(px);
            shownSun = askedSun;
            shownThin = askedThin;
            ready = true;
            built++;
        }
        if (pending != null) {
            return;
        }
        // the sun's height changes by 0.0035 in a fifth of a degree at the horizon, where the sky changes fastest
        if (Float.isNaN(shownSun) || Math.abs(sun - shownSun) > (Math.abs(sun) < 0.35F ? 0.0035F : 0.010F) || Math.abs(thin - shownThin) > 0.012F) {
            askedSun = sun;
            askedThin = thin;
            SkyModel m = model;
            if (Float.isNaN(shownSun)) {
                pending = CompletableFuture.completedFuture(paint(m, sun, thin));   // the first one at once: no flash of the old sky
                update(sun, thin);
                return;
            }
            pending = CompletableFuture.supplyAsync(() -> paint(m, sun, thin), Util.m_183991_());
        }
    }

    /** The half sky as ABGR texels: the air's own light (it is added), and in alpha how much it hides of what is behind. */
    private static int[] paint(SkyModel m, double sun, double thin) {
        int[] px = new int[W * H];
        double[] o = new double[4];
        for (int row = 0; row < H; row++) {
            double mu = elevation((double) row / (H - 1));
            // below the horizon: the horizon's own light, closed (distant ground lies in it: it has to match the fog), and
            // from 20 degrees down on darkening a little
            double below = mu < 0.0 ? Math.min(1.0, -mu * 12.0) : 0.0;
            double dark = 1.0 - 0.45 * Math.min(1.0, Math.max(0.0, -mu - 0.34) * 1.6);
            for (int col = 0; col < W; col++) {
                m.show(Math.max(mu, 0.0), Math.PI * col / (W - 1), sun, thin, o);
                double a = 1.0 - o[3] * (1.0 - below * thin);
                px[row * W + col] = byteOf(a) << 24 | byteOf(o[2] * dark) << 16 | byteOf(o[1] * dark) << 8 | byteOf(o[0] * dark);
            }
        }
        return px;
    }

    private static int byteOf(double v) {
        return (int) Math.round(Math.max(0.0, Math.min(1.0, v)) * 255.0);
    }

    private static void upload(int[] px) {
        if (texture == null) {
            texture = new DynamicTexture(W, H, false);
            Minecraft.m_91087_().m_91097_().m_118495_(ID, texture);
            texture.m_117966_();
            GlStateManager._texParameter(3553, 10242, 33071);   // GL_TEXTURE_2D, WRAP_S / WRAP_T, CLAMP_TO_EDGE
            GlStateManager._texParameter(3553, 10243, 33071);
        }
        NativeImage img = texture.m_117991_();
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                img.m_84988_(x, y, px[y * W + x]);
            }
        }
        texture.m_117985_();
        texture.m_117960_(true, false);   // smooth; after every upload, which sets the hard-edged filter again
    }

    /**
     * The fog's colour (Forge event, priority HIGH: storms, the giants' decks and lightning tint it after this): the sky at
     * the horizon the camera looks at, so the farthest ground disappears into it. One colour has to do for the whole view:
     * towards a low sun it is taken from the sky beside the glow (the glow's own white painted every far hill white).
     */
    static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (!active || Minecraft.m_91087_().f_91073_ != world.get()) {
            return;
        }
        Camera camera = event.getCamera();
        if (camera.m_167685_() != FogType.NONE || blinded(camera)) {
            return;   // under water, in lava, blinded or in the dark: vanilla's own colour
        }
        ClientLevel level = world.get();
        float pt = (float) event.getPartialTick();
        float sun = SkyClient.sunHeight(level, pt);
        float side = SkyClient.sunX(level, pt) < 0F ? -1F : 1F;
        org.joml.Vector3f look = camera.m_253058_();
        double len = Math.max(1.0E-4, Math.sqrt(look.x * look.x + look.z * look.z));
        double az = Math.acos(Math.max(-1.0, Math.min(1.0, look.x * side / len)));
        // looking steeply up or down the azimuth means little: ease it to the side view
        double flat = smooth(0.05, 0.5, len);
        az = Math.PI / 2.0 + (az - Math.PI / 2.0) * flat;
        double thin = thin(level, camera.m_90583_().f_82480_);
        // five looks along the horizon across the view, the three darkest averaged
        for (int i = 0; i < 5; i++) {
            model.show(0.0, Math.min(Math.PI, Math.abs(az + (i - 2) * 0.32)), sun, thin, S);
            double light = 0.30 * S[0] + 0.55 * S[1] + 0.15 * S[2];
            int at = i;
            while (at > 0 && ACROSS[at - 1][3] > light) {
                System.arraycopy(ACROSS[at - 1], 0, ACROSS[at], 0, 4);
                at--;
            }
            System.arraycopy(S, 0, ACROSS[at], 0, 3);
            ACROSS[at][3] = light;
        }
        event.setRed((float) ((ACROSS[0][0] + ACROSS[1][0] + ACROSS[2][0]) / 3.0));
        event.setGreen((float) ((ACROSS[0][1] + ACROSS[1][1] + ACROSS[2][1]) / 3.0));
        event.setBlue((float) ((ACROSS[0][2] + ACROSS[1][2] + ACROSS[2][2]) / 3.0));
    }
}
