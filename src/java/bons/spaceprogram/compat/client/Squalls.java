package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.18 (space sweep 7 A18 b, lane air_big): squalls on Jupiter, Saturn and J-1407b (PlanetWeather kind squall, cycles
 * from planet_squall_cycles). The server times it and triples the world's gas_giant_lightning while it blows at half
 * strength or more (GasGiantSkies' existing rule); here, on the client:
 * <ul>
 *   <li>a dark front closes in from upwind over the last 70 s (StormFronts' wall in the planet's deep colour);</li>
 *   <li>the fog thickens to the deep colour (GasGiantFog: below the decks the fog end closes to 45 % and the deep share
 *       rises by up to 0.35; above the top deck the squall brings its own fog, 260 to 90 blocks), starting as the front
 *       arrives;</li>
 *   <li>the wind roars (a low wind loop that rises with the front and peaks with the squall) and grains of cloud stream
 *       past on the squall's wind (at most 10 a tick, a third at Decreased particles, none at Minimal);</li>
 *   <li>then it passes: the strength eases out as the server's squall ends.</li>
 * </ul>
 * No precipitation, nothing on the ground, nothing that hurts or pushes. Switch: squall_visuals.
 */
public final class Squalls {
    private static AirSounds.Loop roar;
    private static long ticks;
    private static long grains;

    private Squalls() {
    }

    static void reset() {
        GasGiantFog.squall(0F);
        if (roar != null) {
            roar.end();
        }
    }

    static String report() {
        return ticks == 0 ? "" : "squalls: " + ticks + " ticks, cloud grains " + grains;
    }

    private static float smooth(float e0, float e1, float v) {
        float x = Math.max(0F, Math.min(1F, (v - e0) / (e1 - e0)));
        return x * x * (3F - 2F * x);
    }

    static void tick(Minecraft mc, ClientLevel level) {
        boolean on = CompatConfig.squallVisuals() && SkyClient.squallWorld(level) && !SkyClient.pluto(level);
        float s = on ? SkyClient.squall() : 0F;
        float f = on ? SkyClient.front(level, 1F) : 0F;
        // the fog begins to close as the front arrives, then follows the squall
        GasGiantFog.squall(on ? Math.max(s, 0.5F * smooth(0.6F, 1F, f)) : 0F);
        if (!on || (s <= 0.01F && f <= 0F)) {
            if (roar != null) {
                roar.end();
            }
            return;
        }
        if (mc.m_91104_()) {
            return;
        }
        ticks++;
        double t = level.m_46467_();
        float gust = (float) (0.5 + 0.5 * Math.sin(t / 29.0) * Math.sin(t / 73.0 + 0.7));
        if (CompatConfig.stormVoices()) {
            roar = AirSounds.keep(roar, "weather.squall.roar", SoundSource.WEATHER, 0.05F);
            roar.set((0.06F + 0.18F * f + 0.34F * s) * (0.8F + 0.4F * gust), 0.5F + 0.12F * s + 0.06F * gust);
        } else if (roar != null) {
            roar.end();
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL || s < 0.1F) {
            return;
        }
        AirParticle.Style style = style(level.m_46472_().m_135782_());
        int n = Math.round(10F * s) / (status == ParticleStatus.DECREASED ? 3 : 1);
        RandomSource r = level.f_46441_;
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        double wind = SkyClient.windAngle(level);
        double wx = Math.cos(wind);
        double wz = Math.sin(wind);
        double speed = 0.3 + 0.35 * s;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int k = 0; k < n; k++) {
            double x = cam.f_82479_ - wx * 12.0 + (r.m_188500_() - 0.5) * 32.0;
            double y = cam.f_82480_ + (r.m_188500_() - 0.5) * 18.0;
            double z = cam.f_82481_ - wz * 12.0 + (r.m_188500_() - 0.5) * 32.0;
            pos.m_122169_(x, y, z);
            if (!level.m_8055_(pos).m_60795_()) {
                continue;   // only in open air (not inside a deck)
            }
            double g = 0.8 + r.m_188500_() * 0.4;
            AirParticle p = AirParticle.make(level, x, y, z, wx * speed * g, (r.m_188500_() - 0.5) * 0.03, wz * speed * g, style, AirParticle.KIND_MOTE);
            if (p != null) {
                mc.f_91061_.m_107344_(p);
                grains++;
            }
        }
    }

    private static AirParticle.Style style(ResourceLocation dim) {
        if (SkyClient.SATURN.equals(dim)) {
            return AirStyles.SQUALL_SATURN;
        }
        if (SkyClient.J1407B.equals(dim)) {
            return AirStyles.SQUALL_J1407B;
        }
        return AirStyles.SQUALL_JUPITER;
    }
}
