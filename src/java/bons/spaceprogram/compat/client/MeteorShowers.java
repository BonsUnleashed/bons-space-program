package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.compat.CompatNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/**
 * 2.6.18 (space sweep 7 A17 c, lane air_big): meteor showers over the airless worlds of planet_sky_events (the Moon,
 * Mercury, Europa, J-1900; never Pluto), visual and sound only (the owner's Q10 a: no crater, no ore, nothing on the
 * ground).
 * <ul>
 *   <li><b>Streaks:</b> while a shower runs (CompatNetwork.Sky: its ticks and seed) streaks fly away from the shower's
 *       radiant, up to about one and a half a second at its peak. Which tick spawns a streak, and where it flies, comes
 *       from the shower's seed and the game time alone, so every player of the world sees the same ones without a packet
 *       per streak. They are drawn high over the camera (FarQuads, additive, depth-tested: see {@link #draw}), silent
 *       (no air).</li>
 *   <li><b>A low one (SkyEvent IMPACT):</b> a white flash lights the plain (the sky flash of a lightning bolt, within
 *       600 blocks) and a glow flares on the horizon towards it; seconds later (sound through the ground at about 90
 *       blocks a second) the ground thumps from that side and the view trembles a little (Bons Shake Dial); a plume of
 *       dust rises from the horizon there, spreads and settles over about 40 seconds.</li>
 * </ul>
 * Budget: at most 24 streaks and 3 plumes alive, two draws a frame on the sky.
 */
public final class MeteorShowers {
    private static final int MAX_STREAKS = 24;
    private static final int MAX_PLUMES = 3;
    private static final int PLUME_LIFE = 800;
    /** The impact's flash (ticks): the whole glow, its white-hot core, and the light it throws on the sky. */
    private static final double FLASH = 50.0;
    private static final double CORE = 16.0;
    private static final double SKY_GLOW = 30.0;
    /** Plume dust per world (regolith grey, Mercury's dark ash, Europa's ice, J-1900's rusty grey). */
    private static final Map<ResourceLocation, float[]> DUST = Map.of(
            SkyClient.MOON, new float[] {0.74F, 0.74F, 0.76F},
            SkyClient.MERCURY, new float[] {0.52F, 0.48F, 0.46F},
            SkyClient.EUROPA, new float[] {0.86F, 0.90F, 0.94F},
            SkyClient.J1900, new float[] {0.62F, 0.54F, 0.48F});
    private static final float[] DEFAULT_DUST = {0.7F, 0.7F, 0.7F};

    /** One streak: born at a game tick, starting direction, the tangent it flies along, angular speed, life, brightness. */
    private record Streak(long born, float x, float y, float z, float tx, float ty, float tz, float omega, int life, float bright, float width) {
    }

    /** One impact: where (direction and distance from where the camera was), when, how big. */
    private static final class Plume {
        final double x;
        final double z;
        final double groundY;
        final long born;
        final float power;
        final float[] dust;
        boolean thumped;
        final int delay;

        Plume(double x, double z, double groundY, long born, float power, float[] dust, int delay) {
            this.x = x;
            this.z = z;
            this.groundY = groundY;
            this.born = born;
            this.power = power;
            this.dust = dust;
            this.delay = delay;
        }
    }

    private static final List<Streak> STREAKS = new ArrayList<>();
    private static final List<Plume> PLUMES = new ArrayList<>();
    private static long lastSpawnTick = Long.MIN_VALUE;
    private static long streaks;
    private static long impacts;
    private static long showerTicks;

    private MeteorShowers() {
    }

    static void reset() {
        STREAKS.clear();
        PLUMES.clear();
        lastSpawnTick = Long.MIN_VALUE;
    }

