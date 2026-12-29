package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/**
 * 2.6.18 (space sweep 7 A17 a, lane air_big): dust devils on Mars' surface. Not life: a whirl of dust.
 *
 * <p>Where and when come from the game time and the place alone, so every player of the world sees the same devils
 * without a packet: the plains are cut into cells of 192 x 192 blocks and the time into slots of 90 s; each cell has a
 * devil in a slot with a chance (18 % by day, three times that in the five minutes before a dust storm, which every
 * client of the world knows from CompatNetwork.Sky; none at night, none while a dust storm blows), seeded by the cell and
 * the slot. A devil starts somewhere in its cell, wanders downwind-ish at 2.4 to 6 blocks a second with a slow sideways
 * swing, lives 60 to 120 s, is 15 to 30 blocks tall and 1.4 to 3 blocks wide at the foot, widening upwards. Only on the
 * surface biomes (not the polar caps; the Hollows lie far below the ground it stands on) and only where the chunk is loaded.
 *
 * <p>2.6.18 photo review: a devil can also be called at x z (/spaceprogram weather cosmos:marslands devil x z, a SkyEvent;
 * slow, two minutes), so a photo rig can frame one; and the column is paler and denser so it reads at 100-200 blocks.
 *
 * <p>Drawn as a twisting column of 12 pale soft puffs and a skirt (FarQuads, AFTER_PARTICLES, out to 220 blocks); within
 * 48 blocks grains circle its axis and climb (AirParticle SWIRL, 5 a tick per devil), within 6 blocks it throws a spray at
 * you, and the nearest within 40 blocks roars softly (a positional wind loop). At most 6 devils followed at once.
 */
public final class DustDevils {
    private static final int CELL = 192;
    private static final int SLOT = 1800;
    private static final double SEEN = 220.0;
    /** 2.14.0: a devil wanders up to 720 blocks from its start: so many cells each way hold every one that can be in sight. */
    private static final int REACH = 5;
    private static final float FADE = 0.01F;
    private static final Set<ResourceLocation> SURFACE = Set.of(new ResourceLocation("cosmos", "martianlands"),
            new ResourceLocation("ad_astra", "martian_wastelands"), new ResourceLocation("ad_astra", "martian_canyon_creek"),
            new ResourceLocation("bons_space_program", "martian_lowlands"));
    private static final long SALT = 0x5DEECE66DL ^ 0x4D41525344455649L;

    /** One devil, fixed by its cell and slot. */
    private static final class Devil {
        final long key;
        final double x0;
        final double z0;
        final double dirX;
        final double dirZ;
        final double speed;
        final long born;
        final int life;
        final float height;
        final float radius;
        final float phase;
        final AirParticle.Anchor anchor = new AirParticle.Anchor();
        double x;
        double z;
        double y = Double.NaN;
        float alpha;
        /** 2.14.0: how far it has come into view here, 0 to 1: it fades in when it comes into range and out when its time is over. */
        float shown;
        boolean logged;

        Devil(long key, double x0, double z0, double dirX, double dirZ, double speed, long born, int life, float height, float radius, float phase) {
            this.key = key;
            this.x0 = x0;
            this.z0 = z0;
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.speed = speed;
            this.born = born;
            this.life = life;
            this.height = height;
            this.radius = radius;
            this.phase = phase;
        }

        void at(double t) {
            double age = t - born;
            double swing = Math.sin(age * 0.013 + phase) * 6.0;
            x = x0 + dirX * speed * age - dirZ * swing;
            z = z0 + dirZ * speed * age + dirX * swing;
            alpha = (float) Math.max(0.0, Math.min(shown, Math.min(age / 100.0, (life - age) / 100.0)));
        }
    }

    private static final Map<Long, Devil> DEVILS = new HashMap<>();
    /** 2.6.18 photo review: devils called by /spaceprogram weather marslands devil x z (CompatNetwork.SkyEvent DEVIL). */
    private static final Map<Long, Devil> CALLED = new HashMap<>();
    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("Bons Space Program");
    private static AirSounds.Loop roar;
    private static long seen;
    private static long grainCount;
    private static long called;
    private static boolean naturalLogged;

    private DustDevils() {
    }

    static void reset() {
        for (Devil d : DEVILS.values()) {
            d.anchor.alive = false;
        }
        DEVILS.clear();
        CALLED.clear();
        scanned = -1000L;
        if (roar != null) {
            roar.end();
        }
    }

