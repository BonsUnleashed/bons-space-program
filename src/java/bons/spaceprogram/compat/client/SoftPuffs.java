package bons.spaceprogram.compat.client;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/**
 * 2.6.18 photo review (session C6, the owner's pack; lane air_big): steam and vapour as soft quads of our own instead of
 * particles: the warm springs' steam (A10), the plume feet's vapour (A4), the fumaroles' jets (A17 g) and the dawn mist
 * (A17 b).
 *
 * <p>Why: Minecraft's translucent particles write depth, and under the owner's pack every light sample of its volumetric
 * light past the nearest translucent depth is multiplied by what gbuffers_textured wrote there (translucentMult: 0.6 to
 * 0.8 for a pale puff, composite1 / volumetricLight.glsl). So pale steam in hazy air came out as dark smudges (Glacio's
 * springs against the sky and the frost caps, Mars' dawn vapour on the plain), and Mercury's steam, the 16 x 16 grain at a
 * low alpha over the black sky, read as dark smoke. These puffs write no depth (the volumetric light passes them, as it
 * passes the dust devils' columns, which read pale in the same frames), use the 128 x 128 soft grain (FarQuads) and keep
 * a dense core.
 *
 * <p>Each puff: position, velocity (with its kind's drag), size growing over its life, colour, alpha, the world's light
 * where it is (looked up every 8 ticks; a spring's pool lamp lights its steam amber at dusk). Drawn far to near in one
 * batch in AFTER_PARTICLES, depth-tested, after the walls and columns. Kinds: STEAM rises and slows (drag 0.985), JET
 * shoots up and stops (0.955: a vent's jet that spreads into a cloud), MIST drifts and barely rises (0.995), drawn
 * flattened (1.7 x wider than tall: ground mist). A puff the camera is inside fades out (no screen-filling quads).
 * Budget: at most 900 alive (new ones are dropped beyond that and counted); the emitters apply the Particles setting.
 *
 * <p>2.6.18 photo review (session C8: Glacio's steam came out as a brown column with dark grey puffs on top, by day too):
 * two causes in the light, not in the drawing. A puff rising through a frost cap's solid blocks read the light inside
 * them (0: black) and kept it for up to 8 ticks; now a puff inside an opaque block keeps its last light. And the pool's
 * lamp (ochre froglight, block light 15) lit the whole column through the owner's pack's coloured light (its light volume
 * gives block light the lamp's ochre): the steam was orange-brown by day. A lamp-lit puff ({@link #addLamp}) now takes
 * the lamp's light only as the sky darkens (none by day, all at night), carried from where it left the pool and fading
 * gently as it rises (0.6 a block), so by day the steam is white (sunlit, grey-white in a cap's shade) and at dusk the
 * column glows from below.
 */
final class SoftPuffs {
    static final int STEAM = 0;
    static final int JET = 1;
    static final int MIST = 2;
    static final int MAX = 900;
    private static final double[] X = new double[MAX];
    private static final double[] Y = new double[MAX];
    private static final double[] Z = new double[MAX];
    private static final double[] XO = new double[MAX];
    private static final double[] YO = new double[MAX];
    private static final double[] ZO = new double[MAX];
    private static final float[] VX = new float[MAX];
    private static final float[] VY = new float[MAX];
    private static final float[] VZ = new float[MAX];
    private static final float[] SIZE = new float[MAX];
    private static final float[] GROW = new float[MAX];
    private static final float[] R = new float[MAX];
    private static final float[] G = new float[MAX];
    private static final float[] B = new float[MAX];
    private static final float[] A = new float[MAX];
    private static final int[] AGE = new int[MAX];
    private static final int[] LIFE = new int[MAX];
    private static final int[] LIGHT = new int[MAX];
    /** Lamp-lit puffs: the block light they left the lamp with (0..15), and the height they left it at; -1 = not lamp-lit. */
    private static final float[] LAMP = new float[MAX];
    private static final double[] Y0 = new double[MAX];
    private static final byte[] KIND = new byte[MAX];
    /** An engine's puff (2.8.10): under a shader pack it is drawn unlit, see {@link #engines}. */
    private static final boolean[] ENGINE = new boolean[MAX];
    private static final float[] TINT = new float[3];
    private static final long[] ORDER = new long[MAX];
    private static int n;
    private static ClientLevel world;
    private static long made;
    private static long dropped;
    private static int peak;

    private SoftPuffs() {
    }

    static void reset() {
        n = 0;
        world = null;
    }

