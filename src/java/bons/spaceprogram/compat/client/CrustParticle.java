package bons.spaceprogram.compat.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.18 (space sweep 7 A17 f, lane air_big): a plate of dark crust lying on Mercury's lava (LavaSea): a soft-edged
 * horizontal disc (the dust storm's grain sprite, tinted near-black) a little above the lava surface, drifting slowly. It
 * darkens in over 2 s, floats, then cracks: over the last third of its life it thins out and the lava's glow shows
 * through, with a few embers rising from it (spawned by LavaSea). Drawn on both faces; light looked up every 8 ticks.
 */
final class CrustParticle extends TextureSheetParticle {
    private final float baseAlpha;
    private int light;
    private boolean cracked;

    CrustParticle(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite, float halfSize, int life, RandomSource r) {
        super(level, x, y, z);
        m_108337_(sprite);   // setSprite
        f_107219_ = false;   // hasPhysics
        f_107226_ = 0F;      // gravity
        f_172258_ = 1F;      // friction
        f_107215_ = (r.m_188500_() - 0.5) * 0.004;
        f_107216_ = 0.0;
        f_107217_ = (r.m_188500_() - 0.5) * 0.004;
        f_107225_ = life;
        f_107663_ = halfSize;
        float shade = 0.85F + r.m_188501_() * 0.3F;
        f_107227_ = 0.11F * shade;
        f_107228_ = 0.075F * shade;
        f_107229_ = 0.06F * shade;
        f_107230_ = 0F;
        f_107231_ = r.m_188501_() * 6.2831855F;
        f_107204_ = f_107231_;
        baseAlpha = 0.92F + r.m_188501_() * 0.08F;   // 2.6.18 photo review: a plate is opaque (its cracks are in the sprite)
        light = super.m_6355_(0F);
    }

    double px() {
        return f_107212_;
    }

    double py() {
        return f_107213_;
    }

    double pz() {
        return f_107214_;
    }

    /** True once, the tick it starts to crack (LavaSea throws embers then). */
    boolean cracking() {
        if (!cracked && f_107224_ >= f_107225_ * 2 / 3) {
            cracked = true;
            return true;
        }
        return false;
    }

    @Override
    public ParticleRenderType m_7556_() {
        return ParticleRenderType.f_107431_;   // PARTICLE_SHEET_TRANSLUCENT
    }

    @Override
    public int m_6355_(float partialTick) {
        return light;
    }

    @Override
    public void m_5989_() {   // tick
        super.m_5989_();
        if (f_107220_) {
            return;
        }
        float t = f_107224_ / (float) f_107225_;
        float in = Math.min(1F, f_107224_ / 40F);
        float out = t < 0.66F ? 1F : Math.max(0F, 1F - (t - 0.66F) / 0.34F);
        f_107230_ = baseAlpha * in * out;
        f_107231_ += 0.0015F;
        if ((f_107224_ & 7) == 0) {
            light = super.m_6355_(0F);
        }
    }

    @Override
    public void m_5744_(VertexConsumer buffer, Camera camera, float partialTick) {   // render: flat on the lava
        Vec3 cam = camera.m_90583_();
        float px = (float) (Mth.m_14139_(partialTick, f_107209_, f_107212_) - cam.f_82479_);
        float py = (float) (Mth.m_14139_(partialTick, f_107210_, f_107213_) - cam.f_82480_);
        float pz = (float) (Mth.m_14139_(partialTick, f_107211_, f_107214_) - cam.f_82481_);
        float roll = Mth.m_14179_(partialTick, f_107204_, f_107231_);
        float c = Mth.m_14089_(roll) * f_107663_;
        float s = Mth.m_14031_(roll) * f_107663_;
        float u0 = m_5970_();
        float u1 = m_5952_();
        float v0 = m_5951_();
        float v1 = m_5950_();
        int l = m_6355_(partialTick);
        // corners (-1,-1) (-1,1) (1,1) (1,-1) turned by the roll in the x-z plane
        float ax = -c + s;
        float az = -s - c;
        float bx = -c - s;
        float bz = -s + c;
        float cx = c - s;
        float cz = s + c;
        float dx = c + s;
        float dz = s - c;
        vertex(buffer, px + ax, py, pz + az, u0, v0, l);
        vertex(buffer, px + bx, py, pz + bz, u0, v1, l);
        vertex(buffer, px + cx, py, pz + cz, u1, v1, l);
        vertex(buffer, px + dx, py, pz + dz, u1, v0, l);
        // the other face
        vertex(buffer, px + dx, py, pz + dz, u1, v0, l);
        vertex(buffer, px + cx, py, pz + cz, u1, v1, l);
        vertex(buffer, px + bx, py, pz + bz, u0, v1, l);
        vertex(buffer, px + ax, py, pz + az, u0, v0, l);
    }

    private void vertex(VertexConsumer b, float x, float y, float z, float u, float v, int l) {
        b.m_5483_(x, y, z).m_7421_(u, v).m_85950_(f_107227_, f_107228_, f_107229_, f_107230_).m_85969_(l).m_5752_();
    }
}
