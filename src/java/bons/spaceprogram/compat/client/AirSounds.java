package bons.spaceprogram.compat.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.18 (space sweep 7 A17 / A18, lane air_big): the lane's sounds, all bons_space_program events made of vanilla files
 * (assets sounds.json, written by the lane's work/make_air_big_sounds.py): looping voices whose volume and pitch follow
 * the weather every tick ({@link Loop}), and one-shots, positional or not, optionally delayed. Pitch is clamped to 0.5..2
 * by the sound engine. Every sound plays in a vanilla category (Weather for storms, Ambient for wind and the ground), so
 * the player's sliders apply.
 */
final class AirSounds {
    static long loopsStarted;
    static long oneShots;

    private AirSounds() {
    }

    static ResourceLocation id(String event) {
        return new ResourceLocation("bons_space_program", event);
    }

    /**
     * A looping sound whose volume and pitch ease towards what its owner sets each tick; it starts silent and stops itself
     * once it was told to end (or its owner stopped asking for it) and has faded out. Non-positional unless placed.
     */
    static final class Loop extends AbstractTickableSoundInstance {
        private float wantVolume;
        private float wantPitch = 1F;
        private boolean ending;
        private int unasked;
        private int ticked;
        private int kept;
        /** "ticked" when the owner last asked for it. */
        private int seen;
        private final float ease;

        Loop(ResourceLocation event, SoundSource source, float ease) {
            super(SoundEvent.m_262824_(event), source, SoundInstance.m_235150_());
            this.ease = ease;
            f_119578_ = true;   // looping
            f_119579_ = 0;      // delay
            f_119573_ = 0.0001F;   // volume: starts silent
            f_119574_ = 1F;     // pitch
            f_119582_ = true;   // relative: non-positional
            f_119580_ = SoundInstance.Attenuation.NONE;
        }

        /** Positional (LINEAR attenuation over the event's attenuation distance) at x, y, z. */
        Loop at(double x, double y, double z) {
            f_119582_ = false;
            f_119580_ = SoundInstance.Attenuation.LINEAR;
            f_119575_ = x;
            f_119576_ = y;
            f_119577_ = z;
            return this;
        }

        /** The owner's wish this tick. */
        void set(float volume, float pitch) {
            wantVolume = Math.max(0F, volume);
            wantPitch = pitch;
            unasked = 0;
        }

        void end() {
            ending = true;
        }

        /** Ends it now, without fading out. */
        void cut() {
            m_119609_();
        }

        boolean ended() {
            return m_7801_();
        }

        @Override
        public void m_7788_() {   // tick
            ticked++;
            if (++unasked > 10) {
                ending = true;   // the owner stopped asking (left the world, the effect ended)
            }
            float target = ending ? 0F : wantVolume;
            f_119573_ += (target - f_119573_) * ease;
            f_119574_ += (wantPitch - f_119574_) * ease;
            if (ending && f_119573_ < 0.003F) {
                m_119609_();   // stop
            }
        }

        @Override
        public boolean m_7784_() {   // canStartSilent
            return true;
        }
    }

    /**
     * Starts a loop, or returns the one still playing. 2.14.0 (bug sweep S9): the engine drops every sound at a change of world
     * without telling the sound, so "it ticked once" is not "it plays": the wind of the gas giants and Mars' howl were silent from
     * the second visit on. A loop that is not ticked any more is replaced after 2 s. With its slider at 0 a loop loses its channel
     * for good: it is ended, and a new one starts when the slider is up again.
     */
    static Loop keep(Loop loop, String event, SoundSource source, float ease) {
        if (Minecraft.m_91087_().f_91066_.m_92147_(source) <= 0F) {   // options.getSoundSourceVolume
            Loop mute = loop != null ? loop : new Loop(id(event), source, ease);
            mute.cut();
            return mute;
        }
        if (loop != null && !loop.ended()) {
            if (loop.ticked != loop.seen) {
                loop.seen = loop.ticked;
                loop.kept = 0;
                return loop;   // playing
            }
            if (++loop.kept < 40) {
                return loop;   // just handed to the engine
            }
        }
        Loop l = new Loop(id(event), source, ease);
        Minecraft.m_91087_().m_91106_().m_120367_(l);   // getSoundManager().play
        loopsStarted++;
        return l;
    }

    /** A one-shot at a world position (LINEAR attenuation over the event's distance), after delay ticks (0 = now). */
    static void at(String event, SoundSource source, float volume, float pitch, double x, double y, double z, int delay) {
        SimpleSoundInstance s = new SimpleSoundInstance(id(event), source, volume, pitch, SoundInstance.m_235150_(), false, 0,
                SoundInstance.Attenuation.LINEAR, x, y, z, false);
        play(s, delay);
    }

    /** A one-shot heard everywhere at the same loudness (no position). */
    static void flat(String event, SoundSource source, float volume, float pitch, int delay) {
        SimpleSoundInstance s = new SimpleSoundInstance(id(event), source, volume, pitch, SoundInstance.m_235150_(), false, 0,
                SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true);
        play(s, delay);
    }

    /**
     * A far sound, heard from its direction: placed 6 blocks from the camera towards (x, z), so it is never cut by the
     * attenuation distance and still comes from the right side.
     */
    static void toward(String event, SoundSource source, float volume, float pitch, Vec3 cam, double x, double y, double z, int delay) {
        double dx = x - cam.f_82479_;
        double dy = y - cam.f_82480_;
        double dz = z - cam.f_82481_;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 1.0E-3) {
            at(event, source, volume, pitch, x, y, z, delay);
            return;
        }
        double k = Math.min(6.0, d) / d;
        at(event, source, volume, pitch, cam.f_82479_ + dx * k, cam.f_82480_ + dy * k, cam.f_82481_ + dz * k, delay);
    }

    private static void play(SimpleSoundInstance s, int delay) {
        SoundManager sm = Minecraft.m_91087_().m_91106_();
        if (delay > 0) {
            sm.m_120369_(s, delay);   // playDelayed
        } else {
            sm.m_120367_(s);   // play
        }
        oneShots++;
    }
}