    static String report() {
        return made == 0 ? "" : "soft puffs " + made + " (peak alive " + peak + ", dropped " + dropped + ")";
    }

    /** How many are alive (the emitters keep their own share small). */
    static int alive() {
        return n;
    }

    /**
     * A puff at x, y, z moving vx, vy, vz blocks a tick: half-size size growing to size x (1 + grow) over life ticks,
     * colour r, g, b (0..1), core alpha a, kind STEAM, JET or MIST. False when the budget is full.
     */
    static boolean add(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, float size, float grow, int life, float r,
                       float g, float b, float a, int kind) {
        return put(level, x, y, z, vx, vy, vz, size, grow, life, r, g, b, a, kind, -1F);
    }

    /** As {@link #add}, for an engine's smoke, steam or kicked-up dust (ExhaustPuffs). */
    static boolean addEngine(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, float size, float grow, int life,
                             float r, float g, float b, float a, int kind) {
        if (!put(level, x, y, z, vx, vy, vz, size, grow, life, r, g, b, a, kind, -1F)) {
            return false;
        }
        ENGINE[n - 1] = true;
        return true;
    }

    /**
     * As {@link #add}, for a puff leaving a lamp-lit pool (a warm spring): it takes the block light there (0..15) only as
     * the sky darkens, fading 0.6 a block as it rises, never the lamp's colour by day.
     */
    static boolean addLamp(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, float size, float grow, int life,
                           float r, float g, float b, float a, int kind) {
        int block = level.m_45517_(net.minecraft.world.level.LightLayer.BLOCK, BlockPos.m_274561_(x, y, z));   // getBrightness(BLOCK, pos)
        return put(level, x, y, z, vx, vy, vz, size, grow, life, r, g, b, a, kind, block);
    }

    private static boolean put(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, float size, float grow, int life,
                               float r, float g, float b, float a, int kind, float lamp) {
        if (level != world) {
            n = 0;
            world = level;
        }
        if (n >= MAX) {
            dropped++;
            return false;
        }
        int i = n++;
        LAMP[i] = lamp;
        Y0[i] = y;
        X[i] = XO[i] = x;
        Y[i] = YO[i] = y;
        Z[i] = ZO[i] = z;
        VX[i] = (float) vx;
        VY[i] = (float) vy;
        VZ[i] = (float) vz;
        SIZE[i] = size;
        GROW[i] = grow;
        LIFE[i] = Math.max(2, life);
        AGE[i] = 0;
        R[i] = r;
        G[i] = g;
        B[i] = b;
        A[i] = a;
        KIND[i] = (byte) kind;
        ENGINE[i] = false;
        LIGHT[i] = light(level, i, -1);
        made++;
        peak = Math.max(peak, n);
        return true;
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (level != world) {
            n = 0;
            world = level;
            return;
        }
        if (n == 0 || mc.m_91104_()) {
            return;
        }
        boolean relight = (level.m_46467_() & 7L) == 0L;
        int i = 0;
        while (i < n) {
            if (++AGE[i] >= LIFE[i]) {
                remove(i);
                continue;   // the last one moved into i: look at it next
            }
            XO[i] = X[i];
            YO[i] = Y[i];
            ZO[i] = Z[i];
            float drag = KIND[i] == JET ? 0.955F : KIND[i] == MIST ? 0.995F : 0.985F;
            VX[i] *= drag;
            VY[i] *= drag;
            VZ[i] *= drag;
            X[i] += VX[i];
            Y[i] += VY[i];
            Z[i] += VZ[i];
            if (relight) {
                LIGHT[i] = light(level, i, LIGHT[i]);
            }
            i++;
        }
    }

    private static void remove(int i) {
        int last = --n;
        if (i == last) {
            return;
        }
        X[i] = X[last];
        Y[i] = Y[last];
        Z[i] = Z[last];
        XO[i] = XO[last];
        YO[i] = YO[last];
        ZO[i] = ZO[last];
        VX[i] = VX[last];
        VY[i] = VY[last];
        VZ[i] = VZ[last];
        SIZE[i] = SIZE[last];
        GROW[i] = GROW[last];
        R[i] = R[last];
        G[i] = G[last];
        B[i] = B[last];
        A[i] = A[last];
        AGE[i] = AGE[last];
        LIFE[i] = LIFE[last];
        LIGHT[i] = LIGHT[last];
        LAMP[i] = LAMP[last];
        Y0[i] = Y0[last];
        KIND[i] = KIND[last];
        ENGINE[i] = ENGINE[last];
    }