    static String report() {
        return seen == 0 && called == 0 ? "" : "dust devils: " + seen + " seen (" + called + " called), grains " + grainCount;
    }

    /**
     * A devil called by a command: at x z now, slow (about a block a second, so a camera aimed there finds it for a minute),
     * for the event's length; its size and swing from the event's seed. Mars only; drawn where the clock's devils are.
     */
    static void called(ClientLevel level, bons.spaceprogram.compat.CompatNetwork.SkyEvent ev) {
        if (!SkyClient.is(level, SkyClient.MARS)) {
            return;
        }
        RandomSource r = RandomSource.m_216335_(ev.seed());
        double heading = r.m_188500_() * Math.PI * 2.0;
        long key = -1L - (ev.seed() & 0x7FFFFFFFL);   // negative: never a cell's key
        Devil d = new Devil(key, ev.x(), ev.z(), Math.cos(heading), Math.sin(heading), 0.04 + r.m_188500_() * 0.02, level.m_46467_(),
                Math.max(200, ev.length()), 24F + r.m_188501_() * 6F, 2.0F + r.m_188501_() * 1.0F, r.m_188501_() * 6.28F);
        d.shown = 1F;
        CALLED.put(key, d);
        DEVILS.put(key, d);
        called++;
    }

    private static long mix(long a) {
        a ^= a >>> 33;
        a *= 0xff51afd7ed558ccdL;
        a ^= a >>> 33;
        a *= 0xc4ceb9fe1a85ec53L;
        a ^= a >>> 33;
        return a;
    }

    /** The devil of a cell and slot, or null (the chance said no). */
    private static Devil devil(int cx, int cz, long slot, float chance) {
        long key = mix(((long) cx * 73856093L) ^ ((long) cz * 19349663L) ^ (slot * 83492791L) ^ SALT) & Long.MAX_VALUE;   // 2.14.0: a negative key is a called one's
        RandomSource r = RandomSource.m_216335_(key);
        if (r.m_188501_() >= chance) {
            return null;
        }
        double x0 = cx * (double) CELL + r.m_188500_() * CELL;
        double z0 = cz * (double) CELL + r.m_188500_() * CELL;
        long born = slot * SLOT + r.m_188503_(SLOT);
        int life = 1200 + r.m_188503_(1200);
        double heading = r.m_188500_() * Math.PI * 2.0;
        double speed = 0.12 + r.m_188500_() * 0.18;
        float height = 15F + r.m_188501_() * 15F;
        float radius = 1.4F + r.m_188501_() * 1.6F;
        return new Devil(key, x0, z0, Math.cos(heading), Math.sin(heading), speed, born, life, height, radius, r.m_188501_() * 6.28F);
    }

    private static float chanceNow;
    private static long scanned = -1000L;

    /** Is it within {@code range} blocks of the camera now? */
    private static boolean near(Devil d, long now, Vec3 cam, double range) {
        d.at(now);
        double dx = d.x - cam.f_82479_;
        double dz = d.z - cam.f_82481_;
        return dx * dx + dz * dz < range * range;
    }

