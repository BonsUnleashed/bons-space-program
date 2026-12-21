package bons.spaceprogram.ships.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** Starlance's exhaust particles, same look: flame (thrust / thrust_blue, full bright, spinning), smoke, air jet. */
public final class ThrustParticles {
    private ThrustParticles() {
    }

    /** thrust and thrust_blue: 23-frame flame, 22 ticks, rises a little, full bright. */
    public static final class Flame extends TextureSheetParticle {
        private final SpriteSet sprites;

        Flame(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            m_107250_(0.0F, 0.0F);
            f_107663_ *= 6.0F;
            f_107225_ = 22;
            f_107226_ = -0.2F;
            f_107219_ = true;
            f_107215_ = dx;
            f_107216_ = dy;
            f_107217_ = dz;
            m_108339_(sprites);
        }

        @Override
        public int m_6355_(float partialTick) {
            return 15728880;
        }

        @Override
        public ParticleRenderType m_7556_() {
            return ParticleRenderType.f_107432_;
        }

        @Override
        public void m_5989_() {
            super.m_5989_();
            f_107204_ = f_107231_;
            f_107231_ += 0.134F;
            if (!f_107220_) {
                m_108337_(sprites.m_5819_(f_107224_ % 23 + 1, 23));
            }
        }

        public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
            return (type, level, x, y, z, dx, dy, dz) -> new Flame(level, x, y, z, dx, dy, dz, sprites);
        }
    }

    /** thrust_smoke: 23-frame smoke puff, 22 ticks, rises a little. */
    public static final class Smoke extends TextureSheetParticle {
        private final SpriteSet sprites;

        Smoke(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            m_107250_(0.0F, 0.0F);
            f_107663_ *= 9.0F;
            f_107225_ = 22;
            f_107226_ = -0.2F;
            f_107219_ = true;
            f_107215_ = dx;
            f_107216_ = dy;
            f_107217_ = dz;
            m_108339_(sprites);
        }

        @Override
        public ParticleRenderType m_7556_() {
            return ParticleRenderType.f_107431_;
        }

        @Override
        public void m_5989_() {
            super.m_5989_();
            if (!f_107220_) {
                m_108337_(sprites.m_5819_(f_107224_ % 23 + 1, 23));
            }
        }

        public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
            return (type, level, x, y, z, dx, dy, dz) -> new Smoke(level, x, y, z, dx, dy, dz, sprites);
        }
    }

    /** thrust_air: short animated air jet (8 ticks), also the steam over water hit by a flame. */
    public static final class Air extends TextureSheetParticle {
        private final SpriteSet sprites;

        Air(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            m_107250_(0.2F, 0.2F);
            f_107663_ *= 1.5F;
            f_107225_ = 8;
            f_107226_ = 0.0F;
            f_107219_ = true;
            f_107215_ = dx;
            f_107216_ = dy;
            f_107217_ = dz;
            m_108339_(sprites);
        }

        @Override
        public ParticleRenderType m_7556_() {
            return ParticleRenderType.f_107431_;
        }

        @Override
        public void m_5989_() {
            super.m_5989_();
            if (!f_107220_) {
                m_108337_(sprites.m_5819_(1, 1));
            }
        }

        public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
            return (type, level, x, y, z, dx, dy, dz) -> new Air(level, x, y, z, dx, dy, dz, sprites);
        }
    }

    @SuppressWarnings("unused")
    private static Particle none() {
        return null;
    }
}
