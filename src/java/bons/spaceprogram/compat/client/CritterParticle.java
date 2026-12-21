package bons.spaceprogram.compat.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 2.6.18 (space sweep 7 X13, "Small life that costs nothing"): one tiny animal drawn as a particle, never an entity: no AI,
 * no collision, no sound, nothing saved, gone after a few seconds. Four kinds (client/SmallLife decides where):
 * <ul>
 *   <li>GNAT: glows (full-bright) and circles a sporeling, wings beating every tick;</li>
 *   <li>MITE: runs along the floor away from the player's boots in short darts, turns at walls and edges, then burrows
 *       (fades);</li>
 *   <li>MIDGE: hovers in a loose cloud over an aurora bell (a random walk pulled back to the bell), catching its light;</li>
 *   <li>FLEA: hops across a cloud top in short arcs, rests between hops; one that hops off the edge falls and fades.</li>
 * </ul>
 * Sprites (small_life, tools/make_dust_texture.py): gnat 0-1, mite 2-4, midge 5-6, flea 7 (resting) and 8 (in the air).
 * A mite reads the two blocks under its next step (one getBlockState each); nothing else here reads the world.
 */
public final class CritterParticle extends TextureSheetParticle {
    public static final int GNAT = 0;
    public static final int MITE = 1;
    public static final int MIDGE = 2;
    public static final int FLEA = 3;
    static final int COUNT = 9;
    private static final int FULL_BRIGHT = 0xF000F0;
    static volatile SpriteSet sprites;
    private static long made;

    private final int kind;
    private final SpriteSet set;
    private final double ax;
    private final double ay;
    private final double az;
    private final float baseAlpha;
    private final float phase;
    private double angle;
    private double angVel;
    private double radius;
    private double bobAmp;
    private double bobSpeed;
    private double dirX;
    private double dirZ;
    private double speed;
    private int dart;
    private int pause;
    private boolean airborne;
    private boolean falling;
    private Block[] floor;
    private int light;

    private CritterParticle(ClientLevel level, double x, double y, double z, int kind, SpriteSet set, double ax, double ay, double az) {
        super(level, x, y, z);
        this.kind = kind;
        this.set = set;
        this.ax = ax;
        this.ay = ay;
        this.az = az;
        RandomSource rnd = f_107223_;
        m_107250_(0.02F, 0.02F);   // setSize
        f_107219_ = false;          // hasPhysics
        f_107226_ = 0F;             // gravity
        f_172258_ = 1F;             // friction
        f_107215_ = f_107216_ = f_107217_ = 0.0;
        f_107227_ = f_107228_ = f_107229_ = 1F;   // the sprite's own colours
        f_107230_ = 0F;
        phase = rnd.m_188501_() * 6.2831855F;
        baseAlpha = switch (kind) {
            case GNAT -> 0.95F;
            case MIDGE -> 0.85F;
            default -> 1F;
        };
        switch (kind) {
            case GNAT -> {
                f_107663_ = 0.035F + rnd.m_188501_() * 0.015F;
                f_107225_ = 80 + rnd.m_188503_(81);
                radius = 0.25 + rnd.m_188500_() * 0.45;
                angVel = (0.12 + rnd.m_188500_() * 0.14) * (rnd.m_188499_() ? 1 : -1);
                angle = phase;
                bobAmp = 0.08 + rnd.m_188500_() * 0.1;
                bobSpeed = 0.2 + rnd.m_188500_() * 0.15;
            }
            case MITE -> {
                f_107663_ = 0.035F + rnd.m_188501_() * 0.01F;
                f_107225_ = 24 + rnd.m_188503_(25);
                speed = 0.12 + rnd.m_188500_() * 0.06;
                dart = 4 + rnd.m_188503_(5);
            }
            case MIDGE -> {
                f_107663_ = 0.025F + rnd.m_188501_() * 0.01F;
                f_107225_ = 100 + rnd.m_188503_(101);
            }
            default -> {   // FLEA
                f_107663_ = 0.04F + rnd.m_188501_() * 0.015F;
                f_107225_ = 80 + rnd.m_188503_(81);
                pause = 2 + rnd.m_188503_(10);
            }
        }
        made++;
        frame();
        light = lightNow();
    }

