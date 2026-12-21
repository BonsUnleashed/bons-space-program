package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.18 (space sweep 7 A17 f, lane air_big): Mercury's lava breathes. Open lava (a lava source under the open sky) is
 * found around the player from the heightmap (24 columns every half second within 28 blocks; at most 24 spots kept, those
 * gone further than 40 blocks or unseen for 20 s dropped). On it:
 * <ul>
 *   <li>fountains: now and then (about one every 1.2 s) a burst of glowing spatter (AirParticle SPARK, cooling to dark
 *       red) and a few of vanilla's lava pops leaps 1 to 3 blocks up, with a spatter sound;</li>
 *   <li>crust: dark plates drift on the surface (at most 14, CrustParticle) and crack bright again: each thins out over its
 *       last third and throws a few embers;</li>
 *   <li>booms far off, every 10 to 30 s from a random side while lava is near.</li>
 * </ul>
 * Budget: 24 heightmap reads every 10 ticks; at most 12 spatter + 3 pops a burst; 14 plates; one boom at a time.
 */
public final class LavaSea {
    private static final int MAX_SPOTS = 24;
    private static final int MAX_PLATES = 14;
    private static final Map<Long, long[]> SPOTS = new LinkedHashMap<>();   // pos key -> {x, y, z, last seen tick}
    private static final List<CrustParticle> PLATES = new ArrayList<>();
    private static int nextBoom = 300;
    private static long fountains;
    private static long plates;
    private static long booms;

    private LavaSea() {
    }

    static void reset() {
        SPOTS.clear();
        PLATES.clear();
    }

    static String report() {
        return fountains == 0 && plates == 0 ? "" : "lava sea: fountains " + fountains + ", crust plates " + plates + ", booms " + booms;
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (!CompatConfig.lavaSeaBreath() || !SkyClient.is(level, SkyClient.MERCURY)) {
            if (!SPOTS.isEmpty()) {
                reset();
            }
            return;
        }
        if (mc.m_91104_()) {
            return;
        }
        long now = level.m_46467_();
        RandomSource r = level.f_46441_;
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        if (now % 10L == 0L) {
            probe(level, cam, r, now);
        }
        PLATES.removeIf(p -> !p.m_107276_());
        if (SPOTS.isEmpty()) {
            return;
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        boolean particles = status != ParticleStatus.MINIMAL;
        int div = status == ParticleStatus.DECREASED ? 3 : 1;
        List<long[]> spots = new ArrayList<>(SPOTS.values());
        if (particles && r.m_188501_() < 0.04F) {
            long[] s = spots.get(r.m_188503_(spots.size()));
            fountain(mc, level, r, s[0] + 0.5, s[1] + 0.95, s[2] + 0.5, div);
        }
        if (particles && PLATES.size() < MAX_PLATES / div && r.m_188501_() < 0.08F) {
            // 2.6.18 photo review: a real plate (air_crust: opaque, cracked) 2.8 to 6.4 blocks across; the soft grain read as a
            // faint blotch on the bright lava
            TextureAtlasSprite sprite = FarQuads.crustSprite();
            long[] s = spots.get(r.m_188503_(spots.size()));
            if (sprite != null) {
                CrustParticle p = new CrustParticle(level, s[0] + r.m_188500_(), s[1] + 0.93, s[2] + r.m_188500_(), sprite, 1.4F + r.m_188501_() * 1.8F,
                        200 + r.m_188503_(400), r);
                mc.f_91061_.m_107344_(p);
                PLATES.add(p);
                plates++;
            }
        }
        for (CrustParticle p : PLATES) {
            if (p.cracking() && particles) {
                for (int k = 0; k < Math.max(1, 3 / div); k++) {
                    AirParticle e = AirParticle.make(level, p.px() + (r.m_188500_() - 0.5), p.py() + 0.05, p.pz() + (r.m_188500_() - 0.5), 0, 0, 0,
                            AirStyles.TUBE_EMBERS, AirParticle.KIND_EMBER);
                    if (e != null) {
                        mc.f_91061_.m_107344_(e);
                    }
                }
            }
        }
        if (--nextBoom <= 0) {
            nextBoom = 200 + r.m_188503_(400);
            double a = r.m_188500_() * Math.PI * 2.0;
            AirSounds.toward("ground.lava.boom", SoundSource.AMBIENT, 0.2F + 0.2F * r.m_188501_(), 0.5F + 0.2F * r.m_188501_(), cam,
                    cam.f_82479_ + Math.cos(a) * 60.0, cam.f_82480_ - 10.0, cam.f_82481_ + Math.sin(a) * 60.0, 0);
            booms++;
        }
    }

    private static void probe(ClientLevel level, Vec3 cam, RandomSource r, long now) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 24; k++) {
            int x = Mth.m_14107_(cam.f_82479_) + r.m_188503_(57) - 28;
            int z = Mth.m_14107_(cam.f_82481_) + r.m_188503_(57) - 28;
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (top <= level.m_141937_() || Math.abs(top - cam.f_82480_) > 30.0) {
                continue;
            }
            pos.m_122178_(x, top - 1, z);
            if (!level.m_6425_(pos).m_205070_(FluidTags.f_13132_) || !level.m_6425_(pos).m_76170_()) {
                continue;   // a lava source at the top of the column only
            }
            long key = pos.m_121878_();
            SPOTS.put(key, new long[] {x, top - 1, z, now});
        }
        SPOTS.values().removeIf(s -> now - s[3] > 400 || sq(s[0] - cam.f_82479_) + sq(s[2] - cam.f_82481_) > 1600.0);
        while (SPOTS.size() > MAX_SPOTS) {
            Long first = SPOTS.keySet().iterator().next();
            SPOTS.remove(first);
        }
    }

    private static double sq(double v) {
        return v * v;
    }

    private static void fountain(Minecraft mc, ClientLevel level, RandomSource r, double x, double y, double z, int div) {
        int n = (10 + r.m_188503_(9)) / div;   // 2.6.18 photo review: 6-12 -> 10-18, thrown higher
        for (int k = 0; k < n; k++) {
            AirParticle p = AirParticle.make(level, x + (r.m_188500_() - 0.5) * 0.8, y, z + (r.m_188500_() - 0.5) * 0.8, (r.m_188500_() - 0.5) * 0.14,
                    0.22 + r.m_188500_() * 0.20, (r.m_188500_() - 0.5) * 0.14, AirStyles.LAVA_SPATTER, AirParticle.KIND_EMBER);
            if (p != null) {
                mc.f_91061_.m_107344_(p);
            }
        }
        for (int k = 0; k < Math.max(1, 3 / div); k++) {
            level.m_7106_(ParticleTypes.f_123756_, x + (r.m_188500_() - 0.5), y, z + (r.m_188500_() - 0.5), 0.0, 0.0, 0.0);   // lava pop
        }
        AirSounds.at("ground.lava.spatter", SoundSource.AMBIENT, 0.3F + 0.2F * r.m_188501_(), 0.8F + 0.3F * r.m_188501_(), x, y, z, 0);
        fountains++;
    }
}