    /** The chance of a devil per cell and slot now (the same on every client of the world). */
    private static float chance(ClientLevel level) {
        if (PlanetWeatherRenderer.dustStrength() > 0.2F || SkyClient.sunHeight(level, 1F) < 0.15F) {
            return 0F;   // in a dust storm, and by night: none
        }
        long toStorm = SkyClient.ticksToStorm(level);
        return toStorm > 0L && toStorm <= 6000L ? 0.54F : 0.18F;
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (!CompatConfig.dustDevils() || !SkyClient.is(level, SkyClient.MARS)) {
            if (!DEVILS.isEmpty() || roar != null) {
                reset();
            }
            return;
        }
        long now = level.m_46467_();
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        // which devils exist around the camera now (every 20 ticks: a slot is 90 s long)
        if (Math.abs(now - scanned) >= 20L) {
            scanned = now;
            chanceNow = chance(level);
            float chance = chanceNow;
            Map<Long, Devil> keep = new HashMap<>();
            int ccx = Mth.m_14107_(cam.f_82479_ / CELL);
            int ccz = Mth.m_14107_(cam.f_82481_ / CELL);
            long slot = Math.floorDiv(now, (long) SLOT);
            // 2.14.0 (bug sweep V11): one that is seen stays until its time is over, wherever you or it go and whatever the chance
            // is now (at dusk and in a storm it fades). Before, only those that had started in the cells next to yours were kept:
            // following one, or stepping over a cell's edge, wiped it out in full view, and two players saw different ones.
            for (Devil d : DEVILS.values()) {
                if (d.key >= 0L && now <= d.born + d.life && (chance > 0F || d.shown > 0F) && near(d, now, cam, SEEN + 80.0)) {
                    keep.put(d.key, d);
                }
            }
            if (chance > 0F) {
                for (int i = -REACH; i <= REACH; i++) {
                    for (int j = -REACH; j <= REACH; j++) {
                        for (long s = slot - 2; s <= slot; s++) {   // up to 90 s of waiting and 120 s of life
                            Devil d = devil(ccx + i, ccz + j, s, chance);
                            if (d == null || now < d.born || now > d.born + d.life || keep.containsKey(d.key) || !near(d, now, cam, SEEN + 40.0)) {
                                continue;
                            }
                            keep.put(d.key, d);
                        }
                    }
                }
            }
            // called devils stay for their length, by day or night, storm or not
            CALLED.values().removeIf(d -> now > d.born + d.life);
            for (Devil d : CALLED.values()) {
                keep.put(d.key, d);
            }
            for (Devil d : DEVILS.values()) {
                if (!keep.containsKey(d.key)) {
                    d.anchor.alive = false;
                }
            }
            DEVILS.clear();
            DEVILS.putAll(keep);
        }
        if (DEVILS.isEmpty()) {
            if (roar != null) {
                roar.end();
            }
            return;
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        int div = status == ParticleStatus.DECREASED ? 3 : 1;
        boolean particles = status != ParticleStatus.MINIMAL && !mc.m_91104_();
        RandomSource r = level.f_46441_;
        Devil nearest = null;
        double nearestD = Double.MAX_VALUE;
        List<Devil> gone = new ArrayList<>();
        int followed = 0;
        for (Devil d : DEVILS.values()) {
            d.shown = d.key < 0L || chanceNow > 0F ? Math.min(1F, d.shown + FADE) : Math.max(0F, d.shown - FADE);
            d.at(now);
            double dx = d.x - cam.f_82479_;
            double dz = d.z - cam.f_82481_;
            double dist = Math.sqrt(dx * dx + dz * dz);
            int bx = Mth.m_14107_(d.x);
            int bz = Mth.m_14107_(d.z);
            boolean calledOne = d.key < 0L;   // called by a command: its place is the caller's choice
            if (dist > SEEN || !SkyClient.loaded(level, bx, bz) || followed >= 6) {
                if (calledOne && !d.logged) {
                    d.logged = true;
                    LOG.info("Bons Space Program [compat]: dust devil at {} {} not followed (distance {}, {} followed)", bx, bz, Math.round(dist), followed);
                }
                d.y = Double.NaN;
                continue;
            }
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, bx, bz);
            BlockPos ground = new BlockPos(bx, top, bz);
            ResourceLocation biome = level.m_204166_(ground).m_203543_().map(ResourceKey::m_135782_).orElse(null);
            if (calledOne && !d.logged) {
                // 2.6.18 photo review: session H logged "0 seen (3 called)"; this line says why the next time
                d.logged = true;
                LOG.info("Bons Space Program [compat]: dust devil at {} {}: distance {}, ground y {}, biome {}", bx, bz, Math.round(dist), top, biome);
            }
            if (!calledOne && (biome == null || !SURFACE.contains(biome))) {
                d.y = Double.NaN;
                gone.add(d);
                if (!naturalLogged) {
                    naturalLogged = true;
                    LOG.info("Bons Space Program [compat]: a dust devil at {} {} is not on the surface biomes (ground y {}, biome {})", bx, bz, top, biome);
                }
                continue;
            }
            followed++;
            if (Double.isNaN(d.y)) {
                seen++;
            }
            d.y = top;
            d.anchor.alive = true;
            d.anchor.x = d.x;
            d.anchor.z = d.z;
            d.anchor.baseY = top;
            d.anchor.height = d.height;
            d.anchor.radius = d.radius;
            if (dist < nearestD) {
                nearestD = dist;
                nearest = d;
            }
            if (particles && dist < 48.0 && d.alpha > 0.2F) {
                int n = Math.max(1, 5 / div);
                for (int k = 0; k < n; k++) {
                    double a = r.m_188500_() * Math.PI * 2.0;
                    double rr = d.radius * (0.4 + r.m_188500_() * 0.6);
                    AirParticle p = AirParticle.make(level, d.x + Math.cos(a) * rr, top + 0.2 + r.m_188500_() * 2.0, d.z + Math.sin(a) * rr, 0, 0, 0,
                            AirStyles.DEVIL_GRAIN, AirParticle.KIND_MOTE);
                    if (p != null) {
                        mc.f_91061_.m_107344_(p.anchor(d.anchor));
                        grainCount++;
                    }
                }
                if (dist < 6.0) {
                    // the spray it throws at you: grains along its spin, past your face
                    for (int k = 0; k < Math.max(1, 4 / div); k++) {
                        double sx = -dz / Math.max(0.5, dist) * 0.45;
                        double sz = dx / Math.max(0.5, dist) * 0.45;
                        AirParticle p = AirParticle.make(level, cam.f_82479_ + (r.m_188500_() - 0.5) * 3.0, cam.f_82480_ - 0.5 + r.m_188500_() * 2.0,
                                cam.f_82481_ + (r.m_188500_() - 0.5) * 3.0, sx, (r.m_188500_() - 0.3) * 0.05, sz, AirStyles.DEVIL_SPRAY,
                                AirParticle.KIND_MOTE);
                        if (p != null) {
                            mc.f_91061_.m_107344_(p);
                            grainCount++;
                        }
                    }
                }
            }
        }
        for (Devil d : gone) {
            d.anchor.alive = false;
        }
        if (nearest != null && nearestD < 40.0 && CompatConfig.stormVoices() && !mc.m_91104_()) {
            roar = AirSounds.keep(roar, "air.dust_devil", SoundSource.AMBIENT, 0.08F);
            roar.at(nearest.x, nearest.y + 3.0, nearest.z);
            roar.set(0.55F * nearest.alpha, 0.85F + 0.15F * (float) Math.sin(now * 0.05));
        } else if (roar != null) {
            roar.end();
        }
    }