    /**
     * Puff i's packed light (sky << 20 | block << 4): the world's light where it is; inside an opaque block (a frost cap it
     * rises through) the last light it had (the light in there is 0: it drew black); a lamp-lit puff's block light is the
     * lamp's, fading with height, times how dark the sky has grown (none by day).
     */
    private static int light(ClientLevel level, int i, int last) {
        BlockPos pos = BlockPos.m_274561_(X[i], Y[i], Z[i]);
        if (last >= 0 && level.m_8055_(pos).m_60815_()) {   // getBlockState(pos).canOcclude()
            return last;
        }
        int packed = LevelRenderer.m_109541_(level, pos);   // getLightColor(level, pos)
        if (LAMP[i] < 0F) {
            return packed;
        }
        int sky = (packed >> 20) & 0xF;
        float night = Math.max(0F, Math.min(1F, (0.85F - level.m_104805_(1.0F)) / 0.45F));   // ClientLevel.getSkyDarken: 1 by day
        float lamp = Math.max(0F, LAMP[i] - 0.6F * (float) (Y[i] - Y0[i])) * night;
        return sky << 20 | Math.round(lamp) << 4;
    }

    /** The soft glow of the emissive batch (tools/make_dust_texture.py: premultiplied, linear, clamped). */
    static final net.minecraft.resources.ResourceLocation GLOW = new net.minecraft.resources.ResourceLocation("bons_space_program",
            "textures/environment/air_glow_soft.png");
    /** Round 7: the springs' steam puff (white, the soft profile in alpha; linear, clamped). */
    static final net.minecraft.resources.ResourceLocation STEAM_TEX = new net.minecraft.resources.ResourceLocation("bons_space_program",
            "textures/environment/air_steam_soft.png");
    /**
     * Round 7: the springs' steam colours: a cool pale white (by day), the pool lamp's amber (as the sky darkens). COOL
     * keeps green x blue under red: the pack's gbuffers_spidereyes brightens any colour with g x b > r (its Warden rule).
     */
    private static final float[] COOL = {0.74F, 0.79F, 0.93F};
    private static final float[] AMBER = {1.0F, 0.70F, 0.38F};
    private static boolean loggedGlow;