    /** A gnat circling the point (ax, ay, az) (a sporeling's top). */
    static CritterParticle gnat(ClientLevel level, double ax, double ay, double az) {
        SpriteSet s = sprites;
        if (s == null) {
            return null;
        }
        CritterParticle p = new CritterParticle(level, ax, ay, az, GNAT, s, ax, ay, az);
        p.place(ax + Math.cos(p.angle) * p.radius, ay, az + Math.sin(p.angle) * p.radius);
        return p;
    }

    /** A midge hovering around (ax, ay, az) (above an aurora bell). */
    static CritterParticle midge(ClientLevel level, double ax, double ay, double az) {
        SpriteSet s = sprites;
        if (s == null) {
            return null;
        }
        RandomSource r = level.f_46441_;
        return new CritterParticle(level, ax + (r.m_188500_() - 0.5) * 0.8, ay + (r.m_188500_() - 0.5) * 0.5,
                az + (r.m_188500_() - 0.5) * 0.8, MIDGE, s, ax, ay, az);
    }

    /** A mite on the floor at height floorY (the top of the block under it), running along (dx, dz). */
    static CritterParticle mite(ClientLevel level, double x, double floorY, double z, double dx, double dz) {
        SpriteSet s = sprites;
        if (s == null) {
            return null;
        }
        CritterParticle p = new CritterParticle(level, x, floorY, z, MITE, s, x, floorY, z);
        double l = Math.sqrt(dx * dx + dz * dz);
        p.dirX = l < 1.0E-4 ? 1.0 : dx / l;
        p.dirZ = l < 1.0E-4 ? 0.0 : dz / l;
        p.place(x, floorY + p.f_107663_, z);
        return p;
    }

    /** A flea on the top of a cloud (floorY = the cloud block's top), tinted to the planet's clouds; floor = the clouds it may land on. */
    static CritterParticle flea(ClientLevel level, double x, double floorY, double z, float[] tint, Block[] floor) {
        SpriteSet s = sprites;
        if (s == null) {
            return null;
        }
        CritterParticle p = new CritterParticle(level, x, floorY, z, FLEA, s, x, floorY, z);
        p.f_107227_ = tint[0];
        p.f_107228_ = tint[1];
        p.f_107229_ = tint[2];
        p.floor = floor;
        p.place(x, floorY + p.f_107663_, z);
        return p;
    }

    static long made() {
        return made;
    }

    /** Jump to a point: the previous position follows so the move is not interpolated from the spawn point. */
    private void place(double x, double y, double z) {
        m_6257_(x - f_107212_, y - f_107213_, z - f_107214_);
        f_107209_ = f_107212_;
        f_107210_ = f_107213_;
        f_107211_ = f_107214_;
    }

    private void frame() {
        int index = switch (kind) {
            case GNAT -> f_107224_ & 1;
            case MITE -> dart > 0 ? 2 + (f_107224_ / 2) % 3 : 2;
            case MIDGE -> 5 + (f_107224_ & 1);
            default -> airborne || falling ? 8 : 7;
        };
        m_108337_(set.m_5819_(index, COUNT - 1));   // setSprite: sprite `index` of 9
    }

    private int lightNow() {
        if (kind == GNAT) {
            return FULL_BRIGHT;
        }
        int l = super.m_6355_(0.0F);
        if (kind == MIDGE && ((l >> 4) & 0xF) < 9) {
            l = (l & 0xFFFF0000) | (9 << 4);   // pale midges in the bell's light
        }
        return l;
    }

    @Override
    public ParticleRenderType m_7556_() {
        return ParticleRenderType.f_107431_;   // PARTICLE_SHEET_TRANSLUCENT
    }

    @Override
    public int m_6355_(float partialTick) {   // getLightColor
        return light;
    }

    /** Can a mite step onto (x, floorY, z): the cell is open (air, a flat lichen, a sprout) and the block under it is solid on top. */
    private boolean walkable(double x, double z) {
        BlockPos cell = BlockPos.m_274561_(x, ay + 0.05, z);
        BlockState in = f_107208_.m_8055_(cell);
        if (in.m_280555_()) {   // blocksMotion
            return false;
        }
        BlockPos below = cell.m_7495_();
        return f_107208_.m_8055_(below).m_60783_(f_107208_, below, Direction.UP);   // isFaceSturdy
    }