    /** AFTER_PARTICLES: the columns. */
    static void draw(RenderLevelStageEvent event) {
        if (DEVILS.isEmpty() || !CompatConfig.dustDevils()) {
            return;
        }
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (level == null) {
            return;
        }
        float pt = event.getPartialTick();
        double t = level.m_46467_() + pt;
        Vec3 cam = event.getCamera().m_90583_();
        boolean begun = false;
        for (Devil d : DEVILS.values()) {
            if (Double.isNaN(d.y) || d.alpha <= 0.01F) {
                continue;
            }
            if (!begun) {
                if (!FarQuads.begin(event.getPoseStack(), false)) {
                    return;
                }
                begun = true;
            }
            d.at(t);
            float bx = (float) (d.x - cam.f_82479_);
            float by = (float) (d.y - cam.f_82480_);
            float bz = (float) (d.z - cam.f_82481_);
            float dl = Mth.m_14116_(bx * bx + bz * bz);
            float px = dl < 1.0E-3F ? 1F : -bz / dl;   // across the line of sight, for the twist
            float pz = dl < 1.0E-3F ? 0F : bx / dl;
            // 2.6.18 photo review (session B, the owner's pack): the old column (alpha 0.34 -> 0.18, the plain's own tan) did
            // not read against Mars' haze at 100-200 blocks. Now pale (lighter than both the orange plain and the tan sky),
            // denser (0.62 at the foot -> 0.30 at the top; the particle shader drops alpha under 0.1, so a puff shows to about
            // two thirds of its quad) and smooth (FarQuads' 128 x 128 soft grain)
            for (int i = 0; i < 12; i++) {
                float f = i / 11F;
                float w = d.radius * (0.8F + 1.8F * f * f);
                float twist = (float) Math.sin(t * 0.25 + f * 4.0 + d.phase) * d.radius * 0.45F;
                float a = d.alpha * (0.62F - 0.32F * f);
                float lift = 0.04F * f;   // a little paler up the column, where the sun catches the thinner dust
                FarQuads.upright(bx + px * twist, by + 0.6F + f * d.height, bz + pz * twist, w, Math.max(1.4F, d.height / 9F), 0.96F + lift, 0.86F + lift,
                        0.72F + lift, a, FarQuads.SKY_LIGHT);
            }
            // the skirt of dust at its foot
            for (int i = 0; i < 3; i++) {
                float o = (i - 1) * d.radius * 0.9F;
                FarQuads.upright(bx + px * o, by + 0.8F, bz + pz * o, d.radius * 2.4F, 1.6F, 0.94F, 0.84F, 0.70F, d.alpha * 0.40F, FarQuads.SKY_LIGHT);
            }
        }
        if (begun) {
            FarQuads.end();
        }
    }
}
