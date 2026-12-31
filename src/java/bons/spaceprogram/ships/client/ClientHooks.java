package bons.spaceprogram.ships.client;

import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.block.ThrusterKind;
import bons.spaceprogram.ships.block.ThrusterShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Client-only helpers called from common block entities (only on the client). Exhaust particles are placed and aimed in
 * world space and carry the ship's own motion, so a turned or moving ship's exhaust leaves its nozzles the right way
 * (Starlance's particles flew along the shipyard axes on any rotated ship).
 */
public final class ClientHooks {
    private static final Vector3d C = new Vector3d();
    private static final Vector3d E = new Vector3d();
    /** Vanilla draws unforced particles only within 32 blocks of the camera; the steam ray reaches 8 blocks further. */
    private static final double VISIBLE_SQR = (32.0 + 8.0) * (32.0 + 8.0);

    private ClientHooks() {
    }

    /** 2.15.0 (ND4): one client tick of a nuclear thruster's nozzle that is hot (0..1), firing or cooling down. */
    public static void hotNozzle(Level level, BlockPos pos, Direction exhaust, ThrusterKind kind, float heat) {
        if (level instanceof ClientLevel cl && EnginePlumes.on()) {
            EnginePlumes.hot(cl, pos, exhaust, kind, heat);
        }
    }

    /** 2.17.0 (EN2): one client tick of a maneuvering thruster: its jets' puffs and their hiss. */
    public static void maneuvering(bons.spaceprogram.ships.engine.ManeuveringThrusterBlockEntity be) {
        if (!(be.m_58904_() instanceof ClientLevel cl)) {
            return;
        }
        float most = 0.0F;
        for (Direction d : Direction.values()) {
            float power = be.clientPower[d.ordinal()];
            if (power <= 0.0F) {
                continue;
            }
            most = Math.max(most, power);
            if (EnginePlumes.on()) {
                EnginePlumes.jet(cl, be.m_58899_(), be.facing(), d, power);
            } else {
                thrusterParticles(cl, be.m_58899_(), d, ThrusterKind.MANEUVERING, power, false);
            }
        }
        bons.spaceprogram.sound.ShipSounds.jets(be, most);
    }

    /** One client tick of a firing thruster's exhaust (power 0..1). */
    public static void thrusterParticles(Level level, BlockPos pos, Direction exhaust, ThrusterKind kind, float power, boolean overdrive) {
        if (!(level instanceof ClientLevel cl)) {
            return;
        }
        // 2.8.10 (B1): the engines' own flames; switched off (or failed), Starlance's puffs below
        if (EnginePlumes.on()) {
            EnginePlumes.fire(cl, pos, exhaust, kind, power, overdrive);   // every tick, or the flame dies and lights again
            return;
        }
        // 2.10.0: the helm holds a ship with whispers of its side engines: below an eighth of its power only a puff now and then
        if (power < 0.125F && cl.f_46441_.m_188501_() >= 8.0F * power) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91066_.m_231929_().m_231551_() == ParticleStatus.MINIMAL) {
            // nothing of it would be drawn (the types are not forced since 2.1.0): skip the ship lookup and the steam ray
            return;
        }
        int size = kind.size();
        if (size > 1) {
            // 2.6.1 (C8): a big thruster's exhaust leaves the nozzle of the whole engine
            C.set(ThrusterShape.centre(pos, level.m_8055_(pos)));
        } else {
            C.set(pos.m_123341_() + 0.5, pos.m_123342_() + 0.5, pos.m_123343_() + 0.5);
        }
        E.set(exhaust.m_122429_(), exhaust.m_122430_(), exhaust.m_122431_());
        double vx = 0.0;
        double vy = 0.0;
        double vz = 0.0;
        ClientShip ship = VSGameUtilsKt.getLoadedShipManagingPos(cl, pos);
        if (ship != null) {
            Matrix4dc m = ship.getRenderTransform().getShipToWorld();
            m.transformPosition(C);
            m.transformDirection(E).normalize();
            Vector3dc v = ship.getVelocity();
            vx = v.x() / 20.0;
            vy = v.y() / 20.0;
            vz = v.z() / 20.0;
        }
        Vec3 camera = mc.f_91063_.m_109153_().m_90583_();
        if (camera.m_82531_(C.x, C.y, C.z) > VISIBLE_SQR) {
            return;
        }
        RandomSource random = cl.f_46441_;
        switch (kind) {
            case POWERFUL -> {
                SimpleParticleType flame = ModContent.THRUST_BLUE.get();
                // addParticle with unforced types (SHIPS-04): the 32-block range and the player's Particles setting apply.
                // 1.0.1 meant to do this but its types were registered forced, which addParticle passes on as "force"
                cl.m_7106_(flame, C.x + E.x, C.y + E.y, C.z + E.z, E.x * power * 0.6 + vx, E.y * power * 0.6 + vy, E.z * power * 0.6 + vz);
                cl.m_7106_(ModContent.THRUST_SMOKE.get(), C.x + E.x, C.y + E.y, C.z + E.z, E.x * power * 0.636 + vx,
                        E.y * power * 0.636 + vy, E.z * power * 0.636 + vz);
                steam(cl, random, size, 8.0 * power);
            }
            // 2.17.0: fire and smoke
            case LAUNCH, JET, SOLID -> {
                plume(cl, random, size, net.minecraft.core.particles.ParticleTypes.f_123744_, 2, power, vx, vy, vz);
                plume(cl, random, size, ModContent.THRUST_SMOKE.get(), kind == ThrusterKind.JET ? 1 : 2, power, vx, vy, vz);
                steam(cl, random, size, kind.flameReach * power);
            }
            case AIR, CREATIVE, MANEUVERING -> {
                int n = kind == ThrusterKind.MANEUVERING ? 1 : ShipsConfig.get(ShipsConfig.AIR_THRUSTER_PARTICLES);
                for (int i = 0; i < n; i++) {
                    cl.m_7106_(ModContent.THRUST_AIR.get(), C.x, C.y, C.z, E.x * power * 0.118 + vx, E.y * power * 0.118 + vy,
                            E.z * power * 0.118 + vz);
                }
                if (kind == ThrusterKind.AIR) {
                    steam(cl, random, size, power);
                }
            }
            // 2.6.1 (C8): the nuclear thruster blows a blue-hot core inside a plume of steam
            case HEAVY_NUCLEAR, HEAVY_ROCKET -> {
                plume(cl, random, size, ModContent.THRUST_BLUE.get(), size * size, power, vx, vy, vz);
                plume(cl, random, size, ModContent.THRUST_SMOKE.get(), size * size, power * 0.8F, vx, vy, vz);
                steam(cl, random, size, kind.flameReach * power);
            }
        }
    }

    /**
     * {@code count} particles from random points of a size x size nozzle (C, E already in world space), faster for bigger
     * engines (2.6.1, C8).
     */
    private static void plume(ClientLevel cl, RandomSource random, int size, SimpleParticleType type, int count, float power,
            double vx, double vy, double vz) {
        // two directions across the nozzle, perpendicular to the exhaust
        double hx = Math.abs(E.y) < 0.9 ? 0.0 : 1.0;
        double hy = Math.abs(E.y) < 0.9 ? 1.0 : 0.0;
        double ax = E.y * 0.0 - E.z * hy;
        double ay = E.z * hx - E.x * 0.0;
        double az = E.x * hy - E.y * hx;
        double al = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= al;
        ay /= al;
        az /= al;
        double bx = E.y * az - E.z * ay;
        double by = E.z * ax - E.x * az;
        double bz = E.x * ay - E.y * ax;
        double spread = Math.max(0.0, size * 0.5 - 0.3);
        double out = size * 0.5 + 0.5;
        double speed = power * 0.6 * (1.0 + 0.4 * (size - 1));
        for (int i = 0; i < count; i++) {
            double u = (random.m_188500_() * 2.0 - 1.0) * spread;
            double w = (random.m_188500_() * 2.0 - 1.0) * spread;
            double x = C.x + E.x * out + ax * u + bx * w;
            double y = C.y + E.y * out + ay * u + by * w;
            double z = C.z + E.z * out + az * u + bz * w;
            cl.m_7106_(type, x, y, z, E.x * speed + vx, E.y * speed + vy, E.z * speed + vz);
        }
    }

    /**
     * Steam where the exhaust meets water within {@code reach} blocks. Since 2.1.0 it follows the 32-block range and the
     * Particles setting like the exhaust (Starlance's evaporation was always drawn).
     */
    private static void steam(ClientLevel level, RandomSource random, int size, double reach) {
        if (reach <= 0.0) {
            return;
        }
        // 2.6.8 (space sweep 5 review S8): from just past the nozzle; from the centre the ray hit the thruster itself first
        double out = size * 0.5 + 0.01;
        Vec3 from = new Vec3(C.x + E.x * out, C.y + E.y * out, C.z + E.z * out);
        Vec3 to = from.m_82520_(E.x * reach, E.y * reach, E.z * reach);
        BlockHitResult hit = level.m_45547_(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, null));
        if (hit.m_6662_() != HitResult.Type.BLOCK || !level.m_6425_(hit.m_82425_()).m_205070_(FluidTags.f_13131_)) {
            return;
        }
        BlockPos p = hit.m_82425_();
        for (int i = 0; i < 6; i++) {
            level.m_7106_(ModContent.THRUST_AIR.get(), p.m_123341_() + random.m_188500_(), p.m_123342_() + random.m_188500_(),
                    p.m_123343_() + random.m_188500_(), (random.m_188500_() - 0.5) * 0.5, (random.m_188500_() - 0.5) * 0.5,
                    (random.m_188500_() - 0.5) * 0.5);
        }
    }

    /** A short action-bar text (wrench readouts). */
    public static void overlay(Component text) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91065_ != null) {
            mc.f_91065_.m_93063_(text, false);
        }
    }
}