    /**
     * AFTER_PARTICLES, after the walls and columns: the lit puffs far to near in one batch, then the lamp-lit puffs (the
     * warm springs' steam) far to near in one unlit batch (round 7: alpha-blended; round 6 drew them additive, below).
     *
     * <p>2.6.18 photo review (session C9): on Glacio the springs' steam stayed a red-brown column by day although every
     * puff went out with sky light 15, block light 0 (the lamp is off by day: getSkyDarken 1.0 at noon) and a white colour
     * (0.95, 0.97, 1.0) at alpha 0.6-0.8, the same as the Mercury jets and the Mars walls that read pale. The frame shows the
     * difference is in the light the owner's pack gives a particle THERE: the steam's own lit colour, estimated from its
     * blend over the frost cap (alpha ~0.6), is about sRGB (224, 157, 132); a vanilla white particle in the same frame (a
     * snowflake) is (219, 193, 175), the sunlit snow (251, 228, 216), the snow in a cap's shade a bluish (185, 172, 191).
     * The steam gets a light far redder than sunlight, near the pool; of the pack's lighting terms that depend on where a
     * particle stands, the shadow would make it bluer and darker (as the shaded snow), and the coloured block light
     * (COLORED_LIGHTING 256 in the owner's settings: a light volume flooded from the ochre lamp) would make it ochre.
     * Whichever it is, the springs' steam is no longer lit by the pack at all: Minecraft's eyes shader (the pack's unlit
     * gbuffers_spidereyes), its colour set here from the sky light it stands in, the daylight and, only as the sky darkens,
     * the lamp's amber. Round 6 drew it additive (FarQuads.beginEmissive), which can only lighten: session C10 showed it
     * lost against sunlit snow and Glacio's bright sky. Round 7 draws it alpha-blended (FarQuads.beginUnlit), a cool pale
     * colour that is darker than sunlit snow and lighter than the sky. What it cannot follow is the pack's shadow map (a
     * cap's shade): the CPU does not know it, so steam in shade is as pale as steam in sun, a little dimmer only where a
     * roof lowers the sky light.
     */
    static void draw(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (n == 0 || level == null || level != world) {
            return;
        }
        Vec3 cam = event.getCamera().m_90583_();
        float pt = event.getPartialTick();
        for (int i = 0; i < n; i++) {
            double dx = XO[i] + (X[i] - XO[i]) * pt - cam.f_82479_;
            double dy = YO[i] + (Y[i] - YO[i]) * pt - cam.f_82480_;
            double dz = ZO[i] + (Z[i] - ZO[i]) * pt - cam.f_82481_;
            float d2 = (float) (dx * dx + dy * dy + dz * dz);
            ORDER[i] = ((long) Float.floatToIntBits(d2) << 32) | i;   // d2 >= 0: its bits sort as its value
        }
        Arrays.sort(ORDER, 0, n);
        boolean anyGlow = false;
        boolean anyEngine = false;
        // 2.8.10: Minecraft's particle shader drops every fragment under alpha 0.1, so without a shader pack a thin puff was a
        // flat disc with a hard edge. Its eyes shader keeps them; it knows no light, so the light is worked out here
        boolean pack = AirEffects.shaderPackInUse();
        boolean soft = !pack && FarQuads.beginUnlit(event.getPoseStack(), STEAM_TEX);
        if (soft || FarQuads.begin(event.getPoseStack(), false)) {
            for (int k = n - 1; k >= 0; k--) {
                int i = (int) (ORDER[k] & 0xFFFFFFFFL);
                if (pack && ENGINE[i]) {
                    anyEngine = true;
                    continue;   // drawn unlit below
                }
                if (LAMP[i] >= 0F) {
                    anyGlow = true;
                    continue;   // drawn unlit below
                }
                float a = alpha(i, pt, cam);
                if (a < 0.02F) {
                    continue;
                }
                float x = (float) (XO[i] + (X[i] - XO[i]) * pt - cam.f_82479_);
                float y = (float) (YO[i] + (Y[i] - YO[i]) * pt - cam.f_82480_);
                float z = (float) (ZO[i] + (Z[i] - ZO[i]) * pt - cam.f_82481_);
                float size = size(i, pt);
                float lit = soft ? brightness(level, LIGHT[i], pt) : 1F;
                if (KIND[i] == MIST) {
                    FarQuads.upright(x, y, z, size * 1.7F, size, R[i] * lit, G[i] * lit, B[i] * lit, a, LIGHT[i]);
                } else {
                    FarQuads.facing(x, y, z, size, R[i] * lit, G[i] * lit, B[i] * lit, a, LIGHT[i]);
                }
            }
            FarQuads.end();
        }
        // daylight: 1 by day, about 0.36 at the dusk of the photo plan (time 12500), 0 at night
        float day = Math.max(0F, Math.min(1F, (level.m_104805_(pt) - 0.2F) / 0.8F));   // ClientLevel.getSkyDarken
        if (anyEngine) {
            engines(event, level, cam, pt, day);
        }
        // round 7 (session C10 on build AA: the additive white of round 6 was gone against sunlit snow and the bright
        // olive sky, and barely there at dusk): the springs' steam is drawn UNLIT and ALPHA-blended (FarQuads.beginUnlit:
        // the pack's gbuffers_spidereyes, still no lighting, no coloured block light, no shadow, no depth writes), far to
        // near, in a cool pale white a little darker and bluer than sunlit snow by day, dimmed toward dusk and night and
        // lifted there by the pool lamp's amber. work/r7_contrast.py computes what the column does to every background of
        // the photos (the table in NOTES, section "Seventh look round"). Unlit through the eyes shader, the brightest a
        // white puff can show is about sRGB 205 under the pack: always darker than sunlit snow, lighter than the sky
        if (!anyGlow || !FarQuads.beginUnlit(event.getPoseStack(), STEAM_TEX)) {
            return;
        }
        float k = 0.30F + 0.70F * day;
        for (int j = n - 1; j >= 0; j--) {   // far to near
            int i = (int) (ORDER[j] & 0xFFFFFFFFL);
            if (LAMP[i] < 0F) {
                continue;
            }
            float a = alpha(i, pt, cam);
            if (a < 0.01F) {
                continue;
            }
            int sky = (LIGHT[i] >> 20) & 0xF;
            int lamp = (LIGHT[i] >> 4) & 0xF;   // the lamp's light, already faded with height and scaled by the dark
            float skyF = 0.85F + 0.15F * (sky / 15F) * (sky / 15F);   // a little dimmer only under a roof
            float am = 0.55F * lamp / 15F;
            float r = Math.min(1F, COOL[0] * k * skyF + AMBER[0] * am);
            float g = Math.min(1F, COOL[1] * k * skyF + AMBER[1] * am);
            float b = Math.min(1F, COOL[2] * k * skyF + AMBER[2] * am);
            if (!loggedGlow) {
                loggedGlow = true;
                org.apache.logging.log4j.LogManager.getLogger("Bons Space Program").info(
                        "Bons Space Program [compat]: spring steam drawn unlit: puff at {} {} {} sky light {} lamp {} (sky darken {}), colour {} {} {} alpha {}",
                        Math.round(X[i]), Math.round(Y[i]), Math.round(Z[i]), sky, lamp, level.m_104805_(pt), r, g, b, a);
            }
            float x = (float) (XO[i] + (X[i] - XO[i]) * pt - cam.f_82479_);
            float y = (float) (YO[i] + (Y[i] - YO[i]) * pt - cam.f_82480_);
            float z = (float) (ZO[i] + (Z[i] - ZO[i]) * pt - cam.f_82481_);
            FarQuads.facing(x, y, z, size(i, pt), r, g, b, a, LIGHT[i]);
        }
        FarQuads.end();
    }

