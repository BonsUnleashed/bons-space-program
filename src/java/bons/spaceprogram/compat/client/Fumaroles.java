package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.18 (space sweep 7 A17 g, lane air_big): fumaroles that sigh steam on a rhythm.
 * <ul>
 *   <li>Mercury's terraces: about one column in 211 of the terraces (top y 66 to 140, above the lava sea, solid rock)
 *       is a vent, chosen by a hash of the column, so every player sees the same vents (scanned every 2 s within 24
 *       blocks).</li>
 *   <li>Mars' vent gardens (a Martian Hollow): the magma-tipped chimneys (the mars lane's HO7) breathe: magma blocks with
 *       air above, found by 48 random cells a tick around the camera while it is in the vent gardens.</li>
 * </ul>
 * Each vent has its own period (6 to 12 s) and phase from its position: for 2.5 s of each it puffs rising steam (2 a
 * tick, 1 at Decreased particles, none at Minimal) and sighs once (a vanilla breath and fizz, low). At most 12 vents
 * followed; those further than 40 blocks are dropped. Nothing is placed or changed.
 *
 * <p>2.6.18 photo review (session C6): the steam (particles of the 16 x 16 grain at alpha 0.4 to 0.6) read over Mercury's
 * black sky as a thin dark smoke, and between bursts a vent could not be found. Now each burst is a jet of SoftPuffs
 * (dense, 0.3 to 0.45 wide growing five times, thrown up 0.16 to 0.26 a tick and stopping 4 to 5 blocks up, where it
 * spreads into a small cloud), and between bursts a thin wisp leaves the vent every 12 ticks, so it can be found.
 */
public final class Fumaroles {
    private static final ResourceLocation VENT_GARDENS = new ResourceLocation("bons_space_program", "mars_vent_gardens");
    private static final int MAX = 12;
    private static final int BURST = 50;   // 2.6.18 photo review: 36 -> 50 ticks, periods 7-15 s -> 6-12 s (stills caught none)

    private record Vent(double x, double y, double z, int period, int phase, boolean warm) {
    }

    private static final Map<Long, Vent> VENTS = new HashMap<>();
    private static long puffs;
    private static long sighs;

    private Fumaroles() {
    }

    static void reset() {
        VENTS.clear();
    }

    static String report() {
        return puffs == 0 ? "" : "fumaroles: steam puffs " + puffs + ", sighs " + sighs;
    }

    private static int hash(int x, int z) {
        long a = (long) x * 73856093L ^ (long) z * 19349663L ^ 0x46554D41L;
        a ^= a >>> 33;
        a *= 0xff51afd7ed558ccdL;
        a ^= a >>> 33;
        return (int) (a & 0x7FFFFFFF);
    }

