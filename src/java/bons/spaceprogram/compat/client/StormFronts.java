package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;

/**
 * 2.6.18 (space sweep 7 A18 a + g, lane air_big; the owner 2026-11-22 "DO IT ALL!"): storms with a front, a voice and an
 * aftermath, on the storms that exist (Mars' dust storm, Venus' acid storm, Glacio's ice storm, Uranus' and Neptune's
 * diamond rain) and, for its wall only, on the giants' squalls (Squalls draws the rest). Looks and sounds only: every
 * storm keeps exactly its effects and its timing (PlanetWeather carves the front from the clear phase it drew anyway).
 * <ul>
 *   <li><b>The front:</b> over the last 70 s before a storm (SkyClient.front, from the server's phase timing) a wall of
 *       haze in the storm's colour comes in from upwind (the dust storm's own wind; on the other worlds the same law
 *       shifted per world): a straight wall of dust 50 to 130 blocks tall, from 320 blocks out to 16, lit by the sky and
 *       depth-tested against the ground (FarQuads, AFTER_PARTICLES). Since the photo reviews (sessions B, C6) it stands
 *       on the surface under it (sea or land) and fades in from nothing there, and it is a textured wall of dust in two
 *       layers (a cauliflower crest of billows, soft folds, a dense dark base; the rear layer taller and lighter), both
 *       drifting slowly along the front and breathing, so the crest boils; every tone is in the texture (the owner's
 *       pack flat-shades particle vertex colours), and it thins out to both ends far to the sides.
 *       Over its last fifth the fog closes in and takes the haze's colour, and that haze hands over smoothly to the
 *       storm's own fog (Mars' dust fog; on the precipitation worlds a moderate storm haze, 40 % of the fog distance at
 *       full rain).</li>
 *   <li><b>The voice:</b> the dust storm howls (a wind loop that rises with the front and swells with the dust), ice
 *       grains hiss and stream sideways over Glacio's snow, acid hisses and steams where it lands on Venus, diamond rain
 *       rings and glints on the decks of Uranus and Neptune; the front of every storm brings a rising wind.</li>
 *   <li><b>The aftermath:</b> after a dust storm a pale haze lingers and pale dust settles out of the air for three
 *       minutes (fog colour and distance, settling motes); after an acid storm the rocks steam for two minutes.</li>
 * </ul>
 * Budgets: the wall is 48 to 192 quads in one or two draws while a front shows (round 9: the rear only where the front
 * does not hide it); grains at most 12 a tick (Glacio), steam 6, rings
 * one a few ticks apart, settling dust 10 a tick; a third at Decreased particles, none at Minimal. Nothing on Pluto.
 */
public final class StormFronts {
    private static final Map<ResourceLocation, float[]> HAZE = Map.of(
            SkyClient.MARS, new float[] {0.74F, 0.46F, 0.30F},
            SkyClient.VENUS, new float[] {0.80F, 0.62F, 0.34F},
            SkyClient.GLACIO, new float[] {0.86F, 0.90F, 0.96F},
            SkyClient.URANUS, new float[] {0.62F, 0.84F, 0.86F},
            SkyClient.NEPTUNE, new float[] {0.46F, 0.58F, 0.88F});
    /** The front's wind on each world: {pitch, volume at full front}. */
    private static final Map<ResourceLocation, float[]> FRONT_WIND = Map.of(
            SkyClient.VENUS, new float[] {0.70F, 0.30F},
            SkyClient.GLACIO, new float[] {0.95F, 0.26F},
            SkyClient.URANUS, new float[] {1.15F, 0.22F},
            SkyClient.NEPTUNE, new float[] {0.95F, 0.24F});
    private static final float[] PALE_DUST = {0.88F, 0.78F, 0.66F};
    /** MA6: the great basin's haze, a cool blue-grey dust (Mars' low air scatters blue). */
    private static final float[] BASIN_HAZE = {0.60F, 0.64F, 0.74F};
    private static float basin;
    private static long basinTicks;
    private static final int MARS_AFTER = 3600;
    private static final int VENUS_AFTER = 2400;

    private static AirSounds.Loop voice;
    private static AirSounds.Loop hiss;
    private static ClientLevel world;
    private static float front;
    private static float haze;
    private static float stormHaze;
    private static float strength;
    private static float peak;
    private static int afterTicks = -1;
    private static int afterLen;
    private static float after;
    private static long frontFrames;
    private static long frontTicks;
    private static long grains;
    private static long steams;
    private static long rings;
    private static long settles;
    private static long aftermaths;

    private StormFronts() {
    }

    static void reset() {
        world = null;
        front = haze = stormHaze = strength = peak = after = basin = 0F;
        land = Float.NaN;
        afterTicks = -1;
        if (voice != null) {
            voice.end();
        }
        if (hiss != null) {
            hiss.end();
        }
    }

    static String report() {
        if (frontTicks == 0 && grains == 0 && steams == 0 && rings == 0 && settles == 0 && basinTicks == 0) {
            return "";
        }
        return "storm fronts: " + frontTicks + " front ticks (wall drawn in " + frontFrames + " frames), ice grains " + grains + ", acid steam "
                + steams + ", diamond rings " + rings + ", aftermaths " + aftermaths + " (settling dust " + settles + "), basin haze " + basinTicks
                + " ticks";
    }

    /** The wall's colour: a storm world's haze, a squall world's deep colour darkened; null elsewhere. */
    static float[] colour(ClientLevel level) {
        float[] c = HAZE.get(level.m_46472_().m_135782_());
        if (c != null) {
            return c;
        }
        if (SkyClient.squallWorld(level)) {
            float[] d = GasGiantFog.deepColour(level);
            return d == null ? null : new float[] {d[0] * 0.8F, d[1] * 0.8F, d[2] * 0.8F};
        }
        return null;
    }