    private boolean onFloor(double x, double z) {
        BlockState s = f_107208_.m_8055_(BlockPos.m_274561_(x, ay - 0.5, z));
        for (Block b : floor) {
            if (b != null && s.m_60713_(b)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void m_5989_() {   // tick
        f_107209_ = f_107212_;
        f_107210_ = f_107213_;
        f_107211_ = f_107214_;
        if (f_107224_++ >= f_107225_) {
            m_107274_();
            return;
        }
        RandomSource r = f_107223_;
        double x = f_107212_;
        double y = f_107213_;
        double z = f_107214_;
        switch (kind) {
            case GNAT -> {
                angle += angVel;
                if (r.m_188503_(40) == 0) {
                    radius = Math.max(0.2, Math.min(0.8, radius + (r.m_188500_() - 0.5) * 0.2));
                }
                x = ax + Math.cos(angle) * radius;
                z = az + Math.sin(angle) * radius;
                y = ay + Math.sin(f_107224_ * bobSpeed + phase) * bobAmp;
            }
            case MIDGE -> {
                f_107215_ = (f_107215_ + (r.m_188500_() - 0.5) * 0.012 - (x - ax) * 0.02) * 0.9;
                f_107216_ = (f_107216_ + (r.m_188500_() - 0.5) * 0.008 - (y - ay) * 0.02) * 0.9;
                f_107217_ = (f_107217_ + (r.m_188500_() - 0.5) * 0.012 - (z - az) * 0.02) * 0.9;
                x += f_107215_;
                y += f_107216_;
                z += f_107217_;
            }
            case MITE -> {
                if (dart > 0) {
                    double nx = x + dirX * speed;
                    double nz = z + dirZ * speed;
                    if (walkable(nx, nz)) {
                        x = nx;
                        z = nz;
                        dart--;
                    } else {
                        double turn = (r.m_188499_() ? 1 : -1) * (1.0 + r.m_188500_() * 1.1);   // 60 to 120 degrees
                        double c = Math.cos(turn);
                        double s = Math.sin(turn);
                        double ndx = dirX * c - dirZ * s;
                        dirZ = dirX * s + dirZ * c;
                        dirX = ndx;
                        dart = 0;
                    }
                    if (dart == 0) {
                        pause = 2 + r.m_188503_(4);
                    }
                } else if (--pause <= 0) {
                    double turn = (r.m_188500_() - 0.5) * 1.0;   // up to 30 degrees either way
                    double c = Math.cos(turn);
                    double s = Math.sin(turn);
                    double ndx = dirX * c - dirZ * s;
                    dirZ = dirX * s + dirZ * c;
                    dirX = ndx;
                    dart = 3 + r.m_188503_(5);
                    speed = 0.08 + r.m_188500_() * 0.06;
                }
            }
            default -> {   // FLEA
                if (falling) {
                    f_107216_ -= 0.04;
                    y += f_107216_;
                } else if (airborne) {
                    f_107216_ -= 0.035;
                    x += f_107215_;
                    y += f_107216_;
                    z += f_107217_;
                    double rest = ay + f_107663_;
                    if (f_107216_ < 0 && y <= rest) {
                        if (onFloor(x, z)) {
                            y = rest;
                            airborne = false;
                            pause = 4 + r.m_188503_(11);
                        } else {
                            falling = true;   // hopped off the cloud: falls and fades
                            f_107225_ = Math.min(f_107225_, f_107224_ + 10);
                        }
                    }
                } else if (--pause <= 0) {
                    double a = r.m_188500_() * Math.PI * 2.0;
                    double h = 0.03 + r.m_188500_() * 0.05;
                    f_107215_ = Math.cos(a) * h;
                    f_107217_ = Math.sin(a) * h;
                    f_107216_ = 0.16 + r.m_188500_() * 0.08;
                    airborne = true;
                }
            }
        }
        m_6257_(x - f_107212_, y - f_107213_, z - f_107214_);   // move: no physics, so exactly there
        float fade = Math.min(1F, Math.min(f_107224_ / 5F, (f_107225_ - f_107224_) / 8F));
        f_107230_ = baseAlpha * fade;
        frame();
        if ((f_107224_ & 7) == 0) {
            light = lightNow();
        }
    }

    /** /particle bons_space_program:small_life: a gnat circling the point (the other kinds need SmallLife's context). */
    static ParticleProvider<SimpleParticleType> provider(SpriteSet set) {
        sprites = set;
        return (type, level, x, y, z, dx, dy, dz) -> new CritterParticle(level, x, y, z, GNAT, set, x, y, z);
    }
}