    private static void put(long key, double x, double y, double z, int h, boolean warm) {
        if (VENTS.containsKey(key) || VENTS.size() >= MAX) {
            return;
        }
        int period = 120 + (h >>> 8) % 120;
        VENTS.put(key, new Vent(x, y, z, period, (h >>> 16) % period, warm));
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (!CompatConfig.fumaroles() || mc.m_91104_()) {
            return;
        }
        boolean mercury = SkyClient.is(level, SkyClient.MERCURY);
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        BlockPos at = BlockPos.m_274446_(cam);
        boolean gardens = false;
        if (SkyClient.is(level, SkyClient.MARS)) {
            ResourceLocation biome = level.m_204166_(at).m_203543_().map(ResourceKey::m_135782_).orElse(null);
            gardens = VENT_GARDENS.equals(biome);
        }
        if (!mercury && !gardens) {
            if (!VENTS.isEmpty()) {
                VENTS.clear();
            }
            return;
        }
        long now = level.m_46467_();
        RandomSource r = level.f_46441_;
        VENTS.values().removeIf(v -> (v.x() - cam.f_82479_) * (v.x() - cam.f_82479_) + (v.z() - cam.f_82481_) * (v.z() - cam.f_82481_) > 1600.0);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        if (mercury && now % 40L == 0L) {
            int cx = at.m_123341_();
            int cz = at.m_123343_();
            for (int x = cx - 24; x <= cx + 24; x++) {
                for (int z = cz - 24; z <= cz + 24; z++) {
                    int h = hash(x, z);
                    if (h % 211 != 0) {
                        continue;
                    }
                    int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
                    if (top < 66 || top > 140 || Math.abs(top - cam.f_82480_) > 20.0) {
                        continue;
                    }
                    pos.m_122178_(x, top - 1, z);
                    BlockState s = level.m_8055_(pos);
                    if (s.m_60795_() || !level.m_6425_(pos).m_76178_()) {
                        continue;   // rock, not lava or a pool
                    }
                    put(pos.m_121878_(), x + 0.5, top, z + 0.5, h, false);
                }
            }
        }
        if (gardens) {
            for (int i = 0; i < 48 && VENTS.size() < MAX; i++) {
                pos.m_122178_(at.m_123341_() + r.m_188503_(14) - r.m_188503_(14), at.m_123342_() + r.m_188503_(10) - r.m_188503_(10),
                        at.m_123343_() + r.m_188503_(14) - r.m_188503_(14));
                if (!level.m_8055_(pos).m_60713_(Blocks.f_50450_) || !level.m_8055_(pos.m_7494_()).m_60795_()) {
                    continue;   // a magma tip with air above
                }
                put(pos.m_121878_(), pos.m_123341_() + 0.5, pos.m_123342_() + 1.0, pos.m_123343_() + 0.5, hash(pos.m_123341_(), pos.m_123343_()), true);
            }
        }
        if (VENTS.isEmpty()) {
            return;
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        int n = status == ParticleStatus.DECREASED ? 1 : 2;
        for (Vent v : VENTS.values()) {
            int k = (int) Math.floorMod(now + v.phase(), (long) v.period());
            if (k >= BURST) {
                // between bursts: a thin wisp now and then, so the vent can be found
                if (k % 12 == 0) {
                    jet(level, v, r, 0.22F, 0.07F, 0.35F);
                }
                continue;
            }
            if (k == 0) {
                AirSounds.at("ground.vent.sigh", SoundSource.AMBIENT, 0.22F + 0.12F * r.m_188501_(), 0.5F + 0.2F * r.m_188501_(), v.x(), v.y(), v.z(), 0);
                sighs++;
            }
            float strength = 1F - Math.abs(k - BURST * 0.35F) / BURST;   // a breath: up, then out
            for (int i = 0; i < n; i++) {
                if (r.m_188501_() > strength) {
                    continue;
                }
                jet(level, v, r, 0.30F + r.m_188501_() * 0.15F, 0.16F + r.m_188501_() * 0.10F, 0.65F + r.m_188501_() * 0.2F);
            }
        }
    }

    /** One puff of a vent's jet (SoftPuffs): half-size size growing five times, thrown up at speed, core alpha a. */
    private static void jet(ClientLevel level, Vent v, RandomSource r, float size, float speed, float a) {
        float shade = 0.95F + r.m_188501_() * 0.05F;
        float cr = (v.warm() ? 0.96F : 0.93F) * shade;
        float cg = (v.warm() ? 0.91F : 0.93F) * shade;
        float cb = (v.warm() ? 0.86F : 0.92F) * shade;
        if (SoftPuffs.add(level, v.x() + (r.m_188500_() - 0.5) * 0.4, v.y() + 0.1, v.z() + (r.m_188500_() - 0.5) * 0.4, (r.m_188500_() - 0.5) * 0.02,
                speed, (r.m_188500_() - 0.5) * 0.02, size, 4F, 55 + r.m_188503_(30), cr, cg, cb, a, SoftPuffs.JET)) {
            puffs++;
        }
    }
}
