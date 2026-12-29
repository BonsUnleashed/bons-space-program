package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/**
 * 2.6.18 (space sweep 7 A17 e, lane air_big): charged dust on the Moon. Near sunrise and sunset (the sun within about 9
 * degrees of the horizon: the terminator, where sunlight and shadow charge the regolith differently) the ground glitters
 * and its grains hop, sparks jump at the boots of a walking player, and a low pale glow hugs the horizon, strongest
 * towards the sun (drawn on the sky, behind the terrain's silhouette). Silent (no air). Not life.
 * Budget: glitter 5 and hops 3 a tick at the terminator's peak (a third at Decreased particles, none at Minimal), one or
 * two sparks a tick while walking, the glow 64 quads in one draw.
 */
public final class ChargedDust {
    private static float factor;
    private static long ticks;
    private static long glints;
    private static long sparks;

    private ChargedDust() {
    }

    static void reset() {
        factor = 0F;
    }

    static String report() {
        return ticks == 0 ? "" : "charged dust: " + ticks + " ticks, glints " + glints + ", boot sparks " + sparks;
    }

    private static float smooth(float e0, float e1, float v) {
        float x = Math.max(0F, Math.min(1F, (v - e0) / (e1 - e0)));
        return x * x * (3F - 2F * x);
    }

    /** 1 with the sun on the horizon, 0 from about 9 degrees above or below it. */
    private static float terminator(ClientLevel level, float pt) {
        return 1F - smooth(0F, 0.16F, Math.abs(SkyClient.sunHeight(level, pt)));
    }

    static void tick(Minecraft mc, ClientLevel level) {
        factor = CompatConfig.chargedDust() && SkyClient.is(level, SkyClient.MOON) ? terminator(level, 1F) : 0F;
        if (factor <= 0.02F || mc.m_91104_()) {
            return;
        }
        ticks++;
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        int div = status == ParticleStatus.DECREASED ? 3 : 1;
        RandomSource r = level.f_46441_;
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        int glitter = Math.round(5F * factor) / div;
        int hops = Math.round(3F * factor) / div;
        for (int k = 0; k < glitter + hops; k++) {
            int x = Mth.m_14107_(cam.f_82479_) + r.m_188503_(33) - 16;
            int z = Mth.m_14107_(cam.f_82481_) + r.m_188503_(33) - 16;
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(top - cam.f_82480_) > 10.0) {
                continue;
            }
            double px = x + r.m_188500_();
            double pz = z + r.m_188500_();
            AirParticle p;
            if (k < glitter) {
                p = AirParticle.make(level, px, top + 0.05 + r.m_188500_() * 0.3, pz, 0, 0, 0, AirStyles.CHARGED_GLITTER, AirParticle.KIND_GLINT);
            } else {
                p = AirParticle.make(level, px, top + 0.04, pz, (r.m_188500_() - 0.5) * 0.04, 0.06 + r.m_188500_() * 0.06,
                        (r.m_188500_() - 0.5) * 0.04, AirStyles.CHARGED_HOP, AirParticle.KIND_MOTE);
            }
            if (p != null) {
                mc.f_91061_.m_107344_(p);
                glints++;
            }
        }
        LocalPlayer player = mc.f_91074_;
        if (player != null && player.m_20096_()) {
            double mx = player.m_20185_() - player.f_19854_;
            double mz = player.m_20189_() - player.f_19856_;
            if (mx * mx + mz * mz > 0.001 && r.m_188501_() < 0.5F * factor) {
                int n = 1 + r.m_188503_(2);
                for (int i = 0; i < n; i++) {
                    level.m_7106_(ParticleTypes.f_175830_, player.m_20185_() + (r.m_188500_() - 0.5) * 0.6, player.m_20186_() + 0.05,
                            player.m_20189_() + (r.m_188500_() - 0.5) * 0.6, (r.m_188500_() - 0.5) * 0.1, 0.05 + r.m_188500_() * 0.08,
                            (r.m_188500_() - 0.5) * 0.1);   // electric spark
                    sparks++;
                }
            }
        }
    }

    /**
     * AFTER_PARTICLES: the low glow on the horizon, at 0.85 of the render distance and depth-tested, so nearer terrain
     * stands in front of it (2.6.18 photo review: drawn on the sky it was painted over by the pack's deferred sky).
     *
     * <p>2.14.0 (bug sweep T20): it fades out downwards too. Its foot was a straight cut two degrees under the horizon, behind the
     * hills for who stands on the ground, but in plain view for who flies over it: a band hanging in the air. And it lies low:
     * from high above there is none (gone at 96 blocks over the ground).
     */
    static void draw(RenderLevelStageEvent event) {
        if (factor <= 0.02F) {
            return;
        }
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (level == null || !SkyClient.is(level, SkyClient.MOON)) {
            return;
        }
        float pt = event.getPartialTick();
        float f = terminator(level, pt);
        float sx = SkyClient.sunX(level, pt) >= 0F ? 1F : -1F;   // east at sunrise, west at sunset
        float R = 0.85F * FarQuads.farDistance();
        Vec3 cam = event.getCamera().m_90583_();
        int ground = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, Mth.m_14107_(cam.f_82479_), Mth.m_14107_(cam.f_82481_));
        f *= 1F - smooth(20F, 96F, (float) (cam.f_82480_ - ground));
        if (f <= 0.02F) {
            return;
        }
        if (!FarQuads.begin(event.getPoseStack(), true)) {
            return;
        }
        int segs = 32;
        float under = -0.07F * R;
        float foot = -0.01F * R;
        float high = 0.08F * R;   // at 0.85 of the render distance: about 5 degrees over the horizon
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            // brightest towards the sun (along +x or -x), a third of it opposite
            float w0 = 0.35F + 0.65F * Math.max(0F, c0 * sx);
            float w1 = 0.35F + 0.65F * Math.max(0F, c1 * sx);
            float a = 0.34F * f;
            // a x (w along the horizon) x (1 at the foot -> 0 at the top) by the alpha ramp, one colour per quad (the owner's
            // pack flat-shades particle vertex colours); alpha stays low (the pack tints what lies behind a particle by it)
            FarQuads.sheet(c0 * R, foot, s0 * R, c1 * R, foot, s1 * R, high, high, 0.70F, 0.78F, 0.95F, a, w0, w1, 1F, 0F, FarQuads.FULL_BRIGHT);
            FarQuads.sheet(c0 * R, under, s0 * R, c1 * R, under, s1 * R, foot, foot, 0.70F, 0.78F, 0.95F, a, w0, w1, 0F, 1F, FarQuads.FULL_BRIGHT);
        }
        FarQuads.end();
    }
}