    /**
     * 2.8.10 (B1, the look under a shader pack): the pack's particle program drops every fragment under alpha 0.1 and lit the
     * engines' puffs near black: steam by day was a row of hard dark discs. So under a pack they go through the eyes program
     * (unlit, soft to the edge), alpha-blended ({@link FarQuads#beginCover}), and their light is worked out here. Far to
     * near, as ORDER is sorted.
     */
    private static void engines(RenderLevelStageEvent event, ClientLevel level, Vec3 cam, float pt, float day) {
        if (!FarQuads.beginCover(event.getPoseStack(), STEAM_TEX)) {
            return;
        }
        for (int j = n - 1; j >= 0; j--) {
            int i = (int) (ORDER[j] & 0xFFFFFFFFL);
            if (!ENGINE[i]) {
                continue;
            }
            float a = alpha(i, pt, cam);
            if (a < 0.01F) {
                continue;
            }
            engineColour(level, i, day);
            float x = (float) (XO[i] + (X[i] - XO[i]) * pt - cam.f_82479_);
            float y = (float) (YO[i] + (Y[i] - YO[i]) * pt - cam.f_82480_);
            float z = (float) (ZO[i] + (Z[i] - ZO[i]) * pt - cam.f_82481_);
            float size = size(i, pt);
            if (KIND[i] == MIST) {
                FarQuads.upright(x, y, z, size * 1.7F, size, TINT[0], TINT[1], TINT[2], a, LIGHT[i]);
            } else {
                FarQuads.facing(x, y, z, size, TINT[0], TINT[1], TINT[2], a, LIGHT[i]);
            }
        }
        FarQuads.end();
    }

    /**
     * What the eyes program and the pack's tone curve make of a grey: SHOWN[k] of full white on the screen for a vertex
     * colour GIVEN[k] (the program's 1.5 c^1.5 less its bright term, squared back to linear light with the rest of the
     * picture, then the tone curve of Complementary; 0.8, about 205 of 255, is all it can show).
     */
    private static final float[] SHOWN = {0F, 0.08F, 0.20F, 0.31F, 0.39F, 0.55F, 0.70F, 0.78F, 0.804F};
    private static final float[] GIVEN = {0F, 0.149F, 0.267F, 0.357F, 0.421F, 0.563F, 0.757F, 0.930F, 1F};

    private static float given(float shown) {
        for (int k = 1; k < SHOWN.length; k++) {
            if (shown < SHOWN[k]) {
                return GIVEN[k - 1] + (GIVEN[k] - GIVEN[k - 1]) * (shown - SHOWN[k - 1]) / (SHOWN[k] - SHOWN[k - 1]);
            }
        }
        return 1F;
    }

    /** The pack's moonlight, against its daylight: red, green, blue. */
    private static final float[] NIGHT = {0.82F, 0.95F, 1.26F};
    /** The brightest white asked of the pack (1 = full white on the screen), a little over what plain white shows there. */
    private static final float BRIGHTEST = 0.86F;

