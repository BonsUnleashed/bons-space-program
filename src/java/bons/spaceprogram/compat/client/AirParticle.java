package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * 2.6.18 (space sweep 7 X11, JU6): one mote of air, drawn as a camera-facing sprite. Its look and motion come from a
 * {@link Style} (AirStyles: per biome for the biomes' ambient particles, fixed for a lightning bloom's flare and sparks).
 * Motions: HANG (drifts, the Moon's dust, the rifts' and the brine sea's motes, nickel glitter), SINK (falls slowly with a
 * sideways sway: ammonia flakes, ice crystals, marine snow), RISE (an ember climbing and cooling), FLARE (a bloom's glow,
 * still, swelling as it fades) and SPARK (thrown out, slowed by the air, falling a little). No collision, no gravity of
 * Minecraft's; its light is looked up every 8 ticks (DustParticle's rule), glowing kinds are full-bright, glitter catches
 * at least block light 10. Sprites: air_mote = [the dust storm's soft grain, three flakes], air_glint = four twinkle
 * frames, air_ember = three ember frames (tools/make_dust_texture.py).
 */
public final class AirParticle extends TextureSheetParticle {
    public static final int KIND_MOTE = 0;
    public static final int KIND_GLINT = 1;
    public static final int KIND_EMBER = 2;
    public static final int HANG = 0;
    public static final int SINK = 1;
    public static final int RISE = 2;
    public static final int FLARE = 3;
    public static final int SPARK = 4;
    /** 2.6.18 (lane air_big): keeps the velocity it was given (a grain in a steady wind), with a little jitter. */
    public static final int DRIFT = 5;
    /** 2.6.18 (lane air_big): steam and vapour: rises slowly from the velocity it was given, spreads, grows to 2.5 x, fades. */
    public static final int PUFF = 6;
    /** 2.6.18 (lane air_big): circles a moving axis ({@link Anchor}) and climbs: a dust devil's grains. */
    public static final int SWIRL = 7;

    /** 2.6.18 (lane air_big): where a SWIRL particle's axis stands now; its owner moves it every client tick. */
    public static final class Anchor {
        volatile double x;
        volatile double z;
        volatile double baseY;
        volatile float height = 20F;
        volatile float radius = 2F;
        volatile boolean alive = true;
    }
    /** Sprite choice: the soft grain (air_mote 0), a random flake (air_mote 1..3), or frames over time (glint, ember). */
    public static final int SOFT = 0;
    public static final int FLAKE = 1;
    public static final int FRAMES = 2;
    static final int MOTE_SPRITES = 4;
    static final int GLINT_SPRITES = 4;
    static final int EMBER_SPRITES = 3;
    private static final int FULL_BRIGHT = 0xF000F0;

    /**
     * How one kind of mote looks and moves: colours to pick from (RGB), the colour it turns towards over its life (or
     * null), motion, size (quad half-size in blocks), life (ticks), alpha, full-bright, twinkle, only in sunlight (checked
     * by AirStyles at spawn), sprite choice, speed factor.
     */
    public record Style(float[][] colours, float[] to, int motion, float sizeMin, float sizeMax, int lifeMin, int lifeMax,
                        float alphaMin, float alphaMax, boolean glow, boolean twinkle, boolean sunlit, int sprite, float speed) {
    }

    static volatile SpriteSet moteSprites;
    static volatile SpriteSet glintSprites;
    static volatile SpriteSet emberSprites;
    private static final long[] SPAWNED = new long[3];

    private final Style style;
    private final SpriteSet sprites;
    private final int count;
    private final float baseAlpha;
    private final float baseSize;
    private final float phase;
    private final float r0;
    private final float g0;
    private final float b0;
    private final double swayX;
    private final double swayZ;
    private int light;
    /** 2.6.18 photo review: how far it is seen in its light, 0..1 (alpha by light; glowing and glittering kinds: 1). */
    private float seen = 1F;
    // 2.6.18 (lane air_big): SWIRL
    private Anchor anchor;
    private double swirlAngle;
    private double swirlRise;
    private double swirlOmega;

    AirParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, Style style, SpriteSet sprites, int count) {
        super(level, x, y, z);
        this.style = style;
        this.sprites = sprites;
        this.count = count;
        m_107250_(0.02F, 0.02F);   // setSize
        f_107219_ = false;          // hasPhysics
        f_107226_ = 0.0F;           // gravity
        f_172258_ = 1.0F;           // friction: the motions damp themselves
        RandomSource rnd = f_107223_;
        float[] c = style.colours()[rnd.m_188503_(style.colours().length)];
        float shade = 0.94F + rnd.m_188501_() * 0.12F;
        r0 = Math.min(1F, c[0] * shade);
        g0 = Math.min(1F, c[1] * shade);
        b0 = Math.min(1F, c[2] * shade);
        f_107227_ = r0;
        f_107228_ = g0;
        f_107229_ = b0;
        baseSize = style.sizeMin() + rnd.m_188501_() * (style.sizeMax() - style.sizeMin());
        f_107663_ = baseSize;
        baseAlpha = style.alphaMin() + rnd.m_188501_() * (style.alphaMax() - style.alphaMin());
        f_107230_ = 0F;
        f_107225_ = style.lifeMin() + rnd.m_188503_(Math.max(1, style.lifeMax() - style.lifeMin() + 1));
        phase = rnd.m_188501_() * 6.2831855F;
        double s = style.speed();
        swayX = (rnd.m_188500_() - 0.5) * 0.010 * s;
        swayZ = (rnd.m_188500_() - 0.5) * 0.010 * s;
        switch (style.motion()) {
            case SINK -> {
                f_107215_ = swayX;
                f_107216_ = -(0.008 + rnd.m_188500_() * 0.010) * s;
                f_107217_ = swayZ;
            }
            case RISE -> {
                f_107215_ = (rnd.m_188500_() - 0.5) * 0.012 * s;
                f_107216_ = (0.018 + rnd.m_188500_() * 0.022) * s;
                f_107217_ = (rnd.m_188500_() - 0.5) * 0.012 * s;
            }
            case FLARE -> {
                f_107215_ = 0.0;
                f_107216_ = 0.0;
                f_107217_ = 0.0;
            }
            case SPARK, DRIFT, PUFF -> {
                f_107215_ = dx;
                f_107216_ = dy;
                f_107217_ = dz;
            }
            case SWIRL -> {
                f_107215_ = 0.0;
                f_107216_ = 0.0;
                f_107217_ = 0.0;
                swirlAngle = rnd.m_188500_() * Math.PI * 2.0;
                swirlRise = 0.06 + rnd.m_188500_() * 0.10;
                swirlOmega = 0.18 + rnd.m_188500_() * 0.14;
            }
            default -> {   // HANG
                f_107215_ = (rnd.m_188500_() - 0.5) * 0.012 * s;
                f_107216_ = (rnd.m_188500_() - 0.5) * 0.004 * s;
                f_107217_ = (rnd.m_188500_() - 0.5) * 0.012 * s;
            }
        }
        f_107231_ = rnd.m_188501_() * 6.2831855F;   // roll: flakes and grains at any angle
        f_107204_ = f_107231_;
        pick(0);
        light = lightNow();
        seen = seenNow();
    }

    /**
     * 2.6.18 photo review (session B, the cathedral frame): a mote lit by the world (not glowing, not glittering) in a
     * dark place drew as a black square at full alpha. Now its alpha follows the light it stands in: the brighter of
     * block light and the sky light the time of day leaves (Level.getMaxLocalRawBrightness), none at 3 or less, all from
     * 10 up, smooth between. Dust is seen where light falls on it.
     */
    private float seenNow() {
        if (style.glow() || style.twinkle()) {
            return 1F;
        }
        int raw = f_107208_.m_46803_(net.minecraft.core.BlockPos.m_274561_(f_107212_, f_107213_, f_107214_));   // getMaxLocalRawBrightness
        float x = Mth.m_14036_((raw - 3) / 7F, 0F, 1F);
        return x * x * (3F - 2F * x);
    }

    private void pick(int age) {
        if (sprites == null) {
            return;
        }
        int index;
        if (style.sprite() == FLAKE) {
            index = 1 + Math.floorMod((int) (phase * 100F), count - 1);
        } else if (style.sprite() == FRAMES) {
            index = style.twinkle() ? Math.floorMod(age / 3 + (int) (phase * 3F), count) : Math.min(count - 1, age * count / Math.max(1, f_107225_));
        } else {
            index = 0;
        }
        m_108337_(sprites.m_5819_(index, count - 1));   // setSprite(get(i, n - 1)) = sprite i of n
    }

    private int lightNow() {
        if (style.glow()) {
            return FULL_BRIGHT;
        }
        int l = super.m_6355_(0.0F);
        if (style.twinkle() && ((l >> 4) & 0xF) < 10) {
            l = (l & 0xFFFF0000) | (10 << 4);   // glitter catches some light even in shade
        }
        return l;
    }

    @Override
    public ParticleRenderType m_7556_() {
        return ParticleRenderType.f_107431_;   // PARTICLE_SHEET_TRANSLUCENT
    }

    @Override
    public int m_6355_(float partialTick) {   // getLightColor
        return light;
    }

    @Override
    public void m_5989_() {   // tick
        f_107209_ = f_107212_;
        f_107210_ = f_107213_;
        f_107211_ = f_107214_;
        f_107204_ = f_107231_;
        if (f_107224_++ >= f_107225_) {
            m_107274_();
            return;
        }
        RandomSource rnd = f_107223_;
        float t = f_107224_ / (float) f_107225_;
        switch (style.motion()) {
            case SINK -> {
                double sway = Math.sin(f_107224_ * 0.12 + phase) * 0.006 * style.speed();
                f_107215_ = swayX + sway;
                f_107217_ = swayZ + Math.cos(f_107224_ * 0.09 + phase) * 0.004 * style.speed();
                f_107231_ += 0.03F;
            }
            case RISE -> {
                f_107215_ = f_107215_ * 0.96 + (rnd.m_188500_() - 0.5) * 0.004;
                f_107216_ *= 0.985;
                f_107217_ = f_107217_ * 0.96 + (rnd.m_188500_() - 0.5) * 0.004;
            }
            case FLARE -> f_107663_ = baseSize * (1F + 0.35F * t);
            case SPARK -> {
                f_107215_ *= 0.90;
                f_107216_ = f_107216_ * 0.92 - 0.004;
                f_107217_ *= 0.90;
            }
            case DRIFT -> {
                f_107215_ += (rnd.m_188500_() - 0.5) * 0.004 * style.speed();
                f_107216_ = f_107216_ * 0.98 + (rnd.m_188500_() - 0.5) * 0.002 * style.speed();
                f_107217_ += (rnd.m_188500_() - 0.5) * 0.004 * style.speed();
                f_107231_ += 0.05F;
            }
            case PUFF -> {
                f_107215_ = f_107215_ * 0.97 + (rnd.m_188500_() - 0.5) * 0.002;
                f_107216_ *= 0.985;
                f_107217_ = f_107217_ * 0.97 + (rnd.m_188500_() - 0.5) * 0.002;
                f_107663_ = baseSize * (1F + 1.5F * t);
                f_107231_ += 0.01F;
            }
            case SWIRL -> {
                Anchor a = anchor;
                if (a == null || !a.alive) {
                    m_107274_();
                    return;
                }
                swirlAngle += swirlOmega;
                double h = Math.max(0.0, f_107213_ - a.baseY);
                double r = a.radius * (0.35 + 0.65 * Math.min(1.0, h / Math.max(1F, a.height))) * (0.7 + 0.3 * Math.sin(phase + f_107224_ * 0.05));
                double tx = a.x + Math.cos(swirlAngle) * r;
                double tz = a.z + Math.sin(swirlAngle) * r;
                f_107215_ = tx - f_107212_;
                f_107216_ = swirlRise;
                f_107217_ = tz - f_107214_;
                if (h > a.height) {
                    // thrown out of the top: drifts off and fades
                    f_107215_ *= 0.4;
                    f_107217_ *= 0.4;
                    f_107225_ = Math.min(f_107225_, f_107224_ + 10);
                }
            }
            default -> {   // HANG: a slow random walk
                f_107215_ = f_107215_ * 0.97 + (rnd.m_188500_() - 0.5) * 0.0012 * style.speed();
                f_107216_ = f_107216_ * 0.97 + (rnd.m_188500_() - 0.5) * 0.0005 * style.speed();
                f_107217_ = f_107217_ * 0.97 + (rnd.m_188500_() - 0.5) * 0.0012 * style.speed();
                f_107231_ += 0.01F;
            }
        }
        m_6257_(f_107215_, f_107216_, f_107217_);   // move (no physics: just shifts)
        if (style.to() != null) {
            f_107227_ = Mth.m_14179_(t, r0, style.to()[0]);
            f_107228_ = Mth.m_14179_(t, g0, style.to()[1]);
            f_107229_ = Mth.m_14179_(t, b0, style.to()[2]);
        }
        float fade;
        if (style.motion() == FLARE) {
            fade = f_107224_ <= 2 ? f_107224_ / 2F : (float) Math.pow(1F - t, 1.6);
        } else if (style.motion() == PUFF) {
            fade = Math.min(1F, f_107224_ / 4F) * (float) Math.pow(1F - t, 1.3);
        } else {
            fade = Math.min(1F, Math.min(f_107224_ / 8F, (f_107225_ - f_107224_) / 12F));
        }
        float a = baseAlpha * fade * seen;
        if (style.twinkle()) {
            float tw = 0.5F + 0.5F * Mth.m_14031_(f_107224_ * 0.7F + phase);
            a *= 0.35F + 0.65F * tw * tw;
            f_107663_ = baseSize * (0.8F + 0.4F * tw);
        }
        f_107230_ = a;
        if (style.sprite() == FRAMES) {
            pick(f_107224_);
        }
        if (!style.glow() && (f_107224_ & 7) == 0) {
            light = lightNow();
            seen = seenNow();
        }
    }

    /** A provider for one of the three types: the style comes from the biome at the spawn point (AirStyles). */
    static ParticleProvider<SimpleParticleType> provider(int kind, SpriteSet sprites) {
        int count = kind == KIND_GLINT ? GLINT_SPRITES : kind == KIND_EMBER ? EMBER_SPRITES : MOTE_SPRITES;
        if (kind == KIND_GLINT) {
            glintSprites = sprites;
        } else if (kind == KIND_EMBER) {
            emberSprites = sprites;
        } else {
            moteSprites = sprites;
        }
        return (type, level, x, y, z, dx, dy, dz) -> {
            if (!CompatConfig.airMotes()) {
                return null;
            }
            Style s = AirStyles.style(kind, level, x, y, z);
            if (s == null) {
                return null;
            }
            SPAWNED[kind]++;
            return new AirParticle(level, x, y, z, dx, dy, dz, s, sprites, count);
        };
    }

    /** JU6: a particle made by code (a bloom's flare or spark); null before the sprites are loaded. */
    static AirParticle make(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, Style style, int kind) {
        SpriteSet sprites = kind == KIND_GLINT ? glintSprites : kind == KIND_EMBER ? emberSprites : moteSprites;
        if (sprites == null) {
            return null;
        }
        int count = kind == KIND_GLINT ? GLINT_SPRITES : kind == KIND_EMBER ? EMBER_SPRITES : MOTE_SPRITES;
        return new AirParticle(level, x, y, z, dx, dy, dz, style, sprites, count);
    }

    /** 2.6.18 (lane air_big): a SWIRL particle's axis. */
    AirParticle anchor(Anchor a) {
        anchor = a;
        return this;
    }

    /** 2.6.18 (lane air_big): the soft grain (air_mote sprite 0), for quads drawn outside the particle engine; null before load. */
    static net.minecraft.client.renderer.texture.TextureAtlasSprite softSprite() {
        SpriteSet s = moteSprites;
        return s == null ? null : s.m_5819_(0, MOTE_SPRITES - 1);
    }

    static String report() {
        long total = SPAWNED[0] + SPAWNED[1] + SPAWNED[2];
        return total == 0 ? "" : "biome motes " + SPAWNED[0] + ", glints " + SPAWNED[1] + ", embers " + SPAWNED[2];
    }
}
