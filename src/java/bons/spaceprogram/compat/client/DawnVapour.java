package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.18 (space sweep 7 A17 b, lane air_big): dawn vapour. The night's frost (the tint by sun height is the shader part,
 * staged for Bons Space Sky in work/shader) sublimes at sunrise: for about 90 s from sunrise (day time 23200 to 1000)
 * thin, slow, large wisps lift off the open ground around the player and drift with the wind, on Mars' surface, the Moon
 * and Europa's ice. Silent. Not on Pluto (the owner's open question).
 *
 * <p>2.6.18 photo review (sessions H, C4, C6): as particles the wisps (2110 logged in C6) came out as faint dark smudges
 * on the plain (see SoftPuffs: under the owner's pack a translucent particle darkens the haze's light behind it). Now the
 * vapour is ground mist of SoftPuffs: patches 4.8 to 7.5 blocks across and 2.8 to 4.4 tall at first, growing by 70 %
 * (flattened: wider than tall), over open ground 8 to 36 blocks out, drifting with the wind and hardly rising, 10 to 15 s
 * each; one new patch a tick at the peak (a third at Decreased, none at Minimal), some 250 alive. Session C8 drew 290 of
 * them and none showed: white at alpha 0.4, lit by the same orange dawn light as the sand, took the sand's colour. Now
 * blue-white (frost vapour) and denser, so it stays paler and greyer than the lit sand.
 */
public final class DawnVapour {
    private static final int START = 23200;
    private static final int LENGTH = 1800;
    private static final Set<ResourceLocation> GROUND = Set.of(new ResourceLocation("cosmos", "martianlands"),
            new ResourceLocation("ad_astra", "martian_wastelands"), new ResourceLocation("ad_astra", "martian_canyon_creek"),
            new ResourceLocation("ad_astra", "martian_polar_caps"), new ResourceLocation("bons_space_program", "martian_lowlands"),
            new ResourceLocation("cosmos", "earth_moon_land"), new ResourceLocation("bons_space_program", "lunar_maria"),
            new ResourceLocation("cosmos", "frostylands"), new ResourceLocation("bons_space_program", "europa_chaos"));
    private static long wisps;
    private static long ticks;

    private DawnVapour() {
    }

    static String report() {
        return ticks == 0 ? "" : "dawn vapour: " + ticks + " ticks, wisps " + wisps;
    }

    /** 0..1 over the 90 s after sunrise: up in 15 s, down over the last 30 s. */
    static float dawn(ClientLevel level) {
        int t = Math.floorMod(SkyClient.dayTime(level) - START, 24000);
        if (t >= LENGTH) {
            return 0F;
        }
        return Math.max(0F, Math.min(1F, Math.min(t / 300F, (LENGTH - t) / 600F)));
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (!CompatConfig.dawnVapour() || mc.m_91104_()) {
            return;
        }
        boolean world = SkyClient.is(level, SkyClient.MARS) || SkyClient.is(level, SkyClient.MOON) || SkyClient.is(level, SkyClient.EUROPA);
        float env = world ? dawn(level) : 0F;
        if (env <= 0.01F) {
            return;
        }
        ticks++;
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        RandomSource r = level.f_46441_;
        // 2.6.18 photo review (session C6): SoftPuffs ground mist, one patch a tick at the peak
        float rate = env / (status == ParticleStatus.DECREASED ? 3F : 1F);
        int n = (int) (rate + r.m_188501_());
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        double wind = SkyClient.windAngle(level);
        double wx = Math.cos(wind);
        double wz = Math.sin(wind);
        for (int k = 0; k < n; k++) {
            double ang = r.m_188500_() * Math.PI * 2.0;
            double dist = 8.0 + r.m_188500_() * 28.0;
            int x = Mth.m_14107_(cam.f_82479_ + Math.cos(ang) * dist);
            int z = Mth.m_14107_(cam.f_82481_ + Math.sin(ang) * dist);
            if (!SkyClient.loaded(level, x, z)) {
                continue;
            }
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(top - cam.f_82480_) > 14.0) {
                continue;
            }
            BlockPos at = new BlockPos(x, top, z);
            if (!level.m_6425_(at.m_7495_()).m_76178_()) {
                continue;   // not off water or a pool
            }
            ResourceLocation biome = level.m_204166_(at).m_203543_().map(ResourceKey::m_135782_).orElse(null);
            if (biome == null || !GROUND.contains(biome)) {
                continue;
            }
            float drift = 0.012F + r.m_188501_() * 0.010F;
            float shade = 0.96F + r.m_188501_() * 0.04F;
            // 2.6.18 photo review (session C8: 290 patches drawn, none seen): white at alpha 0.4 lit by the same orange dawn
            // light as the sand comes out the sand's own colour. Now a cool blue-white (frost vapour) that stays paler and
            // less saturated than the lit sand, denser (0.55-0.7: more of the soft grain stays over the 0.1 cut) and bigger
            if (SoftPuffs.add(level, x + r.m_188500_(), top + 0.6 + r.m_188500_() * 0.6, z + r.m_188500_(), wx * drift, 0.003 + r.m_188500_() * 0.006,
                    wz * drift, 1.4F + r.m_188501_() * 0.8F, 0.7F, 200 + r.m_188503_(100), 0.84F * shade, 0.90F * shade, shade,
                    0.55F + r.m_188501_() * 0.15F, SoftPuffs.MIST)) {
                wisps++;
            }
        }
    }
}