    static String report() {
        return showerTicks == 0 && impacts == 0 ? "" : "meteor showers: " + showerTicks + " shower ticks, " + streaks + " streaks, " + impacts + " impacts";
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (!CompatConfig.meteorShowers() || SkyClient.pluto(level)) {
            reset();
            return;
        }
        long now = level.m_46467_();
        float s = SkyClient.shower(level, 0F);
        if (s > 0F && now > lastSpawnTick) {
            showerTicks++;
            // this tick's draw comes from the shower's seed and the game time: the same on every client of the world (ticks
            // a lag skipped are caught up, at most two seconds of them; a clock set back by the server spawns nothing twice)
            for (long t = lastSpawnTick == Long.MIN_VALUE || now - lastSpawnTick > 40 ? now : lastSpawnTick + 1; t <= now; t++) {
                RandomSource r = RandomSource.m_216335_((long) SkyClient.showerSeed() * 0x9E3779B97F4A7C15L + t * 0x2545F4914F6CDD1DL);
                if (r.m_188501_() < 0.075F * s && STREAKS.size() < MAX_STREAKS) {
                    spawn(r, t);
                }
            }
            lastSpawnTick = now;
        }
        STREAKS.removeIf(st -> now - st.born() > st.life());
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        for (Plume p : PLUMES) {
            if (!p.thumped && now - p.born >= p.delay) {
                p.thumped = true;
                double d = Math.sqrt((p.x - cam.f_82479_) * (p.x - cam.f_82479_) + (p.z - cam.f_82481_) * (p.z - cam.f_82481_));
                float near = (float) Math.max(0.15, Math.min(1.0, 1.0 - d / 520.0));
                AirSounds.toward("sky.meteor.thump", SoundSource.AMBIENT, Math.min(0.9F, (0.25F + 0.6F * near) * p.power), 0.55F + 0.12F * near, cam,
                        p.x, p.groundY, p.z, 0);
                PlanetShake.shake(0.45F * p.power * near, 1.2F);
            }
        }
        PLUMES.removeIf(p -> now - p.born > PLUME_LIFE);
    }

    /** A streak of the shower's radiant (from the seed: the same radiant for the whole shower). */
    private static void spawn(RandomSource r, long tick) {
        RandomSource seedRandom = RandomSource.m_216335_(SkyClient.showerSeed());
        double ra = seedRandom.m_188500_() * Math.PI * 2.0;
        double re = Math.toRadians(30.0 + seedRandom.m_188500_() * 40.0);
        double rx = Math.cos(re) * Math.cos(ra);
        double ry = Math.sin(re);
        double rz = Math.cos(re) * Math.sin(ra);
        // a start 5 to 40 degrees off the radiant, in a random direction round it
        double off = Math.toRadians(5.0 + r.m_188500_() * 35.0);
        double around = r.m_188500_() * Math.PI * 2.0;
        // a basis round the radiant
        double ax = -rz;
        double az = rx;
        double al = Math.sqrt(ax * ax + az * az);
        if (al < 1.0E-4) {
            ax = 1.0;
            az = 0.0;
            al = 1.0;
        }
        ax /= al;
        az /= al;
        double bx = ry * az;
        double by = rz * ax - rx * az;
        double bz = -ry * ax;
        double cx = Math.cos(around) * ax + Math.sin(around) * bx;
        double cy = Math.sin(around) * by;
        double cz = Math.cos(around) * az + Math.sin(around) * bz;
        double sx = Math.cos(off) * rx + Math.sin(off) * cx;
        double sy = Math.cos(off) * ry + Math.sin(off) * cy;
        double sz = Math.cos(off) * rz + Math.sin(off) * cz;
        if (sy < 0.05) {
            return;   // below the horizon: not seen
        }
        // it flies away from the radiant along the great circle through both
        double dot = sx * rx + sy * ry + sz * rz;
        double tx = sx * dot - rx;
        double ty = sy * dot - ry;
        double tz = sz * dot - rz;
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (tl < 1.0E-4) {
            return;
        }
        tx /= tl;
        ty /= tl;
        tz /= tl;
        // tangent orthogonal to the start direction
        double td = tx * sx + ty * sy + tz * sz;
        tx -= sx * td;
        ty -= sy * td;
        tz -= sz * td;
        tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        tx /= tl;
        ty /= tl;
        tz /= tl;
        float omega = 0.025F + r.m_188501_() * 0.035F;
        int life = 6 + r.m_188503_(12);
        float bright = 0.55F + r.m_188501_() * 0.45F;
        float width = 0.10F + r.m_188501_() * 0.12F;
        STREAKS.add(new Streak(tick, (float) sx, (float) sy, (float) sz, (float) tx, (float) ty, (float) tz, omega, life, bright, width));
        streaks++;
    }