    /** How strong this world's storm blows on this client now, 0..1. */
    private static float strength(ClientLevel level) {
        if (SkyClient.is(level, SkyClient.MARS)) {
            return PlanetWeatherRenderer.dustStrength();
        }
        if (SkyClient.squallWorld(level)) {
            return SkyClient.squall();
        }
        return level.m_46722_(1.0F);
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (level != world) {
            reset();
            world = level;
        }
        float[] c = colour(level);
        if (c == null || SkyClient.pluto(level)) {
            front = haze = stormHaze = after = 0F;
            if (voice != null) {
                voice.end();
            }
            if (hiss != null) {
                hiss.end();
            }
            return;
        }
        boolean fronts = CompatConfig.stormFronts();
        front = fronts ? SkyClient.front(level, 1F) : 0F;
        if (front > 0F) {
            frontTicks++;
        }
        // MA6: the basin's haze eases in and out (about 5 s)
        float bt = basinTarget(level, mc.f_91063_.m_109153_().m_90583_());
        basin = bt > basin ? Math.min(bt, basin + 0.01F) : Math.max(bt, basin - 0.01F);
        if (basin > 0.001F) {
            basinTicks++;
        }
        float s = strength(level);
        strength = s;
        boolean squallWorld = SkyClient.squallWorld(level);
        // the front's haze rises over its last part and hands over to the storm's own fog as that builds
        float want = front > 0F ? smooth(0.55F, 1F, front) : 0F;
        haze = want > haze ? Math.min(want, haze + 0.02F) : Math.max(want, haze - 0.004F);
        boolean rainWorld = !SkyClient.is(level, SkyClient.MARS) && !squallWorld;
        stormHaze = fronts && rainWorld ? 0.4F * s : 0F;
        // the aftermath starts when a storm that blew at half strength or more has died down
        int len = SkyClient.is(level, SkyClient.MARS) ? MARS_AFTER : SkyClient.is(level, SkyClient.VENUS) ? VENUS_AFTER : 0;
        if (s >= 0.5F) {
            peak = Math.max(peak, s);
            afterTicks = -1;
        } else if (s <= 0.02F && peak >= 0.5F) {
            peak = 0F;
            afterLen = len;
            afterTicks = afterLen > 0 ? 0 : -1;
            if (afterTicks == 0) {
                aftermaths++;
            }
        }
        if (afterTicks >= 0 && ++afterTicks > afterLen) {
            afterTicks = -1;
        }
        // 2.14.0 (bug sweep T24): the pale coat comes as the storm goes. It was there at once when the storm was over: the sight had opened
        // to all of it and fell to half in one tick. 1 - (what still blows)^2 keeps the sight opening up all the time
        float coat = !CompatConfig.stormAftermath() ? 0F : afterTicks >= 0 ? (float) Math.pow(1F - afterTicks / (float) afterLen, 1.4)
                : len > 0 && peak >= 0.5F ? 1F - (s / peak) * (s / peak) : 0F;
        after = coat > after ? Math.min(coat, after + 0.02F) : Math.max(coat, after - 0.02F);
        if (mc.m_91104_()) {
            return;
        }
        if (!squallWorld) {
            voices(mc, level, s);
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        int div = status == ParticleStatus.DECREASED ? 3 : 1;
        if (CompatConfig.stormVoices() && s > 0.2F) {
            if (SkyClient.is(level, SkyClient.GLACIO)) {
                iceGrains(mc, level, s, div);
            } else if (SkyClient.is(level, SkyClient.VENUS)) {
                acid(mc, level, s, div);
            } else if (SkyClient.is(level, SkyClient.URANUS) || SkyClient.is(level, SkyClient.NEPTUNE)) {
                diamonds(mc, level, s, div);
            }
        }
        if (after > 0.01F) {
            if (SkyClient.is(level, SkyClient.MARS)) {
                settle(mc, level, div);
            } else if (SkyClient.is(level, SkyClient.VENUS)) {
                rocksSteam(mc, level, div);
            }
        }
    }

    // ------------------------------------------------------------------ voices

    private static void voices(Minecraft mc, ClientLevel level, float s) {
        if (!CompatConfig.stormVoices()) {
            if (voice != null) {
                voice.end();
            }
            if (hiss != null) {
                hiss.end();
            }
            return;
        }
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        boolean open = level.m_45527_(BlockPos.m_274446_(cam).m_7494_());   // canSeeSky above the head: else muffled
        float muffle = open ? 1F : 0.45F;
        double t = level.m_46467_();
        float gust = (float) (0.5 + 0.5 * Math.sin(t / 37.0) * Math.sin(t / 91.0 + 1.3));
        if (SkyClient.is(level, SkyClient.MARS)) {
            // the howl: rises with the front, swells with the dust, gusts
            float v = (0.05F + 0.22F * front + 0.36F * s) * (0.85F + 0.3F * gust) * muffle;
            if (front > 0F || s > 0.01F) {
                voice = AirSounds.keep(voice, "weather.dust_storm.howl", SoundSource.WEATHER, 0.06F);
                voice.set(v, 0.55F + 0.22F * s + 0.08F * gust);
            } else if (voice != null) {
                voice.end();
            }
            return;
        }
        float[] w = FRONT_WIND.get(level.m_46472_().m_135782_());
        if (w != null && front > 0F) {
            voice = AirSounds.keep(voice, "weather.front.wind", SoundSource.WEATHER, 0.05F);
            voice.set(w[1] * front * (0.8F + 0.4F * gust) * muffle, w[0] + 0.15F * front);
        } else if (voice != null) {
            voice.end();
        }
        if (SkyClient.is(level, SkyClient.GLACIO) && s > 0.05F) {
            // ice grains hissing over the snow: a rain file high and thin
            hiss = AirSounds.keep(hiss, "weather.ice_storm.hiss", SoundSource.WEATHER, 0.05F);
            hiss.set((0.05F + 0.20F * s) * muffle, 1.75F + 0.15F * gust);
        } else if (hiss != null) {
            hiss.end();
        }
    }

    // ------------------------------------------------------------------ what lands

    /** Glacio: ice grains streaming sideways a little above the snow, on the storm's wind. */
    private static void iceGrains(Minecraft mc, ClientLevel level, float s, int div) {
        int n = Math.round(12F * s) / div;
        if (n <= 0) {
            return;
        }
        RandomSource r = level.f_46441_;
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        double wind = SkyClient.windAngle(level);
        double wx = Math.cos(wind);
        double wz = Math.sin(wind);
        double speed = 0.35 + 0.25 * s;
        for (int k = 0; k < n; k++) {
            double x = cam.f_82479_ - wx * 10.0 + (r.m_188500_() - 0.5) * 28.0;
            double z = cam.f_82481_ - wz * 10.0 + (r.m_188500_() - 0.5) * 28.0;
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, Mth.m_14107_(x), Mth.m_14107_(z));
            double y = top + 0.15 + r.m_188500_() * r.m_188500_() * 2.4;   // most of them low over the snow
            if (Math.abs(y - cam.f_82480_) > 12.0) {
                continue;   // the camera is under a roof, in a cave or high above: not here
            }
            double g = 0.8 + r.m_188500_() * 0.4;
            add(level, x, y, z, wx * speed * g, (r.m_188500_() - 0.5) * 0.02, wz * speed * g, AirStyles.ICE_GRAIN, AirParticle.KIND_MOTE);
            grains++;
        }
    }

