package bons.spaceprogram.compat.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.14 (the owner 2026-11-19, the photo survey's "4. fix it": the Mars dust storm "looks like confetti"): one grain of a
 * dust storm, bons_space_program:mars_dust. The storm used vanilla's redstone dust particle at 1.6 to 2.4 times its
 * size, an opaque square of pixels; this is a small soft sprite (textures/particle/mars_dust.png) stretched along its
 * motion into a short streak, in dust colours, fading in and out, carried by the wind without collision. Its light is
 * looked up every 8 ticks instead of every frame (thousands of grains fly in a storm).
 */
public final class DustParticle extends TextureSheetParticle {
    private static final float[][] COLOURS = {
            {0.86F, 0.60F, 0.40F}, {0.78F, 0.52F, 0.34F}, {0.92F, 0.70F, 0.50F}, {0.70F, 0.46F, 0.30F}};
    /** Streak length in ticks of motion (motion blur of a fast grain). */
    private static final float STREAK = 1.6F;
    private final float baseAlpha;
    private int light;

    DustParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        m_107250_(0.02F, 0.02F);    // setSize
        f_107219_ = false;          // hasPhysics: a grain in the wind, no collision
        f_107226_ = 0.0F;           // gravity
        f_172258_ = 1.0F;           // friction: it keeps the wind's speed
        f_107215_ = dx;
        f_107216_ = dy;
        f_107217_ = dz;
        if (dx == 0.0 && dy == 0.0 && dz == 0.0) {
            // a biome's ambient mote (the Mars lowlands' dust, which was doubled redstone dust): it hangs and drifts
            f_107215_ = (f_107223_.m_188500_() - 0.5) * 0.03;
            f_107216_ = (f_107223_.m_188500_() - 0.5) * 0.008;
            f_107217_ = (f_107223_.m_188500_() - 0.5) * 0.03;
        }
        f_107225_ = 40 + f_107223_.m_188503_(30);   // lifetime
        float[] c = COLOURS[f_107223_.m_188503_(COLOURS.length)];
        float shade = 0.92F + f_107223_.m_188501_() * 0.16F;
        f_107227_ = Math.min(1.0F, c[0] * shade);
        f_107228_ = Math.min(1.0F, c[1] * shade);
        f_107229_ = Math.min(1.0F, c[2] * shade);
        f_107663_ = 0.02F + f_107223_.m_188501_() * 0.025F;   // quadSize = the streak's width
        baseAlpha = 0.35F + f_107223_.m_188501_() * 0.35F;
        f_107230_ = 0.0F;
        m_108335_(sprites);
        light = super.m_6355_(0.0F);
    }

    @Override
    public ParticleRenderType m_7556_() {
        return ParticleRenderType.f_107431_;   // PARTICLE_SHEET_TRANSLUCENT
    }

    @Override
    public void m_5989_() {   // tick
        super.m_5989_();
        if (f_107220_) {
            return;
        }
        // gusts: a little turbulence on the wind
        f_107215_ += (f_107223_.m_188501_() - 0.5F) * 0.02F;
        f_107216_ += (f_107223_.m_188501_() - 0.5F) * 0.008F;
        f_107217_ += (f_107223_.m_188501_() - 0.5F) * 0.02F;
        f_107230_ = baseAlpha * Math.min(1.0F, Math.min(f_107224_ / 6.0F, (f_107225_ - f_107224_) / 10.0F));
        if ((f_107224_ & 7) == 0) {
            light = super.m_6355_(0.0F);
        }
    }

    @Override
    public int m_6355_(float partialTick) {   // getLightColor
        return light;
    }

    @Override
    public void m_5744_(VertexConsumer buffer, Camera camera, float partialTick) {   // render
        Vec3 cam = camera.m_90583_();
        float px = (float) (Mth.m_14139_(partialTick, f_107209_, f_107212_) - cam.f_82479_);
        float py = (float) (Mth.m_14139_(partialTick, f_107210_, f_107213_) - cam.f_82480_);
        float pz = (float) (Mth.m_14139_(partialTick, f_107211_, f_107214_) - cam.f_82481_);
        float vx = (float) f_107215_;
        float vy = (float) f_107216_;
        float vz = (float) f_107217_;
        float speed = Mth.m_14116_(vx * vx + vy * vy + vz * vz);
        float lx = 1.0F;
        float ly = 0.0F;
        float lz = 0.0F;
        if (speed > 1.0E-4F) {
            lx = vx / speed;
            ly = vy / speed;
            lz = vz / speed;
        }
        float width = f_107663_;
        float half = Math.max(width, speed * STREAK) * 0.5F;
        // the quad turns about the streak's axis to face the camera: side = (camera -> grain) x axis, whose winding
        // faces the camera
        float sx = py * lz - pz * ly;
        float sy = pz * lx - px * lz;
        float sz = px * ly - py * lx;
        float sl = Mth.m_14116_(sx * sx + sy * sy + sz * sz);
        if (sl < 1.0E-5F) {
            return;   // seen exactly along its motion
        }
        float k = width * 0.5F / sl;
        sx *= k;
        sy *= k;
        sz *= k;
        float hx = lx * half;
        float hy = ly * half;
        float hz = lz * half;
        float u0 = m_5970_();
        float u1 = m_5952_();
        float v0 = m_5951_();
        float v1 = m_5950_();
        int l = m_6355_(partialTick);
        vertex(buffer, px - hx - sx, py - hy - sy, pz - hz - sz, u1, v1, l);
        vertex(buffer, px - hx + sx, py - hy + sy, pz - hz + sz, u1, v0, l);
        vertex(buffer, px + hx + sx, py + hy + sy, pz + hz + sz, u0, v0, l);
        vertex(buffer, px + hx - sx, py + hy - sy, pz + hz - sz, u0, v1, l);
    }

    private void vertex(VertexConsumer b, float x, float y, float z, float u, float v, int l) {
        b.m_5483_(x, y, z).m_7421_(u, v).m_85950_(f_107227_, f_107228_, f_107229_, f_107230_).m_85969_(l).m_5752_();
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new DustParticle(level, x, y, z, dx, dy, dz, sprites);
    }
}