    /**
     * TINT = the vertex colour that shows engine puff i as bright as its own colour in the light it stands in: the daylight at
     * its sky light (a quarter of it left at night, bluish; falling off slowly under a partly covered sky, as the pack lights
     * the ground there) and the light of blocks.
     *
     * <p>White must not come out darker than the sky behind it, least of all in blue. The pack keeps its picture in eleven,
     * eleven and ten bits (R11F_G11F_B10F), and every see-through layer that is darker than what it covers, however faint, is
     * rounded down by a whole step there: 1/64 to 1/128 in red and green, 1/32 to 1/64 in blue. Six faint grey puffs so turned
     * the Earth's sky from (194, 205, 221) to (194, 204, 205), a yellow smudge. So pale puffs in daylight are shown as bright
     * as the program can: its bright term for green x blue over red lifts white by a tenth when red is held a little lower
     * (0.955, 1, 1). Everything else keeps clear of that program's terms for single creatures (Warden, Enderman, Copper
     * Golem), which would push the hue, and gets a little more blue for what the rounding takes.
     */
    private static void engineColour(ClientLevel level, int i, float day) {
        float pale = Math.max(0F, Math.min(1F, (Math.min(R[i], Math.min(G[i], B[i])) - 0.6F) / 0.2F));
        pale = pale * pale * (3F - 2F * pale);
        float open = (float) Math.sqrt(((LIGHT[i] >> 20) & 0xF) / 15F);
        float sun = open * 0.95F * day;
        float moon = open * 0.24F * (1F - day);
        float block = LightTexture.m_234316_(level.m_6042_(), (LIGHT[i] >> 4) & 0xF) * 0.60F;
        float lift = 1F + 0.14F * pale * day;
        float r = R[i] * Math.min(0.95F, sun + moon * NIGHT[0] + block) * lift;
        float g = G[i] * Math.min(0.95F, sun + moon * NIGHT[1] + block) * lift;
        float b = B[i] * Math.min(0.95F, sun + moon * NIGHT[2] + block) * lift * (1.08F - 0.08F * pale);
        float most = Math.max(r, Math.max(g, b));
        if (most > BRIGHTEST) {   // all three together: the hue stays
            float down = BRIGHTEST / most;
            r *= down;
            g *= down;
            b *= down;
            most = BRIGHTEST;
        }
        r = given(r);
        g = given(g);
        b = given(b);
        if (most > 0.80F && Math.min(r, Math.min(g, b)) > 0.9F) {
            r -= 0.045F * (most - 0.80F) / (BRIGHTEST - 0.80F);
        } else {
            if (g * b > r) {
                float down = (float) Math.sqrt(r / (g * b));
                g *= down;
                b *= down;
            }
            g = Math.max(g, r * b);
            b = Math.max(b, r * g);
        }
        TINT[0] = r;
        TINT[1] = g;
        TINT[2] = b;
    }

    /** About what Minecraft's light map gives for a packed light (its curve at the standard brightness), 0.04 to 1. */
    private static float brightness(ClientLevel level, int packed, float pt) {
        float sky = LightTexture.m_234316_(level.m_6042_(), (packed >> 20) & 0xF) * (level.m_104805_(pt) * 0.95F + 0.05F);
        float block = LightTexture.m_234316_(level.m_6042_(), (packed >> 4) & 0xF);
        float l = Math.min(1F, sky + block);
        float d = 1F - l;
        return 0.04F + 0.96F * 0.5F * (l + 1F - d * d * d * d);
    }

    private static float size(int i, float pt) {
        float t = Math.min(1F, (AGE[i] + pt) / LIFE[i]);
        return SIZE[i] * (1F + GROW[i] * t);
    }

    /**
     * Core alpha x the fade in and out x the fade when the camera is inside it (no screen-filling quads). The springs'
     * steam (lamp-lit puffs) fades in over 3 ticks and out as (1 - t)^1.7: dense over the pool, thinning as it rises.
     */
    private static float alpha(int i, float pt, Vec3 cam) {
        float t = Math.min(1F, (AGE[i] + pt) / LIFE[i]);
        boolean spring = LAMP[i] >= 0F;
        float fade = Math.min(1F, (AGE[i] + pt) / (spring ? 3F : 5F)) * (float) Math.pow(1F - t, spring ? 1.7 : 1.3);
        double dx = XO[i] + (X[i] - XO[i]) * pt - cam.f_82479_;
        double dy = YO[i] + (Y[i] - YO[i]) * pt - cam.f_82480_;
        double dz = ZO[i] + (Z[i] - ZO[i]) * pt - cam.f_82481_;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float size = size(i, pt);
        float near = Math.max(0F, Math.min(1F, (d - 0.5F * size) / (1.5F + size)));
        return A[i] * fade * near;
    }
}