    /** Venus: acid hisses and steams where it lands (open ground in the rain, near the player). */
    private static void acid(Minecraft mc, ClientLevel level, float s, int div) {
        RandomSource r = level.f_46441_;
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        int n = Math.max(1, Math.round(6F * s) / div);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos hissAt = null;
        for (int k = 0; k < n; k++) {
            int x = Mth.m_14107_(cam.f_82479_) + r.m_188503_(25) - 12;
            int z = Mth.m_14107_(cam.f_82481_) + r.m_188503_(25) - 12;
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(top - cam.f_82480_) > 12.0) {
                continue;
            }
            pos.m_122178_(x, top, z);
            if (level.m_204166_(pos).m_203334_().m_264600_(pos) != Biome.Precipitation.RAIN) {
                continue;   // only where it rains
            }
            add(level, x + r.m_188500_(), top + 0.05, z + r.m_188500_(), (r.m_188500_() - 0.5) * 0.01, 0.02 + r.m_188500_() * 0.02,
                    (r.m_188500_() - 0.5) * 0.01, AirStyles.ACID_STEAM, AirParticle.KIND_MOTE);
            steams++;
            hissAt = pos.m_7949_();
        }
        if (hissAt != null && r.m_188501_() < 0.12F * s) {
            AirSounds.at("weather.acid.hiss", SoundSource.WEATHER, 0.10F + 0.10F * r.m_188501_(), 0.8F + r.m_188501_() * 0.5F,
                    hissAt.m_123341_() + 0.5, hissAt.m_123342_() + 0.2, hissAt.m_123343_() + 0.5, 0);
        }
    }

    /** Uranus, Neptune: diamond rain rings on the decks and glints where it lands. */
    private static void diamonds(Minecraft mc, ClientLevel level, float s, int div) {
        RandomSource r = level.f_46441_;
        if (r.m_188501_() > 0.3F * s) {
            return;
        }
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        int x = Mth.m_14107_(cam.f_82479_) + r.m_188503_(25) - 12;
        int z = Mth.m_14107_(cam.f_82481_) + r.m_188503_(25) - 12;
        int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (top <= level.m_141937_() || Math.abs(top - cam.f_82480_) > 14.0) {
            return;
        }
        double px = x + 0.2 + r.m_188500_() * 0.6;
        double pz = z + 0.2 + r.m_188500_() * 0.6;
        AirSounds.at("weather.diamond_rain.ring", SoundSource.WEATHER, 0.14F + 0.14F * r.m_188501_(), 1.2F + r.m_188501_() * 0.7F, px, top + 0.1,
                pz, 0);
        rings++;
        int sparks = Math.max(1, 3 / div);
        for (int k = 0; k < sparks; k++) {
            add(level, px, top + 0.05, pz, (r.m_188500_() - 0.5) * 0.06, 0.08 + r.m_188500_() * 0.06, (r.m_188500_() - 0.5) * 0.06,
                    AirStyles.DIAMOND_GLINT, AirParticle.KIND_GLINT);
        }
    }

    // ------------------------------------------------------------------ the aftermath

    /** Mars: pale dust settling out of the air after the storm, in the open around the player. */
    private static void settle(Minecraft mc, ClientLevel level, int div) {
        int n = Math.round(10F * after) / div;
        RandomSource r = level.f_46441_;
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        for (int k = 0; k < n; k++) {
            double x = cam.f_82479_ + (r.m_188500_() - 0.5) * 40.0;
            double z = cam.f_82481_ + (r.m_188500_() - 0.5) * 40.0;
            double y = cam.f_82480_ + 1.0 + r.m_188500_() * 14.0;
            if (level.m_6924_(Heightmap.Types.MOTION_BLOCKING, Mth.m_14107_(x), Mth.m_14107_(z)) > y) {
                continue;   // under a roof or in the ground
            }
            add(level, x, y, z, 0.0, 0.0, 0.0, AirStyles.SETTLING_DUST, AirParticle.KIND_MOTE);
            settles++;
        }
    }

    /** Venus: the rocks steam after the acid storm (open ground near the player). */
    private static void rocksSteam(Minecraft mc, ClientLevel level, int div) {
        int n = Math.round(4F * after) / div;
        RandomSource r = level.f_46441_;
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int k = 0; k < n; k++) {
            int x = Mth.m_14107_(cam.f_82479_) + r.m_188503_(33) - 16;
            int z = Mth.m_14107_(cam.f_82481_) + r.m_188503_(33) - 16;
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(top - cam.f_82480_) > 14.0) {
                continue;
            }
            pos.m_122178_(x, top - 1, z);
            BlockState ground = level.m_8055_(pos);
            if (ground.m_60795_() || !level.m_6425_(pos).m_76178_() || !level.m_6425_(pos.m_7494_()).m_76178_()) {
                continue;   // rock only: not into a pool of acid or water
            }
            add(level, x + r.m_188500_(), top + 0.02, z + r.m_188500_(), (r.m_188500_() - 0.5) * 0.008, 0.012 + r.m_188500_() * 0.016,
                    (r.m_188500_() - 0.5) * 0.008, AirStyles.ACID_STEAM, AirParticle.KIND_MOTE);
            steams++;
        }
    }

    private static void add(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, AirParticle.Style style, int kind) {
        AirParticle p = AirParticle.make(level, x, y, z, dx, dy, dz, style, kind);
        if (p != null) {
            Minecraft.m_91087_().f_91061_.m_107344_(p);   // particleEngine.add: within 24 blocks anyway
        }
    }

    // ------------------------------------------------------------------ fog

    /** The share of the sight our hazes leave: the front's haze, a precipitation storm's haze, Mars' pale coat, the basin. */
    private static float fogK() {
        return (1F - 0.45F * haze) * (1F - stormHaze) * (1F - 0.5F * (world != null && SkyClient.is(world, SkyClient.MARS) ? after : 0F))
                * (1F - 0.62F * basin);
    }

    /** Fog end for a far plane: the front's haze, a precipitation storm's haze, Mars' pale coat after a storm, the basin. */
    private static float fogEnd(float far) {
        return Math.max(24F, far * fogK());
    }

    /**
     * 2.6.18 fog_cost: the hazes' terrain fog {start, end, w} on Distant Horizons' path (DH draws the far terrain, no shader
     * pack), or null off it. Without DH the hazes end at k x the render distance, the render distance standing in for the
     * clear air's sight; DH's own far fog is that clear sight there. So the haze is taken as what it is, a thickening of
     * the air: d = 1 / k - 1 times the clear air's extinction per render distance is added to the extinction of DH's clear
     * sight, sight = 1 / (1 / DH's own end + d / render distance): DH's own far fog while the haze is faint, about the
     * no-DH sight when it is thick (a front's full haze: 278 blocks against 141 without DH, where the render distance caps
     * the clear air; the basin's: 147 against 97); then the shared ramp (PlanetWeatherRenderer.dhRamp).
     */
    private static float[] dhRamp(float farPlane) {
        if (!PlanetWeatherRenderer.dhPath(farPlane)) {
            return null;
        }
        float d = 1F / Math.max(1.0E-3F, fogK()) - 1F;
        float clear = Math.max(farPlane + 1F, PlanetWeatherRenderer.dhOwnEnd());
        float sight = Math.max(24F, 1F / (1F / clear + d / farPlane));
        return PlanetWeatherRenderer.dhRamp(sight, 0.1F, farPlane);
    }

    /** The render distance in blocks (Forge's fog event may come with a far plane the storm has pulled in already). */
    private static float renderDistance() {
        return Math.max(32F, Minecraft.m_91087_().f_91063_.m_109152_());   // gameRenderer.getRenderDistance()
    }

    private static boolean active() {
        return world != null && (haze > 0.001F || stormHaze > 0.001F || after > 0.001F || basin > 0.001F);
    }

    /**
     * 2.6.18 (the Mars lane's MA6, the great basin 3-5 km across with its floor at y -80 to -68): a deeper, bluer dust
     * haze on the basin floor, fading at the rim. The lane's key `mars/s7_ma6_haze` is a worldgen density function, which a
     * client cannot evaluate (worldgen registries are not sent to it), so the same shape is read from what the client has:
     * the camera under the open sky with the ground there and round it (4 columns 48 blocks out) deep, full at y -62 and
     * below, nothing from y -30 up (the floor is the only open ground that low on Mars; a Hollows shaft, open to the sky
     * but narrow, keeps high ground round it and gets none). Switch: mars_basin_haze.
     */
    private static float basinTarget(ClientLevel level, Vec3 cam) {
        if (!CompatConfig.marsBasinHaze() || !SkyClient.is(level, SkyClient.MARS)) {
            return 0F;
        }
        int x = Mth.m_14107_(cam.f_82479_);
        int z = Mth.m_14107_(cam.f_82481_);
        if (!level.m_45527_(BlockPos.m_274561_(cam.f_82479_, cam.f_82480_, cam.f_82481_))) {
            return 0F;   // under a roof or in the Hollows
        }
        int high = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
        int[][] round = {{48, 0}, {-48, 0}, {0, 48}, {0, -48}};
        for (int[] o : round) {
            if (SkyClient.loaded(level, x + o[0], z + o[1])) {
                high = Math.max(high, level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x + o[0], z + o[1]));
            }
        }
        return smooth(-30F, -62F, high);
    }

    /** ViewportEvent.RenderFog, LOWEST (after the dust storm's own fog). */
    static void fog(ViewportEvent.RenderFog event) {
        if (!active() || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float[] dh = dhRamp(renderDistance());
        if (dh != null) {
            // fog_cost: on DH's path the shared ramp (the mixin's hook below hands it to DH)
            if (dh[1] < event.getFarPlaneDistance()) {
                event.setFarPlaneDistance(dh[1]);
                event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), dh[0]));
                event.setCanceled(true);
            }
            return;
        }
        float far = fogEnd(event.getFarPlaneDistance());
        if (far < event.getFarPlaneDistance()) {
            float near = PlanetWeatherRenderer.nearOf(far, far * 0.1F, event.getFarPlaneDistance());
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), near));
            event.setCanceled(true);
        }
    }

    /** DustFogMixin, after Distant Horizons' own hook: the same fog again (it moves the terrain fog far away). */
    public static void reapplyFog(FogRenderer.FogMode mode, float farPlane) {
        if (!active() || mode != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float[] dh = dhRamp(farPlane);
        if (dh != null) {
            PlanetWeatherRenderer.followDh(dh[0], dh[1], dh[2], PlanetWeatherRenderer.FOLLOW_HAZE);
            return;
        }
        float far = fogEnd(farPlane);
        if (com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd() > far) {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(far);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(Math.min(com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart(),
                    PlanetWeatherRenderer.nearOf(far, far * 0.1F, farPlane)));
        }
    }

    /** ViewportEvent.ComputeFogColor, LOW (after the dust storm's tint): the haze's colour, the pale coat. */
    static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (!active()) {
            return;
        }
        float[] c = colour(world);
        if (c == null) {
            return;
        }
        float a = Math.max(0.5F * haze, 0.75F * stormHaze);
        if (a > 0.001F) {
            event.setRed(Mth.m_14179_(a, event.getRed(), c[0]));
            event.setGreen(Mth.m_14179_(a, event.getGreen(), c[1]));
            event.setBlue(Mth.m_14179_(a, event.getBlue(), c[2]));
        }
        if (after > 0.001F && SkyClient.is(world, SkyClient.MARS)) {
            float p = 0.3F * after;
            event.setRed(Mth.m_14179_(p, event.getRed(), PALE_DUST[0]));
            event.setGreen(Mth.m_14179_(p, event.getGreen(), PALE_DUST[1]));
            event.setBlue(Mth.m_14179_(p, event.getBlue(), PALE_DUST[2]));
        }
        if (basin > 0.001F) {
            float p = 0.55F * basin;   // MA6: the basin's deep haze, bluer than the plains' dust
            event.setRed(Mth.m_14179_(p, event.getRed(), BASIN_HAZE[0]));
            event.setGreen(Mth.m_14179_(p, event.getGreen(), BASIN_HAZE[1]));
            event.setBlue(Mth.m_14179_(p, event.getBlue(), BASIN_HAZE[2]));
        }
    }

    // ------------------------------------------------------------------ the wall of haze (AFTER_PARTICLES)

    /** The wall of dust (tools/make_dust_texture.py), bound on its own: linear-filtered and repeating. */
    private static final ResourceLocation WALL = new ResourceLocation("bons_space_program", "textures/environment/air_wall.png");
    /** Round 9: the front layer's variant: air_wall above its row FRONT_SOLID, solid below it (it carries the rear's share). */
    private static final ResourceLocation WALL_FRONT = new ResourceLocation("bons_space_program", "textures/environment/air_wall_front.png");
    /** The front texture's first solid row as a share of its height (make_dust_texture.FRONT_SOLID_ROW 120 / 320). */
    static final float FRONT_SOLID = 0.375F;
    /** The rear layer's alpha (x fo). */
    private static final float REAR_ALPHA = 0.85F;
    /** The solid body's mean texel alpha in air_wall (rows 120 to 290 of 320), and what the rear covered behind it. */
    private static final float FRONT_BODY = 0.87F;
    private static final float REAR_COVER = REAR_ALPHA * 0.87F;

    /**
     * 2.6.18 photo review (session C6, the owner's pack): the wall was three flat bands of the ramp per 24-block segment
     * with 20 soft discs on the crest, and read as "a wall of large flat faces": hard polygon edges at the bands' bounds
     * and along each quad's diagonal (a ramp on a quad whose two ends differ in height is interpolated differently in its
     * two triangles), one flat tone per face, the discs as dark bubbles over the crest, and one plane that cut sharply
     * through terrain standing in it (Jupiter's pillars). Now it is two layers of a textured wall of dust (air_wall: a
     * cauliflower crest, billows shaded as soft folds, a dense dark base fading into the ground): the wall itself, and
     * behind it a taller, lighter one whose crest shows over the first; each drifts slowly along the front (opposite ways)
     * and breathes in height, so the crest boils. Each segment is a parallelogram (the same height at both ends), so no
     * diagonal shows; the texture runs on across segments, so no seam. Cost: one draw, 2 x 64 quads. (It was to end past
     * the render distance, in the fog; without a pack the fog has another colour than the sky there, and the owner's pack has
     * none with Distant Horizons: 2.14.0, bug sweep T23, reaches further and thins out.)
     *
     * <p>Round 9 (the client gate's frame times under the owner's pack: +0.81 ms with the wall mid-way, +2.19 ms close, the
     * one place where 2.6.18 made a frame slower): the pack's particle program does its full lighting, fog and five
     * targets for every fragment the wall rasterizes, and most of the rear layer lay behind the front's solid body, where
     * it added about a tenth of the colour at half the cost. The rear is now drawn only above the ray through the front's
     * row FRONT_SOLID (rearBand), and the front takes air_wall_front, which is air_wall above that row and below it as
     * solid as the pair was; the crest, the rear's taller crest over it and everything the wall shows stay where they
     * were. Two draws (rear band, front), at most 64 + 128 quads; without air_wall_front, and in frames where the rear's
     * top sinks below the front's solid row (the front's last seconds), the pair is drawn whole as before.
     */
    static void draw(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (level == null || !CompatConfig.stormFronts() || SkyClient.pluto(level)) {
            return;
        }
        float pt = event.getPartialTick();
        float f = SkyClient.front(level, pt);
        if (f <= 0.002F) {
            return;
        }
        float[] c = colour(level);
        if (c == null) {
            return;
        }
        if (AirEffects.shaderPackInUse()) {
            draw(event, level, pt, f, c);
            return;
        }
        // 2.14.0 (bug sweep T24): the wall in a fog that begins close by, as the storm's haze after it. In Minecraft's own, the last
        // tenth of the sight, it was all fog further out, and what came nearer stood in the middle of that as a dark box
        float start = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
        com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(Math.min(start, 0.1F * com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd()));
        try {
            draw(event, level, pt, f, c);
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(start);
        }
    }

    private static void draw(RenderLevelStageEvent event, ClientLevel level, float pt, float f, float[] c) {
        Vec3 cam = event.getCamera().m_90583_();
        float ux;
        float uz;
        float yaw = SkyClient.frontYaw(level);
        if (Float.isNaN(yaw)) {
            double from = SkyClient.windAngle(level) + Math.PI;   // the front comes from upwind
            ux = (float) Math.cos(from);
            uz = (float) Math.sin(from);
        } else {
            // set by /spaceprogram weather <dim> front <progress> <yaw>: where a camera at that yaw looks (Minecraft yaw)
            ux = (float) -Math.sin(Math.toRadians(yaw));
            uz = (float) Math.cos(Math.toRadians(yaw));
        }
        float px = -uz;
        float pz = ux;
        boolean textured = FarQuads.hasTexture(WALL);
        // worlds with a ground follow it; the giants' decks (squalls, diamond rain) keep the camera's level across the gaps
        boolean follow = SkyClient.is(level, SkyClient.MARS) || SkyClient.is(level, SkyClient.VENUS) || SkyClient.is(level, SkyClient.GLACIO);
        // 2.6.18 photo review (session C8): on the giants a flat layer crossing a deck pillar cut it with a straight line
        // (Jupiter, the near pillar 60 blocks out). Their wall now stops 48 blocks out (at 0.85 it stands 89 out, behind the
        // near pillars), is a lighter veil (x 0.75: a cut through a pillar further out is softer, and the giant's haze
        // softens it more), and gives way to the squall's own fog over the last fifth. Not further: past about 120 blocks
        // Jupiter's haze hides the wall altogether (session H)
        float dist = Mth.m_14179_(f, 320F, textured && !follow ? 48F : 16F);
        // textured: 2.14.0 (bug sweep T23): 80 degrees to both sides, or as far as anything is drawn (four render distances),
        // and thinning out to both ends (ends): 1.25 render distances, as before, ended upright in the middle of the view
        float far = FarQuads.farDistance();
        float halfLen = textured ? Math.min(3.6F * far, Math.max(Math.max(300F, 1.25F * far), 5.7F * dist)) : 220F + 80F * f;
        float height = 50F + 80F * f;
        int ground = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, Mth.m_14107_(cam.f_82479_), Mth.m_14107_(cam.f_82481_));
        float base = (float) (Math.min(ground, cam.f_82480_) - cam.f_82480_);
        // fades in out of the far fog; textured, out again over the last 6 % (the storm's own fog has closed in by then; on
        // the giants over the last fifth)
        float fo = smooth(0F, 0.15F, f) * (textured ? (follow ? 1F - smooth(0.94F, 1F, f) : 0.75F * (1F - smooth(0.8F, 1F, f))) : 1F);
        if (fo <= 0.002F) {
            return;
        }
        double t = level.m_46467_() + pt;
        // 2.6.18 photo review (session B, the owner's pack): the wall stands on the ground under it, so its foot fades in from
        // nothing at the surface instead of cutting a line across a sea
        int segs = textured ? 64 : 24;
        float[] side = new float[segs + 1];   // how far along the wall each segment ends: close together where it is nearest
        for (int i = 0; i <= segs; i++) {
            float u = 2F * i / segs - 1F;
            side[i] = halfLen * u * (textured ? 0.25F + 0.75F * u * u : 1F);
        }
        // 2.14.0 (T23): the lie of the land there, not each peak, pit and building on the line (ground)
        float[] foot = new float[segs + 1];
        if (follow) {
            ground(level, cam, foot, side, ux * dist, uz * dist, px, pz, dist);
        } else {
            java.util.Arrays.fill(foot, base);
        }
        if (textured) {
            float h = height;
            if (follow) {
                for (int i = 0; i <= segs; i++) {
                    foot[i] -= 2F;   // a little under the surface: the texture's own foot fades in from nothing
                }
            } else {
                // the giants: from well under the deck's level, so the gaps between the decks show the wall too
                for (int i = 0; i <= segs; i++) {
                    foot[i] = base - 0.3F * height;
                }
                h = height * 1.3F;
            }
            float breathe = 1F + 0.04F * (float) Math.sin(t * 0.0031);
            float breatheRear = 1F + 0.05F * (float) Math.sin(t * 0.0023 + 1.7);
            float hf = h * breathe;
            float dr = dist + 16F + 0.12F * h;
            float hr = h * 1.2F * breatheRear;
            double rearOffset = 0.37 - (t * 0.000045) % 1.0;
            double frontOffset = (t * 0.00007) % 1.0;
            // round 9: the rear only above the front's solid body, the front in its solid variant (both textures needed;
            // without air_wall_front, or where the rear's top sinks below the front's solid row, the pair is drawn whole)
            float[] band = FarQuads.hasTexture(WALL_FRONT) ? rearBand(foot, segs, dist, hf, dr, hr) : null;
            float[] rear = new float[segs + 1];   // the rear's segments end behind the front's, seen from here
            for (int i = 0; i <= segs; i++) {
                rear[i] = side[i] * dr / dist;
            }
            if (!FarQuads.beginTexture(event.getPoseStack(), WALL)) {
                return;
            }
            // the rear wall first (further, taller, lighter; drifting the other way), then the wall itself
            if (band != null) {
                rearSlices(foot, rear, ux, uz, px, pz, dr, hr, band, 4.6F, rearOffset, c, 1.0F, REAR_ALPHA * fo);
                FarQuads.end();
                if (FarQuads.beginTexture(event.getPoseStack(), WALL_FRONT)) {
                    front(foot, side, ux, uz, px, pz, dist, hf, 4F, frontOffset, c, 0.95F, fo);
                    FarQuads.end();
                }
            } else {
                layer(WALL, foot, rear, ux, uz, px, pz, dr, hr, 4.6F, rearOffset, c, 1.0F, REAR_ALPHA * fo);
                layer(WALL, foot, side, ux, uz, px, pz, dist, hf, 4F, frontOffset, c, 0.95F, fo);
                FarQuads.end();
            }
            frontFrames++;
            return;
        }
        bands(event, foot, segs, halfLen, ux, uz, px, pz, dist, height, base, c, fo, t);
    }

    /** The ground round the camera in blocks (the mean of what is loaded), for the parts of the wall that stand where nothing is. */
    private static float land = Float.NaN;

    private static float land(ClientLevel level, Vec3 cam) {
        float far = FarQuads.farDistance();
        double sum = 0;
        int n = 0;
        for (int i = 0; i < 24; i++) {
            double r = far * (0.3 + 0.275 * (i / 8));
            int x = Mth.m_14107_(cam.f_82479_ + r * Math.cos(i * Math.PI / 4));
            int z = Mth.m_14107_(cam.f_82481_ + r * Math.sin(i * Math.PI / 4));
            if (SkyClient.loaded(level, x, z)) {
                sum += level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
                n++;
            }
        }
        float now = n > 0 ? (float) (sum / n)
                : level.m_6924_(Heightmap.Types.MOTION_BLOCKING, Mth.m_14107_(cam.f_82479_), Mth.m_14107_(cam.f_82481_));
        land = Float.isNaN(land) || Math.abs(now - land) > 48F ? now : land + 0.03F * (now - land);   // chunks come and go: no jumps
        return land;
    }

    /**
     * 2.14.0 (bug sweep T23): where the wall's foot stands, relative to the camera. Until now it was the surface at each
     * segment end, with its neighbours: the wall climbed over a tower in its way with a gap below it, bent into a pit and
     * stood as spikes on mountains. Now it is the mean of the ground over the same part of the view everywhere (31 degrees to
     * both sides), less the mean difference from it: level ground and the sea as they are, over hills a little low (what
     * stands higher shows in front of the dust, and a foot too low is hidden in the ground, one too high hangs in the air).
     */
    private static void ground(ClientLevel level, Vec3 cam, float[] foot, float[] side, float wx, float wz, float px, float pz, float dist) {
        int n = side.length;
        float around = (float) (land(level, cam) - cam.f_82480_);
        float[] at = new float[n];
        float[] wide = new float[n];
        for (int i = 0; i < n; i++) {
            int gx = Mth.m_14107_(cam.f_82479_ + wx + px * side[i]);
            int gz = Mth.m_14107_(cam.f_82481_ + wz + pz * side[i]);
            at[i] = SkyClient.loaded(level, gx, gz) ? (float) (level.m_6924_(Heightmap.Types.MOTION_BLOCKING, gx, gz) - cam.f_82480_) : around;
            wide[i] = 0.5F * (side[Math.min(n - 1, i + 1)] - side[Math.max(0, i - 1)]);
        }
        for (int i = 0; i < n; i++) {
            float reach = 0.6F * (float) Math.sqrt(dist * dist + side[i] * side[i]);
            float all = 0F;
            float mean = 0F;
            for (int j = 0; j < n; j++) {
                float k = Math.max(0F, 1F - Math.abs(side[j] - side[i]) / reach) * wide[j];
                all += k;
                mean += k * at[j];
            }
            float rest = Math.max(0F, reach - all);     // past the wall's ends
            mean = (mean + rest * around) / (all + rest);
            float off = rest * Math.abs(around - mean);
            for (int j = 0; j < n; j++) {
                off += Math.max(0F, 1F - Math.abs(side[j] - side[i]) / reach) * wide[j] * Math.abs(at[j] - mean);
            }
            foot[i] = mean - off / (all + rest);
        }
    }

    /**
     * One layer of the textured wall at distance d: a quad per segment, a parallelogram standing h tall over the foot
     * line, the texture repeating every repeat x h blocks along the front (its 1280 x 320 texels stay square at 4) and
     * shifted by offset (in repeats); colour = the storm's colour x k, one alpha. fog_cost: each quad starts at its first
     * row that holds any alpha (emptyTop of `tex`, the texture the batch draws with).
     */
    private static void layer(ResourceLocation tex, float[] foot, float[] side, float ux, float uz, float px, float pz, float d, float h, float repeat,
                              double offset, float[] c, float k, float a) {
        float len = repeat * h;
        float r = Math.min(1F, c[0] * k);
        float g = Math.min(1F, c[1] * k);
        float b = Math.min(1F, c[2] * k);
        for (int i = 0; i + 1 < side.length; i++) {
            float s0 = side[i];
            float s1 = side[i + 1];
            float ua = (float) (s0 / len + offset);
            float ub = (float) (s1 / len + offset);
            float vt = emptyTop(tex, ua, ub);
            FarQuads.wallPart(ux * d + px * s0, foot[i], uz * d + pz * s0, ux * d + px * s1, foot[i + 1], uz * d + pz * s1, h * (1F - vt), ua, ub,
                    vt, 1F, r, g, b, a * ends(i, side.length - 1), FarQuads.SKY_LIGHT);
        }
    }

    /**
     * 2.14.0 (T23): how much of a segment's alpha is there: all of it in the middle, less and less over the last third of the
     * segments to each end. One number per segment: the owner's pack flat-shades particle vertex colours, and a dozen small
     * steps on what is low over the horizon do not show.
     */
    private static float ends(int i, int segs) {
        return 1F - smooth(0.65F, 1F, Math.abs((2F * i + 1F) / segs - 1F));
    }

    /**
     * Round 9 (the client gate measured the wall at +0.81 ms mid and +2.19 ms close under the owner's pack, whose particle
     * program lights, fogs and writes five targets for every wall fragment, transparent or hidden behind the front or not):
     * the rear layer only where the front does not hide it. Per segment a slice of the rear's quad from its top down to the
     * ray through the front's row FRONT_SOLID (the camera is at the origin, so a ray through the front at lateral s and
     * height y meets the rear at s x dr / df and y x dr / df); the slice is as deep as the deepest point of the segment
     * needs, at its ends, so it never stops short of the
     * front's solid body. Cut, not squeezed: the texture keeps its rows (v 0 at the top to band / hr at the slice's foot),
     * so the rear's crest and the parts of it that show through the front's crest are exactly where they were.
     * 2.14.0 (T23): both layers' segments end on the same rays, and in between both are straight.
     *
     * <p>Returns each segment's slice depth, or null where the rear's top sinks below the ray through the front's solid
     * row anywhere (on flat ground over the front's last 6 %, from about progress 0.945, when the wall is within 32 blocks;
     * earlier where the wall stands well above the camera): there the front's body would have empty air behind it, not the
     * rear, so the caller draws the pair whole for that frame.
     */
    private static float[] rearBand(float[] foot, int segs, float df, float hf, float dr, float hr) {
        float scale = dr / df;
        float solid = (1F - FRONT_SOLID) * hf;     // the front's row FRONT_SOLID stands this high over its foot
        float[] band = new float[segs];
        float e0 = foot[0] + hr - scale * (foot[0] + solid);
        for (int i = 0; i < segs; i++) {
            float e1 = foot[i + 1] + hr - scale * (foot[i + 1] + solid);
            if (Math.min(e0, e1) <= 0F) {
                return null;
            }
            band[i] = Math.min(hr, Math.max(e0, e1));
            e0 = e1;
        }
        return band;
    }

    /** The rear layer's slices (rearBand's depths): its top rows (from the first that holds any alpha) down to each depth. */
    private static void rearSlices(float[] foot, float[] side, float ux, float uz, float px, float pz, float dr, float hr, float[] band, float repeat,
                                   double offset, float[] c, float k, float a) {
        float len = repeat * hr;
        float r = Math.min(1F, c[0] * k);
        float g = Math.min(1F, c[1] * k);
        float b = Math.min(1F, c[2] * k);
        for (int i = 0; i < band.length; i++) {
            float s0 = side[i];
            float s1 = side[i + 1];
            float ua = (float) (s0 / len + offset);
            float ub = (float) (s1 / len + offset);
            float vt = emptyTop(WALL, ua, ub);
            float shown = band[i] - vt * hr;
            if (shown <= 0F) {
                continue;
            }
            FarQuads.wallPart(ux * dr + px * s0, foot[i] + hr - band[i], uz * dr + pz * s0, ux * dr + px * s1, foot[i + 1] + hr - band[i],
                    uz * dr + pz * s1, shown, ua, ub, vt, band[i] / hr, r, g, b, a * ends(i, band.length), FarQuads.SKY_LIGHT);
        }
    }

    // ------------------------------------------------------------------ fog_cost (11-28): the crest's empty top rows
    //
    // Under the owner's pack every fragment a wall quad rasterizes runs the pack's full particle program, the transparent
    // ones too, and the top of each quad holds the air above the crest's billows: the first rows with any alpha lie 2 to
    // 102 texels down (of 320; 34 on average). Each segment's quad now starts at the first row that holds any alpha over its
    // own texture columns (one column of the linear filter on each side, one row above), so nothing drawn changes and about
    // 6 % of each quad's height (work/fc_trim.py: 6.1 % for a front quad at mid distance, 6.8 % for a rear one) is no
    // longer rasterized. The texture's alpha is read once from the resource (what a resource pack puts there too).

    private record Crest(int w, int h, short[] first) {
    }

    private static final Map<ResourceLocation, Crest> CRESTS = new java.util.HashMap<>();
    private static final Crest NO_CREST = new Crest(0, 0, new short[0]);

    /** Per column of the texture: the first row (from the top) holding any alpha; NO_CREST when it cannot be read. */
    private static Crest crest(ResourceLocation tex) {
        return CRESTS.computeIfAbsent(tex, t -> {
            try {
                java.util.Optional<net.minecraft.server.packs.resources.Resource> res = Minecraft.m_91087_().m_91098_().m_213713_(t);
                if (res.isEmpty()) {
                    return NO_CREST;
                }
                try (java.io.InputStream in = res.get().m_215507_();                                         // open()
                     com.mojang.blaze3d.platform.NativeImage img = com.mojang.blaze3d.platform.NativeImage.m_85058_(in)) {   // read
                    int w = img.m_84982_();   // getWidth
                    int h = img.m_85084_();   // getHeight
                    short[] first = new short[w];
                    for (int x = 0; x < w; x++) {
                        int y = 0;
                        while (y < h && (img.m_84985_(x, y) >>> 24) == 0) {   // getPixelRGBA: alpha in the top byte
                            y++;
                        }
                        first[x] = (short) y;
                    }
                    return new Crest(w, h, first);
                }
            } catch (Exception | LinkageError e) {
                return NO_CREST;
            }
        });
    }

    /**
     * The share of a wall quad's height, from its top, that draws nothing over the texture columns ua..ub (in repeats):
     * the first row with any alpha over those columns and one more column on each side, less one row (the linear filter
     * reaches half a texel up). 0 when the texture's alpha is not known.
     */
    private static float emptyTop(ResourceLocation tex, double ua, double ub) {
        Crest c = crest(tex);
        if (c.w() <= 0 || c.h() <= 0) {
            return 0F;
        }
        long x0 = (long) Math.floor(Math.min(ua, ub) * c.w()) - 1L;
        long x1 = (long) Math.ceil(Math.max(ua, ub) * c.w()) + 1L;
        int m = c.h();
        if (x1 - x0 + 1L >= c.w()) {
            for (short f : c.first()) {
                m = Math.min(m, f);
            }
        } else {
            for (long x = x0; x <= x1; x++) {
                m = Math.min(m, c.first()[(int) Math.floorMod(x, (long) c.w())]);
            }
        }
        return Math.max(0, m - 1) / (float) c.h();
    }

    /**
     * Round 9: the front layer in air_wall_front, solid below its row FRONT_SOLID where it now carries the rear's share.
     * At full strength one quad per segment, alpha a (= fo). While the wall fades (in from the far fog, and always on the
     * giants, whose wall stays a 0.75 veil; its fade-out mostly falls in rearBand's whole-pair frames) a texture cannot
     * follow the pair's coverage, which is not linear in fo, so each segment is two slices: the crest (rows 0 ..
     * FRONT_SOLID, the rear's band still behind it) at a, the solid body at bodyAlpha(a). 2.14.0 (T23): so is each segment
     * towards the ends, at its own share of fo.
     */
    private static void front(float[] foot, float[] side, float ux, float uz, float px, float pz, float d, float h, float repeat, double offset,
                              float[] c, float k, float fo) {
        float len = repeat * h;
        float r = Math.min(1F, c[0] * k);
        float g = Math.min(1F, c[1] * k);
        float b = Math.min(1F, c[2] * k);
        float hb = (1F - FRONT_SOLID) * h;     // the solid body's height over the foot
        for (int i = 0; i + 1 < side.length; i++) {
            float a = fo * ends(i, side.length - 1);
            float body = bodyAlpha(a);
            float s0 = side[i];
            float s1 = side[i + 1];
            float x0 = ux * d + px * s0;
            float z0 = uz * d + pz * s0;
            float x1 = ux * d + px * s1;
            float z1 = uz * d + pz * s1;
            float ua = (float) (s0 / len + offset);
            float ub = (float) (s1 / len + offset);
            float vt = Math.min(FRONT_SOLID, emptyTop(WALL_FRONT, ua, ub));   // fog_cost: from the first row with any alpha
            if (Math.abs(body - a) < 0.002F) {
                FarQuads.wallPart(x0, foot[i], z0, x1, foot[i + 1], z1, (1F - vt) * h, ua, ub, vt, 1F, r, g, b, a, FarQuads.SKY_LIGHT);
                continue;
            }
            if (vt < FRONT_SOLID) {
                FarQuads.wallPart(x0, foot[i] + hb, z0, x1, foot[i + 1] + hb, z1, (FRONT_SOLID - vt) * h, ua, ub, vt, FRONT_SOLID, r, g, b, a,
                        FarQuads.SKY_LIGHT);
            }
            FarQuads.wallPart(x0, foot[i], z0, x1, foot[i + 1], z1, hb, ua, ub, FRONT_SOLID, 1F, r, g, b, body, FarQuads.SKY_LIGHT);
        }
    }

    /**
     * The solid body's alpha at fade fo: what the old pair covered there (the front, texel alpha FRONT_BODY, at fo over the
     * rear's REAR_COVER at fo) over the solid texel's own alpha, 1 - (1 - FRONT_BODY)(1 - REAR_COVER); exactly fo at 0
     * and 1.
     */
    static float bodyAlpha(float fo) {
        float c1 = FRONT_BODY + REAR_COVER;
        float c2 = FRONT_BODY * REAR_COVER;
        return Math.max(0F, Math.min(1F, fo * (c1 - c2 * fo) / (c1 - c2)));
    }

    /**
     * The old wall (before the photo review of session C6), drawn only when the wall's texture is missing from the
     * resources: three ramp bands per segment and soft billows on an uneven crest, in the particle atlas.
     */
    private static void bands(RenderLevelStageEvent event, float[] foot, int segs, float halfLen, float ux, float uz, float px, float pz, float dist,
                              float height, float base, float[] c, float fo, double t) {
        float[] crest = new float[segs + 1];
        for (int i = 0; i <= segs; i++) {
            float lump = 0.86F + 0.14F * (float) (Math.sin(i * 1.93 + t * 0.0021) * Math.cos(i * 0.71 + 1.3 + t * 0.0013));
            crest[i] = Math.max(foot[i] + 40F, base + height * lump);
        }
        if (!FarQuads.begin(event.getPoseStack(), false)) {
            return;
        }
        // the body is denser and darker than the storm's haze; the billowing crest is lit, paler than the sky behind it
        float r = c[0] * 0.80F;
        float g = c[1] * 0.80F;
        float b = c[2] * 0.80F;
        for (int i = 0; i < segs; i++) {
            float s0 = -halfLen + 2F * halfLen * i / segs;
            float s1 = -halfLen + 2F * halfLen * (i + 1) / segs;
            float t0 = 1F - smooth(0.7F, 1F, Math.abs(s0) / halfLen);
            float t1 = 1F - smooth(0.7F, 1F, Math.abs(s1) / halfLen);
            // the band breathes a little along its length
            float w0 = 0.85F + 0.15F * (float) Math.sin(s0 * 0.03 + t * 0.004);
            float w1 = 0.85F + 0.15F * (float) Math.sin(s1 * 0.03 + t * 0.004);
            float x0 = ux * dist + px * s0;
            float z0 = uz * dist + pz * s0;
            float x1 = ux * dist + px * s1;
            float z1 = uz * dist + pz * s1;
            // alpha = fo x (end taper x breathing along the wall) x height profile: 0 at the surface, 0.82 at the top of the
            // foot band (18 blocks or a quarter of the wall), 0.55 at mid height, 0 at the crest. Both factors go to the ramp
            // (FarQuads.sheet), one colour per quad: the owner's pack flat-shades particle vertex colours
            float l0 = t0 * w0;
            float l1 = t1 * w1;
            float band0 = foot[i] + Math.min(18F, 0.25F * (crest[i] - foot[i]));
            float band1 = foot[i + 1] + Math.min(18F, 0.25F * (crest[i + 1] - foot[i + 1]));
            float mid0 = foot[i] + 0.55F * (crest[i] - foot[i]);
            float mid1 = foot[i + 1] + 0.55F * (crest[i + 1] - foot[i + 1]);
            FarQuads.sheet(x0, foot[i], z0, x1, foot[i + 1], z1, band0, band1, r, g, b, fo, l0, l1, 0F, 0.82F, FarQuads.SKY_LIGHT);
            FarQuads.sheet(x0, band0, z0, x1, band1, z1, mid0, mid1, r, g, b, fo, l0, l1, 0.82F, 0.55F, FarQuads.SKY_LIGHT);
            FarQuads.sheet(x0, mid0, z0, x1, mid1, z1, crest[i], crest[i + 1], r, g, b, fo, l0, l1, 0.55F, 0F, FarQuads.SKY_LIGHT);
        }
        // billows along the crest, a little in front of the wall: lit tops (FarQuads' 128 x 128 soft grain, so no pixels)
        float br = Math.min(1F, c[0] * 0.62F + 0.38F);
        float bg = Math.min(1F, c[1] * 0.62F + 0.38F);
        float bb = Math.min(1F, c[2] * 0.62F + 0.38F);
        int blobs = 20;
        for (int k = 0; k < blobs; k++) {
            float s = -halfLen + (k + 0.5F) * 2F * halfLen / blobs + (float) Math.sin(t * 0.01 + k * 2.3) * 8F;
            float taper = 1F - smooth(0.65F, 1F, Math.abs(s) / halfLen);
            float at = Math.max(0F, Math.min(segs, (s + halfLen) / (2F * halfLen) * segs));
            int ia = Math.min(segs - 1, (int) at);
            float y = Mth.m_14179_(at - ia, crest[ia], crest[ia + 1]);   // the crest's height there
            float bx = ux * (dist - 4F) + px * s;
            float bz = uz * (dist - 4F) + pz * s;
            float size = 10F + 8F * (float) (0.5 + 0.5 * Math.sin(k * 3.1)) + (height - 50F) / 10F;   // + 8 x progress, as before
            float by = y - size * 0.15F + 4F * (float) Math.sin(k * 1.7 + t * 0.004);
            FarQuads.upright(bx, by, bz, size, size * 0.7F, br, bg, bb, 0.30F * fo * taper, FarQuads.SKY_LIGHT);
        }
        FarQuads.end();
        frontFrames++;
    }

    private static float smooth(float edge0, float edge1, float v) {
        float x = Math.max(0F, Math.min(1F, (v - edge0) / (edge1 - edge0)));
        return x * x * (3F - 2F * x);
    }

    /** The after-storm factor (0..1), for other effects. */
    static float after() {
        return after;
    }

    /** The front's progress this tick (0..1). */
    static float front() {
        return front;
    }
}