    /** SkyEvent IMPACT (SkyClient): the flash now, the thump and the shake when its sound arrives, the plume. */
    static void impact(ClientLevel level, CompatNetwork.SkyEvent ev) {
        if (!CompatConfig.meteorShowers() || SkyClient.pluto(level)) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        double dx = ev.x() - cam.f_82479_;
        double dz = ev.z() - cam.f_82481_;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > 1500.0) {
            return;
        }
        int bx = Mth.m_14107_(ev.x());
        int bz = Mth.m_14107_(ev.z());
        // 2.6.18 photo review (session C4): an unloaded column read as the world's floor (hasChunkAt is always true on the
        // client), which sank the plume under the horizon; out of loaded range the camera's own ground stands in
        int cbx = Mth.m_14107_(cam.f_82479_);
        int cbz = Mth.m_14107_(cam.f_82481_);
        double ground = SkyClient.loaded(level, bx, bz) ? level.m_6924_(Heightmap.Types.MOTION_BLOCKING, bx, bz)
                : SkyClient.loaded(level, cbx, cbz) ? level.m_6924_(Heightmap.Types.MOTION_BLOCKING, cbx, cbz) : cam.f_82480_ - 2.0;
        if (d < 600.0 && level.m_104819_() < 2) {
            level.m_6580_(2);   // setSkyFlashTime: the plain flashes white
        }
        float[] dust = DUST.getOrDefault(level.m_46472_().m_135782_(), DEFAULT_DUST);
        int delay = (int) Math.round(d / 4.5);   // about 90 blocks a second through the ground
        if (PLUMES.size() >= MAX_PLUMES) {
            PLUMES.remove(0);
        }
        PLUMES.add(new Plume(ev.x(), ev.z(), ground, level.m_46467_(), ev.power(), dust, delay));
        impacts++;
    }

    // ------------------------------------------------------------------ drawing (AFTER_PARTICLES, depth-tested)

    /**
     * 2.6.18 photo review (session H, the owner's pack): drawn on the sky (AFTER_SKY) the streaks, flashes and plumes never
     * showed: the pack paints its sky in a deferred pass over every pixel that still has the sky's depth, so only their
     * translucent tint survived, as dark smears. Now they are drawn with the world (AFTER_PARTICLES), depth-tested at a
     * finite distance: streaks at R (0.6 of the render distance, 140 at most; J-1900 0.2, where Bons Space Sky drops far
     * fragments), plumes and flashes at their true distance up to 0.85 of it, so nearer terrain still hides them.
     */
    static void draw(RenderLevelStageEvent event) {
        if (STREAKS.isEmpty() && PLUMES.isEmpty()) {
            return;
        }
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (level == null) {
            return;
        }
        float pt = event.getPartialTick();
        double now = level.m_46467_() + pt;
        float far = FarQuads.farDistance();
        float R = SkyClient.is(level, SkyClient.J1900) ? 0.2F * far : Math.min(140F, 0.6F * far);
        Vec3 cam = event.getCamera().m_90583_();
        if (!STREAKS.isEmpty() && FarQuads.begin(event.getPoseStack(), true)) {
            for (Streak st : STREAKS) {
                double age = now - st.born();
                if (age < 0 || age > st.life()) {
                    continue;
                }
                float env = (float) Math.min(1.0, Math.min(age / 2.0, (st.life() - age) / 3.0));
                float a = Math.min(0.6F, st.bright() * env);   // the pack tints what lies behind by alpha: keep it moderate
                double head = st.omega() * age;
                double tail = st.omega() * Math.max(0.0, age - 4.0);
                float hx = (float) (Math.cos(head) * st.x() + Math.sin(head) * st.tx()) * R;
                float hy = (float) (Math.cos(head) * st.y() + Math.sin(head) * st.ty()) * R;
                float hz = (float) (Math.cos(head) * st.z() + Math.sin(head) * st.tz()) * R;
                float qx = (float) (Math.cos(tail) * st.x() + Math.sin(tail) * st.tx()) * R;
                float qy = (float) (Math.cos(tail) * st.y() + Math.sin(tail) * st.ty()) * R;
                float qz = (float) (Math.cos(tail) * st.z() + Math.sin(tail) * st.tz()) * R;
                // the ribbon's side: perpendicular to the streak and to the line of sight
                float lx = hx - qx;
                float ly = hy - qy;
                float lz = hz - qz;
                float sx = ly * hz - lz * hy;
                float sy = lz * hx - lx * hz;
                float sz = lx * hy - ly * hx;
                float sl = Mth.m_14116_(sx * sx + sy * sy + sz * sz);
                if (sl < 1.0E-5F || qy < 0.1F * R) {
                    continue;   // degenerate, or so low it would cross the terrain's line
                }
                float w = st.width() * R / 40F;
                sx *= w / sl;
                sy *= w / sl;
                sz *= w / sl;
                // one colour and alpha on all four corners; the fade (nothing at the tail -> a at the head) is the ramp's u
                // (its v held at 1): the owner's pack flat-shades particle vertex colours
                FarQuads.ramp(qx - sx * 0.3F, qy - sy * 0.3F, qz - sz * 0.3F, 0F, 1F, 1F, 0.96F, 0.88F, a, FarQuads.FULL_BRIGHT);
                FarQuads.ramp(qx + sx * 0.3F, qy + sy * 0.3F, qz + sz * 0.3F, 0F, 1F, 1F, 0.96F, 0.88F, a, FarQuads.FULL_BRIGHT);
                FarQuads.ramp(hx + sx, hy + sy, hz + sz, 1F, 1F, 1F, 0.96F, 0.88F, a, FarQuads.FULL_BRIGHT);
                FarQuads.ramp(hx - sx, hy - sy, hz - sz, 1F, 1F, 1F, 0.96F, 0.88F, a, FarQuads.FULL_BRIGHT);
                FarQuads.quads++;
                // a glowing head
                FarQuads.facing(hx, hy, hz, w * 2.2F, 1F, 0.98F, 0.92F, a * 0.8F, FarQuads.FULL_BRIGHT);
            }
            FarQuads.end();
        }
        if (!PLUMES.isEmpty() && FarQuads.begin(event.getPoseStack(), false)) {
            for (Plume p : PLUMES) {
                double age = now - p.born;
                if (age < 0 || age > PLUME_LIFE) {
                    continue;
                }
                double dx = p.x - cam.f_82479_;
                double dz = p.z - cam.f_82481_;
                double d = Math.max(32.0, Math.sqrt(dx * dx + dz * dz));
                float ex = (float) (dx / d);
                float ez = (float) (dz / d);
                // at its true place when within 0.85 of the render distance, else pulled in to there and scaled down
                float rp = (float) Math.min(d, 0.85 * far);
                // the plume's true size (blocks): rises to 70 x power over the first 15 s, spreads, then settles
                double rise = 1.0 - Math.exp(-age / 110.0);
                double fade = age < PLUME_LIFE * 0.45 ? 1.0 : Math.max(0.0, 1.0 - (age - PLUME_LIFE * 0.45) / (PLUME_LIFE * 0.55));
                double height = (20.0 + 50.0 * p.power) * rise;
                double base = p.groundY - cam.f_82480_;
                float k = (float) (rp / d);   // true size -> its size where it is drawn
                for (int i = 0; i < 7; i++) {
                    double f = i / 6.0;
                    double y = (base + height * f) * k;
                    double wBlocks = (6.0 + 18.0 * f * f + 10.0 * rise) * (0.8 + 0.4 * p.power);
                    float alpha = (float) (0.6 * fade * (1.0 - 0.5 * f));
                    float shade = (float) (0.85 + 0.15 * f);
                    FarQuads.upright(ex * rp, (float) y, ez * rp, (float) (wBlocks * k), (float) (wBlocks * k * 0.8), p.dust[0] * shade,
                            p.dust[1] * shade, p.dust[2] * shade, alpha, FarQuads.SKY_LIGHT);
                }
            }
            FarQuads.end();
        }
        flashes(event, cam, now, far);
    }

    /**
     * 2.6.18 photo review (session C6: the flash frame, taken about a second after the impact, showed nothing; the flash
     * lasted 14 ticks): the flash now lasts 2.5 s, additive: a white-hot core for the first 0.8 s and a warm fireball glow
     * round it, rising and swelling as it fades, at its true distance within 0.85 of the render distance (else pulled in
     * and scaled down, like the plume).
     * Session C8 showed nothing again: the photo impact fell 150 blocks out, behind a rise 45 blocks in front of the camera
     * that hides 16 blocks of air over the impact (the twin's profile, work/v6_impact_profile.py), and the glow reached
     * only 5 blocks above that at an alpha under the shader's 0.1 cut. An impact a player sees is often behind a ridge
     * like that, so the flash now also lights the sky over it: a wide soft dome centred 30 blocks up, for 1.5 s.
     * Session C9 (seen now) showed the dome and the glow with hard stepped rims: drawn in the emissive batch since.
     */
    private static void flashes(RenderLevelStageEvent event, Vec3 cam, double now, float far) {
        boolean any = false;
        for (Plume p : PLUMES) {
            double age = now - p.born;
            any |= age >= 0 && age < FLASH;
        }
        // session C9: the dome and the fireball showed the 128-texel atlas grain's steps (sampled nearest) and the 0.1 alpha
        // cut as blocky rings; now the emissive batch with the soft glow texture (linear, no 0.1 cut, unlit additive), the
        // atlas grain only if that texture is missing
        if (!any || !(FarQuads.beginEmissive(event.getPoseStack(), SoftPuffs.GLOW) || FarQuads.begin(event.getPoseStack(), true))) {
            return;
        }
        for (Plume p : PLUMES) {
            double age = now - p.born;
            if (age < 0 || age >= FLASH) {
                continue;
            }
            double dx = p.x - cam.f_82479_;
            double dz = p.z - cam.f_82481_;
            double d = Math.max(32.0, Math.sqrt(dx * dx + dz * dz));
            float ex = (float) (dx / d);
            float ez = (float) (dz / d);
            float rp = (float) Math.min(d, 0.85 * far);
            float k = (float) (rp / d);
            float ground = (float) (p.groundY - cam.f_82480_);
            float g = (float) (age / FLASH);
            float pw = 0.6F + 0.4F * p.power;
            // the light on the sky over the impact: seen over a ridge that hides the ground there
            if (age < SKY_GLOW) {
                float s = (float) Math.pow(1.0 - age / SKY_GLOW, 1.6);
                FarQuads.upright(ex * rp, (ground + 30F) * k, ez * rp, 75F * k, 45F * k, 1F, 0.93F, 0.82F, 0.34F * s * pw, FarQuads.FULL_BRIGHT);
            }
            // the fireball: warm, rising and swelling as it fades
            float glow = (float) Math.pow(1.0 - g, 1.3) * pw;
            FarQuads.upright(ex * rp, (ground + 6F + 14F * g) * k, ez * rp, (26F + 18F * g) * k, (20F + 14F * g) * k, 1F, 0.90F, 0.75F, 0.55F * glow,
                    FarQuads.FULL_BRIGHT);
            // the white-hot core
            if (age < CORE) {
                float c = (float) (1.0 - age / CORE);
                FarQuads.upright(ex * rp, (ground + 5F) * k, ez * rp, 14F * k, 11F * k, 1F, 0.97F, 0.90F, 0.9F * c, FarQuads.FULL_BRIGHT);
            }
        }
        FarQuads.end();
    }
}
