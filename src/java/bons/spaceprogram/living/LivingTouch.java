package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** A plant's answer to being walked through (2.6.18, space sweep 7 A15 a): a few particles and, now and then, a quiet
 *  sound. Client side only: the game calls entityInside on the client for the player who is moving, so nothing is sent,
 *  saved or ticked; the particles obey the player's Particles setting like any other. */
public final class LivingTouch {
    public final ParticleOptions particle;
    public final SoundEvent sound;
    public final float volume;
    public final float pitch;
    public final int count;
    public final int rarity;

    /** @param rarity one in {@code rarity} ticks spent moving through the plant makes the effect */
    public LivingTouch(ParticleOptions particle, SoundEvent sound, float volume, float pitch, int count, int rarity) {
        this.particle = particle;
        this.sound = sound;
        this.volume = volume;
        this.pitch = pitch;
        this.count = count;
        this.rarity = Math.max(1, rarity);
    }

    public void touch(Level level, BlockPos pos, Entity entity) {
        if (!level.f_46443_ || entity.m_5833_() || entity.m_20184_().m_165925_() < 1.0E-4D) {
            return;
        }
        RandomSource r = level.m_213780_();
        if (r.m_188503_(rarity) != 0) {
            return;
        }
        double x = pos.m_123341_(), y = pos.m_123342_(), z = pos.m_123343_();
        for (int i = 0; i < count; i++) {
            level.m_7106_(particle, x + 0.2D + r.m_188500_() * 0.6D, y + 0.15D + r.m_188500_() * 0.55D, z + 0.2D + r.m_188500_() * 0.6D,
                    (r.m_188500_() - 0.5D) * 0.05D, 0.02D + r.m_188500_() * 0.05D, (r.m_188500_() - 0.5D) * 0.05D);
        }
        if (sound != null && r.m_188503_(3) == 0) {
            level.m_7785_(x + 0.5D, y + 0.5D, z + 0.5D, sound, SoundSource.BLOCKS, volume, pitch * (0.9F + r.m_188501_() * 0.2F), false);
        }
    }
}
