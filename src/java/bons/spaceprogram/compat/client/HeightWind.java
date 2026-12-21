package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.18 (space sweep 7 A18 d, lane air_big): wind by height. A looping vanilla wind (the elytra's) laid over each world's
 * own soundscape loop (X8), whose pitch and loudness follow where you are:
 * <ul>
 *   <li>the five gas giants: pitch 0.5 at y -64 rising to 1.6 at y 320, louder in the open (sky above) and in a squall;
 *       between two decks (a block within 28 above and within 28 below the camera, probed twice a second) the wind booms
 *       now and then, from a random side (every 8 to 20 s);</li>
 *   <li>Mars' surface: in a canyon (walls 10 or more blocks high on two opposite sides within 20 blocks, under the open
 *       sky; or Ad Astra's canyon creek biome) the wind funnels into a howl, deeper the deeper the canyon, quieter while
 *       a dust storm howls over it.</li>
 * </ul>
 * Cost: twice a second 25 heightmap reads and a biome read (Mars) or 28 block reads (the giants); one or two looping
 * sounds. Never on Pluto.
 */
public final class HeightWind {
    private static final ResourceLocation CANYON_CREEK = new ResourceLocation("ad_astra", "martian_canyon_creek");
    private static AirSounds.Loop wind;
    private static AirSounds.Loop canyon;
    private static boolean gap;
    private static float exposure = 1F;
    private static float canyonDepth;
    private static int nextBoom = 200;
    private static long windTicks;
    private static long canyonTicks;
    private static long booms;

    private HeightWind() {
    }

    static void reset() {
        if (wind != null) {
            wind.end();
        }
        if (canyon != null) {
            canyon.end();
        }
        gap = false;
        canyonDepth = 0F;
    }

    static String report() {
        return windTicks == 0 && canyonTicks == 0 ? "" : "wind by height: " + windTicks + " ticks on giants (" + booms + " booms), canyon howl "
                + canyonTicks + " ticks";
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (!CompatConfig.heightWind() || SkyClient.pluto(level) || mc.m_91104_()) {
            if (!CompatConfig.heightWind()) {
                reset();
            }
            return;
        }
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        boolean probe = (level.m_46467_() % 10L) == 0L;
        if (GasGiantFog.isGiant(level)) {
            if (probe) {
                probeGiant(level, cam);
            }
            float h = Mth.m_14036_((float) (cam.f_82480_ + 64.0) / 384F, 0F, 1F);
            float vol = (0.07F + 0.12F * h) * exposure + 0.10F * SkyClient.squall();
            wind = AirSounds.keep(wind, "air.wind.height", SoundSource.AMBIENT, 0.04F);
            wind.set(vol, 0.5F + 1.1F * h);
            windTicks++;
            if (gap && --nextBoom <= 0) {
                RandomSource r = level.f_46441_;
                double a = r.m_188500_() * Math.PI * 2.0;
                AirSounds.toward("air.wind.boom", SoundSource.AMBIENT, 0.08F + 0.08F * r.m_188501_(), 0.5F + 0.1F * r.m_188501_(), cam,
                        cam.f_82479_ + Math.cos(a) * 30.0, cam.f_82480_ + (r.m_188500_() - 0.5) * 20.0, cam.f_82481_ + Math.sin(a) * 30.0, 0);
                nextBoom = 160 + r.m_188503_(240);
                booms++;
            }
        } else if (wind != null) {
            wind.end();
        }
        if (SkyClient.is(level, SkyClient.MARS)) {
            if (probe) {
                canyonDepth = canyon(level, cam);
            }
            if (canyonDepth > 0.05F) {
                float dust = PlanetWeatherRenderer.dustStrength();
                canyon = AirSounds.keep(canyon, "air.wind.canyon", SoundSource.AMBIENT, 0.03F);
                canyon.set((0.05F + 0.22F * canyonDepth) * (1F - 0.6F * dust), 0.62F + 0.25F * canyonDepth);
                canyonTicks++;
            } else if (canyon != null) {
                canyon.end();
            }
        } else if (canyon != null) {
            canyon.end();
        }
    }

    /** Between two decks? And how open is the air around the camera (sky above: 1, under a deck: 0.55)? */
    private static void probeGiant(ClientLevel level, Vec3 cam) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x = Mth.m_14107_(cam.f_82479_);
        int y = Mth.m_14107_(cam.f_82480_);
        int z = Mth.m_14107_(cam.f_82481_);
        boolean above = false;
        boolean below = false;
        for (int d = 2; d <= 28; d += 2) {
            if (!above) {
                pos.m_122178_(x, y + d, z);
                above = !level.m_8055_(pos).m_60795_();
            }
            if (!below) {
                pos.m_122178_(x, y - d, z);
                below = !level.m_8055_(pos).m_60795_();
            }
        }
        gap = above && below;
        exposure = above ? 0.55F : 1F;
    }

    /** 0 (no canyon) to 1 (walls 30 blocks high on both sides): Mars' surface, under the open sky. */
    private static float canyon(ClientLevel level, Vec3 cam) {
        BlockPos at = BlockPos.m_274446_(cam);
        if (!level.m_45527_(at.m_7494_())) {
            return 0F;   // under a roof, in the Hollows
        }
        int ground = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, at.m_123341_(), at.m_123343_());
        if (cam.f_82480_ > ground + 12) {
            return 0F;   // flying high over it
        }
        float[] wall = new float[8];
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0;
            float best = 0F;
            for (int d = 6; d <= 20; d += 7) {
                int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, Mth.m_14107_(cam.f_82479_ + Math.cos(a) * d),
                        Mth.m_14107_(cam.f_82481_ + Math.sin(a) * d));
                best = Math.max(best, top - ground);
            }
            wall[i] = best;
        }
        float depth = 0F;
        for (int i = 0; i < 4; i++) {
            // two opposite sides (or nearly: i + 3, i + 5)
            float a = wall[i];
            float b = Math.max(wall[i + 4], Math.max(wall[(i + 3) % 8], wall[(i + 5) % 8]));
            if (a >= 10F && b >= 10F) {
                depth = Math.max(depth, Math.min(a, b) / 30F);
            }
        }
        ResourceLocation biome = level.m_204166_(at).m_203543_().map(ResourceKey::m_135782_).orElse(null);
        if (CANYON_CREEK.equals(biome)) {
            depth = Math.max(depth, 0.5F);
        }
        return Math.min(1F, depth);
    }
}
