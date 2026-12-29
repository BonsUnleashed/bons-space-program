package bons.spaceprogram.ships.client;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.compat.client.AirEffects;
import bons.spaceprogram.compat.client.ExhaustPuffs;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.client.bridge.BridgeCost;
import bons.spaceprogram.ships.block.ThrusterKind;
import bons.spaceprogram.ships.block.ThrusterShape;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Matrix4dc;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.8.10 (B1 "Real engine fire", the owner 2026-12-22): every firing thruster burns with a flame of its own instead of the
 * puffs of Starlance. What it looks like follows the air it blows into ({@link AirPressure}):
 * <ul>
 *   <li>in air a tight, bright jet with a standing chain of shock diamonds;</li>
 *   <li>as the air thins the jet grows longer and paler, and in vacuum it opens into a wide, faint violet bell;</li>
 *   <li>in the giants' and Venus' thick gas it is short and smokes;</li>
 *   <li>the nuclear engines blow clear, cyan-hot steam: white clouds in air, glittering frost in vacuum;</li>
 *   <li>against the ground it splashes, throws the ground's own dust outwards, and steams on water;</li>
 *   <li>from far away an engine is a hard star.</li>
 * </ul>
 * The flame lights the hull and the ground around it ({@link PlumeLight}). Everything is client-side and additive light
 * ({@link Glow}); the flame's push and heat (FlameImpact) are the server's and unchanged.
 *
 * <p>A thruster reports once per client tick ({@link #fire}); its flame grows and dies over a few ticks. Jet and core are
 * strips turned to the camera with looping textures (tools/make_plume_textures.py), the bell is a real surface of
 * revolution, brightest where the eye looks through most of it. Switches: engine_plumes, engine_plume_light.
 */
public final class EnginePlumes {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final int FRAMES = 8;
    private static final int BELL_SEGMENTS = 20;
    private static final int BELL_RINGS = 7;
    private static final int MAX_SPARKS = 400;
    private static final Long2ObjectOpenHashMap<Plume> PLUMES = new Long2ObjectOpenHashMap<>();
    private static final List<Plume> ORDER = new ArrayList<>();
    private static final List<Spark> SPARKS = new ArrayList<>();
    private static final float[] COS = new float[BELL_SEGMENTS + 1];
    private static final float[] SIN = new float[BELL_SEGMENTS + 1];
    private static final float[][] GRID = new float[(BELL_RINGS + 1) * (BELL_SEGMENTS + 1)][8];
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static WeakReference<ClientLevel> told = new WeakReference<>(null);
    private static long now;
    private static long fired;
    private static int peak;
    private static long frames;
    private static long nanos;
    private static boolean broken;

    static {
        for (int i = 0; i <= BELL_SEGMENTS; i++) {
            COS[i] = (float) Math.cos(i * Math.PI * 2.0 / BELL_SEGMENTS);
            SIN[i] = (float) Math.sin(i * Math.PI * 2.0 / BELL_SEGMENTS);
        }
    }

    /** One engine's flame. */
    static final class Plume {
        final long key;
        ThrusterKind kind;
        /** Nozzle centre and exhaust direction in level coordinates (the shipyard's on a ship). */
        final Vector3d c = new Vector3d();
        final Vector3d e = new Vector3d();
        ClientShip ship;
        long lastFired;
        float target;
        float power;
        float powerO;
        /** A short flare when it lights, 1 -> 0. */
        float ignite = 1F;
        float expansion;
        float pressure = 1F;
        boolean drowned;
        boolean looked;
        /** Free way in front of the nozzle, blocks (the flame's length when nothing is in it). */
        float free = 64F;
        boolean hits;
        boolean hitsWater;
        final Vector3d hit = new Vector3d();
        final Vector3d hitNormal = new Vector3d();
        int groundColour = 0x9A9AA0;
        /** World position and direction this frame, relative to the camera, and the distance. */
        float x;
        float y;
        float z;
        float ex;
        float ey;
        float ez;
        float distance;
        /** Sky and block light at the nozzle, 0..1: the cold-gas jet is lit, not glowing. */
        float lit = 1F;

        Plume(long key) {
            this.key = key;
        }

        int size() {
            return kind.size();
        }

        float shown(float pt) {
            return powerO + (power - powerO) * pt;
        }

        /** The visible length at full freedom, blocks. */
        float length(float p) {
            float base = switch (kind) {
                case POWERFUL -> 7.0F;
                case CREATIVE -> 6.0F;
                case NUCLEAR -> 8.0F;
                case HEAVY_NUCLEAR -> 24.0F;
                case AIR -> 3.0F;
            };
            float thick = pressure > 1.4F ? 1F / (1F + 0.22F * (pressure - 1.4F)) : 1F;   // thick gas stops a jet sooner
            float wet = drowned ? 0.35F : 1F;
            return base * (0.35F + 0.65F * p) * (1F + 0.55F * expansion) * thick * wet;
        }

        /** Half the width of the jet's strip (its texture holds the widened tail), blocks. */
        float halfWidth(float p) {
            float base = kind.size() > 1 ? 3.3F : kind == ThrusterKind.AIR ? 0.75F : 1.05F;
            return base * (0.75F + 0.25F * p) * (1F + 1.1F * expansion);
        }

        /** Where the flame starts, blocks out from the thruster's centre. */
        float nozzle() {
            return kind.size() * 0.5F - 0.12F;
        }
    }

    /** A grain of frost from a steam engine in vacuum. */
    private static final class Spark {
        double x;
        double y;
        double z;
        double vx;
        double vy;
        double vz;
        int age;
        int life;
        float phase;
        float size;
    }

    private EnginePlumes() {
    }

    /** The Forge bus: tick, drawing, logout. */
    @Mod.EventBusSubscriber(modid = BonsSpaceProgram.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Events {
        private Events() {
        }

        @SubscribeEvent
        public static void clientTick(TickEvent.ClientTickEvent event) {
            tick(event);
        }

        @SubscribeEvent
        public static void stage(RenderLevelStageEvent event) {
            draw(event);
        }

        @SubscribeEvent
        public static void left(ClientPlayerNetworkEvent.LoggingOut event) {
            logout(event);
        }
    }

    public static boolean on() {
        return !broken && ShipsConfig.on(ShipsConfig.ENGINE_PLUMES);
    }

    /** One client tick of a firing thruster (from its block entity's client tick). */
    static void fire(ClientLevel level, BlockPos pos, Direction exhaust, ThrusterKind kind, float power) {
        if (level != world.get()) {
            clear();
            world = new WeakReference<>(level);
        }
        long key = pos.m_121878_();
        Plume p = PLUMES.get(key);
        if (p == null) {
            p = new Plume(key);
            PLUMES.put(key, p);
            fired++;
            peak = Math.max(peak, PLUMES.size());
        }
        p.kind = kind;
        p.target = Math.min(1F, Math.max(0F, power));
        p.lastFired = now;
        if (kind.size() > 1) {
            p.c.set(ThrusterShape.centre(pos, level.m_8055_(pos)));
        } else {
            p.c.set(pos.m_123341_() + 0.5, pos.m_123342_() + 0.5, pos.m_123343_() + 0.5);
        }
        p.e.set(exhaust.m_122429_(), exhaust.m_122430_(), exhaust.m_122431_());
        p.ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
    }

    private static void clear() {
        PLUMES.clear();
        ORDER.clear();
        SPARKS.clear();
        PlumeLight.clear();
    }

    /** The counts so far, at every change of world and at the end (as AirEffects does). */
    private static void tell(String when) {
        if (fired > 0) {
            LOG.info("Bons Space Program [ships]: engine plumes {}: {} lit, {} at once at most, {} frames, mean {} us; {}", when, fired, peak,
                    frames, frames == 0 ? 0 : nanos / frames / 1000, PlumeLight.report());
        }
        String bridge = BridgeCost.report();
        if (!bridge.isEmpty()) {
            LOG.info("Bons Space Program [bridge]: {}: {}", when, bridge);
        }
    }

    static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        tell("this session");
        told = new WeakReference<>(null);
        fired = frames = nanos = 0;
        peak = 0;
        BridgeCost.reset();
        clear();
        world = new WeakReference<>(null);
    }

    /** Client ticks in a world, never going back (the game's own clock does, whenever the server is late). */
    public static long ticks() {
        return now;
    }

    static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null || mc.m_91104_()) {
            return;
        }
        now++;
        if (level != told.get()) {
            if (told.get() != null) {
                tell("so far (leaving " + told.get().m_46472_().m_135782_() + ")");
            }
            told = new WeakReference<>(level);
        }
        if (level != world.get()) {
            if (!PLUMES.isEmpty() || !SPARKS.isEmpty() || !PlumeLight.isEmpty()) {
                clear();
            }
            return;
        }
        if (PLUMES.isEmpty() && SPARKS.isEmpty() && PlumeLight.isEmpty()) {
            return;   // the light fades out after the last flame
        }
        try {
            step(mc, level);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    private static void fail(Throwable e) {
        broken = true;
        clear();
        LOG.error("Bons Space Program [ships]: the engine plumes failed and are off this session (the old exhaust particles come back)", e);
    }

    private static void step(Minecraft mc, ClientLevel level) {
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        float share = status == ParticleStatus.ALL ? 1F : status == ParticleStatus.DECREASED ? 0.4F : 0F;
        RandomSource random = level.f_46441_;
        int puffs = 28;
        Vector3d c = new Vector3d();
        Vector3d e = new Vector3d();
        PlumeLight.start();
        Iterator<Plume> it = PLUMES.values().iterator();
        while (it.hasNext()) {
            Plume p = it.next();
            boolean firing = now - p.lastFired <= 2;
            float target = firing ? p.target : 0F;
            p.powerO = p.power;
            p.power += (target - p.power) * (target > p.power ? 0.45F : 0.32F);
            p.ignite = Math.max(0F, p.ignite - 0.14F);
            if (!firing && p.power < 0.02F) {
                it.remove();
                continue;
            }
            if (!firing && p.ship != null) {
                long was = p.ship.getId();
                p.ship = VSGameUtilsKt.getLoadedShipManagingPos(level, BlockPos.m_122022_(p.key));
                if (p.ship == null) {
                    PlumeLight.gone(was);
                    it.remove();   // its ship is gone (a jump, unloaded): no flame left standing in the shipyard
                    continue;
                }
            }
            place(p, c, e);
            double d2 = cam.m_82531_(c.x, c.y, c.z);
            boolean near = d2 < 72.0 * 72.0;
            if (near || (now + p.key) % 10 == 0) {
                look(level, p, c, e);
            }
            if (near && puffs > 0 && share > 0F) {
                puffs -= smoke(level, random, p, c, e, share * (d2 < 40.0 * 40.0 ? 1F : 0.45F));
            }
            PlumeLight.add(level, p, d2);
        }
        PlumeLight.step(level, cam, now);
        for (int i = SPARKS.size() - 1; i >= 0; i--) {
            Spark s = SPARKS.get(i);
            if (++s.age >= s.life) {
                SPARKS.set(i, SPARKS.get(SPARKS.size() - 1));
                SPARKS.remove(SPARKS.size() - 1);
                continue;
            }
            s.x += s.vx;
            s.y += s.vy;
            s.z += s.vz;
        }
    }

    /** The nozzle's mouth and the exhaust direction in the world, with the ship's drawn position. */
    private static void place(Plume p, Vector3d c, Vector3d e) {
        c.set(p.c).fma(p.nozzle(), p.e);
        e.set(p.e);
        if (p.ship != null) {
            Matrix4dc m = p.ship.getRenderTransform().getShipToWorld();
            m.transformPosition(c);
            m.transformDirection(e).normalize();
        }
    }

    /** What is in front of the nozzle: air pressure, water, the free way, the ground's colour. */
    private static void look(ClientLevel level, Plume p, Vector3d c, Vector3d e) {
        p.pressure = AirPressure.at(level, c.y);
        BlockPos mouth = BlockPos.m_274561_(c.x + e.x * 0.3, c.y + e.y * 0.3, c.z + e.z * 0.3);
        p.drowned = level.m_6425_(mouth).m_205070_(FluidTags.f_13131_);
        float target = p.drowned ? 0F : AirPressure.expansion(p.pressure);
        p.expansion = p.looked ? p.expansion + (target - p.expansion) * 0.2F : target;
        p.looked = true;
        int light = LevelRenderer.m_109541_(level, mouth);
        float sky = ((light >> 20) & 15) / 15F * Math.max(0.12F, level.m_104805_(1F));
        p.lit = Math.max(sky, ((light >> 4) & 15) / 15F * 0.8F);
        float reach = p.length(1F) * 1.6F + 1F;
        Vec3 from = new Vec3(c.x + e.x * 0.15, c.y + e.y * 0.15, c.z + e.z * 0.15);
        Vec3 to = from.m_82520_(e.x * reach, e.y * reach, e.z * reach);
        BlockHitResult hit = level.m_45547_(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                p.drowned ? ClipContext.Fluid.NONE : ClipContext.Fluid.ANY, null));
        p.hits = hit.m_6662_() == HitResult.Type.BLOCK;
        if (!p.hits) {
            p.free = 64F;
            p.hitsWater = false;
            return;
        }
        BlockPos at = hit.m_82425_();
        ClientShip other = VSGameUtilsKt.getLoadedShipManagingPos(level, at);
        Vec3 where = hit.m_82450_();
        p.hit.set(where.f_82479_, where.f_82480_, where.f_82481_);
        Direction side = hit.m_82434_();
        p.hitNormal.set(side.m_122429_(), side.m_122430_(), side.m_122431_());
        if (other != null) {
            Matrix4dc m = other.getRenderTransform().getShipToWorld();
            // Valkyrien Skies answers a hit on a ship in either frame, by version: a point far from the ray is the shipyard's
            if (p.hit.distanceSquared(c) > (reach + 4.0) * (reach + 4.0)) {
                m.transformPosition(p.hit);
            }
            m.transformDirection(p.hitNormal).normalize();
        }
        p.free = (float) Math.min(64.0, p.hit.distance(c));
        p.hitsWater = level.m_6425_(at).m_205070_(FluidTags.f_13131_);
        int colour = level.m_8055_(at).m_284242_(level, at).f_283871_;
        p.groundColour = colour == 0 ? 0x9A9AA0 : colour;
    }

    /** This tick's smoke, steam, frost and ground dust; returns how many puffs it used. */
    private static int smoke(ClientLevel level, RandomSource random, Plume p, Vector3d c, Vector3d e, float share) {
        float w = p.power;
        if (w < 0.05F) {
            return 0;
        }
        int used = 0;
        int size = p.size();
        float length = p.length(w);
        Vector3dc sv = p.ship == null ? null : p.ship.getVelocity();
        double vx = sv == null ? 0.0 : sv.x() / 20.0;
        double vy = sv == null ? 0.0 : sv.y() / 20.0;
        double vz = sv == null ? 0.0 : sv.z() / 20.0;
        boolean steam = p.kind.nuclear();
        float free = Math.min(p.free, length);
        // behind the flame: steam of the nuclear engines, thin exhaust of the others, thick smoke in the giants' gas
        if (p.kind != ThrusterKind.AIR && p.pressure > 0.02F && !p.drowned) {
            boolean dense = p.pressure > 1.8F;
            float rate = (steam ? 0.9F : dense ? 0.75F : 0.42F) * (size > 1 ? 2.6F : 1F) * w * share * Math.min(1F, 0.25F + p.pressure);
            int n = (int) rate + (random.m_188501_() < rate - (int) rate ? 1 : 0);
            for (int i = 0; i < n; i++) {
                double t = free * (0.55 + 0.40 * random.m_188500_());
                double o = 0.18 * size * (1.0 + t / length);
                double jx = (random.m_188500_() - 0.5) * o;
                double jy = (random.m_188500_() - 0.5) * o;
                double jz = (random.m_188500_() - 0.5) * o;
                double s = (0.42 + 0.25 * random.m_188500_()) * (0.4 + 0.6 * w) * (dense ? 0.55 : 1.0);
                float grey = steam ? 0.95F : dense ? 0.34F : 0.80F;
                float a = (steam ? 0.36F : dense ? 0.42F : 0.15F) * Math.min(1F, 0.4F + p.pressure);
                ExhaustPuffs.jet(level, c.x + e.x * t + jx, c.y + e.y * t + jy, c.z + e.z * t + jz, e.x * s + jx * 0.12 + vx,
                        e.y * s + jy * 0.12 + vy, e.z * s + jz * 0.12 + vz, (0.35F + 0.25F * random.m_188501_()) * (size > 1 ? 2.4F : 1F),
                        steam ? 3.2F : 2.4F, steam ? 34 : dense ? 40 : 24, grey, grey * (dense ? 0.95F : 1F), grey * (dense ? 0.90F : 1.03F), a);
                used++;
            }
        }
        // steam freezes in vacuum: glitter that keeps flying
        if (steam && p.pressure <= 0.02F && SPARKS.size() < MAX_SPARKS) {
            float rate = (size > 1 ? 5F : 1.4F) * w * share;
            int n = (int) rate + (random.m_188501_() < rate - (int) rate ? 1 : 0);
            for (int i = 0; i < n; i++) {
                Spark s = new Spark();
                double t = length * (0.5 + 0.5 * random.m_188500_());
                double spread = 0.35 * t;
                double jx = (random.m_188500_() - 0.5) * spread;
                double jy = (random.m_188500_() - 0.5) * spread;
                double jz = (random.m_188500_() - 0.5) * spread;
                s.x = c.x + e.x * t + jx;
                s.y = c.y + e.y * t + jy;
                s.z = c.z + e.z * t + jz;
                s.vx = e.x * 0.35 + jx * 0.03 + vx;
                s.vy = e.y * 0.35 + jy * 0.03 + vy;
                s.vz = e.z * 0.35 + jz * 0.03 + vz;
                s.life = 40 + random.m_188503_(50);
                s.phase = random.m_188501_() * 6.283F;
                s.size = 0.05F + 0.07F * random.m_188501_();
                SPARKS.add(s);
            }
        }
        // on the ground (or a deck, or water): what the jet throws up runs outwards
        if (p.hits && p.free < length * 1.25F && p.kind != ThrusterKind.AIR) {
            float push = w * (1F - 0.6F * p.free / (length * 1.25F));
            float rate = (size > 1 ? 4.2F : 1.3F) * push * share;
            int n = (int) rate + (random.m_188501_() < rate - (int) rate ? 1 : 0);
            boolean airless = p.pressure < 0.02F;
            float r = p.hitsWater ? 0.93F : 0.35F + 0.65F * ((p.groundColour >> 16) & 255) / 255F;
            float g = p.hitsWater ? 0.96F : 0.35F + 0.65F * ((p.groundColour >> 8) & 255) / 255F;
            float b = p.hitsWater ? 1.0F : 0.35F + 0.65F * (p.groundColour & 255) / 255F;
            for (int i = 0; i < n; i++) {
                double ang = random.m_188500_() * Math.PI * 2.0;
                // a direction in the plane of the surface
                Vector3d nrm = p.hitNormal;
                double ax = Math.abs(nrm.y) > 0.7 ? 1.0 : 0.0;
                double ay = Math.abs(nrm.y) > 0.7 ? 0.0 : 1.0;
                double tx = nrm.y * 0.0 - nrm.z * ay;
                double ty = nrm.z * ax;
                double tz = nrm.x * ay - nrm.y * ax;
                double tl = Math.max(1.0E-6, Math.sqrt(tx * tx + ty * ty + tz * tz));
                tx /= tl;
                ty /= tl;
                tz /= tl;
                double bx = nrm.y * tz - nrm.z * ty;
                double by = nrm.z * tx - nrm.x * tz;
                double bz = nrm.x * ty - nrm.y * tx;
                double ca = Math.cos(ang);
                double sa = Math.sin(ang);
                double ox = tx * ca + bx * sa;
                double oy = ty * ca + by * sa;
                double oz = tz * ca + bz * sa;
                double s = (0.30 + 0.35 * random.m_188500_()) * push * (size > 1 ? 1.9 : 1.0) * (airless ? 1.6 : 1.0);
                double lift = 0.03 + 0.05 * random.m_188500_();
                double from = 0.4 * size;
                ExhaustPuffs.ground(level, p.hit.x + ox * from + nrm.x * 0.25, p.hit.y + oy * from + nrm.y * 0.25, p.hit.z + oz * from + nrm.z * 0.25,
                        ox * s + nrm.x * lift, oy * s + nrm.y * lift, oz * s + nrm.z * lift, (0.30F + 0.25F * random.m_188501_()) * (size > 1 ? 2.2F : 1F),
                        airless ? 1.6F : 2.6F, airless ? 14 : 26, r, g, b, p.hitsWater ? 0.40F : 0.30F);
                used++;
            }
        }
        return used;
    }

    // ---------------------------------------------------------------- drawing

    /**
     * After Minecraft's clouds, which are drawn over everything that leaves no depth (they cut dark slices out of the flames).
     * With "Fabulous" graphics after the level: the weather has a picture of its own there, where added light turns black.
     * A shader pack keeps the particles' place: it has finished its picture by the end, and draws its clouds itself.
     */
    private static RenderLevelStageEvent.Stage when() {
        return AirEffects.shaderPackInUse() ? RenderLevelStageEvent.Stage.AFTER_PARTICLES
                : Minecraft.m_91085_() ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_WEATHER;
    }

    /**
     * The camera's rotation in the frame being drawn. The event of the last stage, AFTER_LEVEL, does not carry it: Forge
     * hands out the stack of the projection there, and flames drawn with that stood beside their engines, or nowhere in
     * sight. So it is kept from the particles' stage, which every frame has just before.
     */
    static final Matrix4f VIEW = new Matrix4f();

    static void draw(RenderLevelStageEvent event) {
        if (PLUMES.isEmpty() && SPARKS.isEmpty() && PlumeLight.isEmpty()) {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            VIEW.set(event.getPoseStack().m_85850_().m_252922_());   // last().pose()
        }
        if (event.getStage() != when()) {
            return;
        }
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        if (level == null || level != world.get()) {
            return;
        }
        long t0 = System.nanoTime();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            bons.spaceprogram.compat.client.WorldPicture.depth();
        }
        try {
            render(event);
        } catch (RuntimeException | LinkageError e) {
            Glow.end();
            fail(e);
        }
        frames++;
        nanos += System.nanoTime() - t0;
    }

    private static void render(RenderLevelStageEvent event) {
        Vec3 cam = event.getCamera().m_90583_();
        float pt = event.getPartialTick();
        float time = now + pt;
        Vector3d c = new Vector3d();
        Vector3d e = new Vector3d();
        ORDER.clear();
        for (Plume p : PLUMES.values()) {
            place(p, c, e);
            p.x = (float) (c.x - cam.f_82479_);
            p.y = (float) (c.y - cam.f_82480_);
            p.z = (float) (c.z - cam.f_82481_);
            p.ex = (float) e.x;
            p.ey = (float) e.y;
            p.ez = (float) e.z;
            p.distance = (float) Math.sqrt(p.x * p.x + p.y * p.y + p.z * p.z);
            ORDER.add(p);
        }
        ORDER.sort((a, b) -> Float.compare(a.distance, b.distance));
        // under a shader pack the eyes program raises colours to the power 1.5 and adds bloom: the faint parts need more there
        boolean pack = AirEffects.shaderPackInUse();
        PlumeLight.draw(cam, pt, time, pack);
        if (ORDER.isEmpty() && SPARKS.isEmpty()) {
            return;
        }
        int n = ORDER.size();
        Glow.begin(VIEW, Glow.JET, false);
        for (int i = 0; i < n; i++) {
            Plume p = ORDER.get(i);
            float w = p.shown(pt);
            if (p.distance > 220F || i >= 160) {
                break;
            }
            float[] col = sheath(p.kind);
            float gain = whisper(w) * (0.45F + 0.55F * w) * (1F - 0.72F * p.expansion) * (1F + 0.8F * p.ignite) * (p.kind == ThrusterKind.AIR ? p.lit : 1F)
                    * (p.drowned ? 0.6F : 1F) * (pack ? 1.20F : 0.85F);
            strip(p, w, time * 1.15F, gain, col, 1F, 1F, i < 24);
        }
        Glow.end();
        Glow.begin(VIEW, Glow.CORE, false);
        for (int i = 0; i < n; i++) {
            Plume p = ORDER.get(i);
            if (p.distance > 160F || i >= 96) {
                break;
            }
            if (p.kind == ThrusterKind.AIR || p.drowned) {
                continue;
            }
            float w = p.shown(pt);
            float[] col = core(p.kind);
            float gain = whisper(w) * (0.30F + 0.70F * w) * Math.max(0F, 1F - 1.35F * p.expansion) * (p.pressure > 1.8F ? 0.55F : 1F) * (pack ? 1.0F : 0.95F);
            if (gain > 0.02F) {
                // the cells stretch as the air thins and as the engine opens up
                strip(p, w, time * 0.9F, gain, col, 0.92F, 0.80F, i < 24);
            }
        }
        Glow.end();
        boolean bells = false;
        for (int i = 0; i < n && i < 72; i++) {
            Plume p = ORDER.get(i);
            float open = smooth(0.22F, 0.85F, p.expansion);
            if (open < 0.02F || p.distance > 200F) {
                continue;
            }
            if (!bells) {
                Glow.begin(VIEW, Glow.STREAKS, false);
                bells = true;
            }
            float w = p.shown(pt);
            float[] col = bell(p.kind);
            float gain = whisper(w) * open * (0.35F + 0.65F * w) * (1F + p.ignite) * (p.kind == ThrusterKind.AIR ? 0.5F * p.lit : 1F) * (pack ? 1.25F : 0.80F);
            boolean fine = i < 14 && p.distance < 90F;
            bellShell(p, w, time, 1.0F, 0.42F * gain, col, fine, pack);
            if (fine) {
                bellShell(p, w, time * 1.3F + 40F, 0.55F, 0.62F * gain, col, true, pack);
            }
        }
        if (bells) {
            Glow.end();
        }
        // the hot mouth, and the light one sees looking up the flame (a strip on edge shows nothing)
        Glow.begin(VIEW, Glow.SOFT, false);
        for (int i = 0; i < n && i < 160; i++) {
            Plume p = ORDER.get(i);
            if (p.distance > 220F) {
                break;
            }
            glows(p, p.shown(pt), pack);
        }
        Glow.end();
        boolean splash = false;
        for (int i = 0; i < n && i < 96; i++) {
            Plume p = ORDER.get(i);
            float w = p.shown(pt);
            float length = p.length(w);
            if (!p.hits || p.free > length || p.kind == ThrusterKind.AIR || p.distance > 160F) {
                continue;
            }
            if (!splash) {
                Glow.begin(VIEW, Glow.SPLASH, false);
                splash = true;
            }
            splash(p, w, 1F - p.free / length, cam, time, pack);
        }
        if (splash) {
            Glow.end();
        }
        stars(n, pt, time, cam, pack);
    }

    /** The jet's colour, its hot core's, and its bell's. */
    private static float[] sheath(ThrusterKind kind) {
        return switch (kind) {
            case POWERFUL -> SHEATH_BLUE;
            case CREATIVE -> SHEATH_ROSE;
            case NUCLEAR, HEAVY_NUCLEAR -> SHEATH_CYAN;
            case AIR -> SHEATH_COLD;
        };
    }

    private static float[] core(ThrusterKind kind) {
        return switch (kind) {
            case CREATIVE -> CORE_ROSE;
            case NUCLEAR, HEAVY_NUCLEAR -> CORE_CYAN;
            default -> CORE_WARM;
        };
    }

    private static float[] bell(ThrusterKind kind) {
        return switch (kind) {
            case CREATIVE -> BELL_ROSE;
            case NUCLEAR, HEAVY_NUCLEAR -> BELL_CYAN;
            case AIR -> SHEATH_COLD;
            default -> BELL_VIOLET;
        };
    }

    private static final float[] SHEATH_BLUE = {0.27F, 0.42F, 1.00F};
    private static final float[] SHEATH_ROSE = {1.00F, 0.24F, 0.50F};
    private static final float[] SHEATH_CYAN = {0.22F, 0.66F, 0.95F};
    private static final float[] SHEATH_COLD = {0.42F, 0.46F, 0.52F};
    private static final float[] CORE_WARM = {1.00F, 0.90F, 0.78F};
    private static final float[] CORE_ROSE = {1.00F, 0.80F, 0.84F};
    private static final float[] CORE_CYAN = {0.80F, 0.97F, 1.00F};
    private static final float[] BELL_VIOLET = {0.47F, 0.36F, 0.98F};
    private static final float[] BELL_ROSE = {0.92F, 0.30F, 0.70F};
    private static final float[] BELL_CYAN = {0.30F, 0.60F, 0.95F};

    /** Below the weakest redstone signal's power a flame grows faint: the helm holds a ship with a few percent of its side engines. */
    static float whisper(float w) {
        return Math.min(1F, 16F * w);
    }

    private static float smooth(float a, float b, float v) {
        float t = Math.max(0F, Math.min(1F, (v - a) / (b - a)));
        return t * t * (3F - 2F * t);
    }

    /** sin of the angle between the exhaust and the line of sight at a point of the flame. */
    private static float across(Plume p, float t) {
        float mx = p.x + p.ex * t;
        float my = p.y + p.ey * t;
        float mz = p.z + p.ez * t;
        float d = Math.max(1.0E-3F, (float) Math.sqrt(mx * mx + my * my + mz * mz));
        float cos = (mx * p.ex + my * p.ey + mz * p.ez) / d;
        return (float) Math.sqrt(Math.max(0F, 1F - cos * cos));
    }

    /**
     * A strip along the exhaust, turned to the camera, showing one of the looping textures (two frames blended when near).
     * Cut where something stands in the way.
     */
    private static void strip(Plume p, float w, float t, float gain, float[] col, float lengthScale, float widthScale, boolean blend) {
        float length = p.length(w) * lengthScale;
        float half = p.halfWidth(w) * widthScale;
        float cut = Math.min(1F, p.free / length);
        float sin = across(p, length * 0.4F);
        float side = smooth(0.05F, 0.32F, sin);
        if (side <= 0F || gain <= 0F) {
            return;
        }
        gain *= side * Math.min(1.6F, 1F / Math.max(0.3F, sin));   // one looks through more flame along it
        float phase = t + (p.key * 31 & 63) * 0.37F;
        int f0 = Math.floorMod((int) Math.floor(phase), FRAMES);
        float mix = blend ? phase - (float) Math.floor(phase) : 0F;
        band(p, length, half, cut, f0, gain * (1F - mix), col);
        if (mix > 0.02F) {
            band(p, length, half, cut, (f0 + 1) % FRAMES, gain * mix, col);
        }
    }

    private static void band(Plume p, float length, float half, float cut, int frame, float gain, float[] col) {
        float r = col[0] * gain;
        float g = col[1] * gain;
        float b = col[2] * gain;
        float v0 = (frame + 0.012F) / FRAMES;
        float v1 = (frame + 0.988F) / FRAMES;
        int parts = 3;
        float px = 0F;
        float py = 0F;
        float pz = 0F;
        float sx = 0F;
        float sy = 0F;
        float sz = 0F;
        float pu = 0F;
        for (int i = 0; i <= parts; i++) {
            float s = cut * i / parts;
            float x = p.x + p.ex * length * s;
            float y = p.y + p.ey * length * s;
            float z = p.z + p.ez * length * s;
            // across the flame and the line of sight
            float cx = p.ey * z - p.ez * y;
            float cy = p.ez * x - p.ex * z;
            float cz = p.ex * y - p.ey * x;
            float cl = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
            float k = cl < 1.0E-4F ? 0F : half / cl;
            cx *= k;
            cy *= k;
            cz *= k;
            if (i > 0) {
                Glow.v(px - sx, py - sy, pz - sz, pu, v1, r, g, b);
                Glow.v(px + sx, py + sy, pz + sz, pu, v0, r, g, b);
                Glow.v(x + cx, y + cy, z + cz, s, v0, r, g, b);
                Glow.v(x - cx, y - cy, z - cz, s, v1, r, g, b);
                Glow.quads++;
            }
            px = x;
            py = y;
            pz = z;
            sx = cx;
            sy = cy;
            sz = cz;
            pu = s;
        }
    }

    /**
     * The vacuum plume: a flared surface of revolution around the exhaust. Each corner's light goes with how squarely the
     * eye looks through it, which is what a body of thin glowing gas shows (thickest in the middle, no hard rim), fades
     * along the plume, and carries the streak texture outwards.
     */
    private static void bellShell(Plume p, float w, float time, float scale, float gain, float[] col, boolean fine, boolean pack) {
        int segs = fine ? BELL_SEGMENTS : BELL_SEGMENTS / 2;
        int step = BELL_SEGMENTS / segs;
        int rings = fine ? BELL_RINGS : 4;
        float size = p.size() > 1 ? 2.7F : p.kind == ThrusterKind.AIR ? 0.45F : 1F;
        float length = 9.0F * size * (0.45F + 0.55F * w) * (scale < 0.8F ? 1.15F : 1F);
        float r0 = (p.size() > 1 ? 1.05F : 0.26F) * (scale < 0.8F ? 0.6F : 1F);
        float r1 = 4.3F * size * scale * (0.6F + 0.4F * w) * (0.35F + 0.65F * p.expansion);
        // two directions across the exhaust
        float hx = Math.abs(p.ey) < 0.9F ? 0F : 1F;
        float hy = Math.abs(p.ey) < 0.9F ? 1F : 0F;
        float ax = -p.ez * hy;
        float ay = p.ez * hx;
        float az = p.ex * hy - p.ey * hx;
        float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= al;
        ay /= al;
        az /= al;
        float bx = p.ey * az - p.ez * ay;
        float by = p.ez * ax - p.ex * az;
        float bz = p.ex * ay - p.ey * ax;
        float roll = time * 0.0035F + (p.key & 15) * 0.13F;
        int used = 0;
        for (int j = 0; j <= rings; j++) {
            float s = (float) j / rings;
            float out = length * (float) Math.pow(s, 1.18);
            float rad = r0 + r1 * (float) Math.pow(s, 0.74);
            boolean last = out > p.free;
            if (last) {
                out = p.free;
            }
            // the surface leans outwards: its normal leans back toward the engine by the same angle
            float slope = r1 * 0.74F * (float) Math.pow(Math.max(s, 0.05F), -0.26) / Math.max(0.2F, length * 1.18F * (float) Math.pow(Math.max(s, 0.05F), 0.18));
            float nl = (float) Math.sqrt(1F + slope * slope);
            float nr = 1F / nl;
            float ne = -slope / nl;
            float along = (float) Math.pow(1F - s, 1.7) * (0.55F + 0.45F * smooth(0F, 0.12F, s)) + 0.10F * (1F - s);
            float hot = (float) Math.exp(-s * 7.0);
            for (int i = 0; i <= segs; i++) {
                float cs = COS[i * step];
                float sn = SIN[i * step];
                float rx = ax * cs + bx * sn;
                float ry = ay * cs + by * sn;
                float rz = az * cs + bz * sn;
                float[] q = GRID[j * (BELL_SEGMENTS + 1) + i];
                q[0] = p.x + p.ex * out + rx * rad;
                q[1] = p.y + p.ey * out + ry * rad;
                q[2] = p.z + p.ez * out + rz * rad;
                float nx = rx * nr + p.ex * ne;
                float ny = ry * nr + p.ey * ne;
                float nz = rz * nr + p.ez * ne;
                float d = Math.max(0.05F, (float) Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2]));
                float face = Math.abs(nx * q[0] + ny * q[1] + nz * q[2]) / d;
                float near = Math.min(1F, d / 2.5F);   // the camera inside the gas: no wall of light across the screen
                float light = gain * along * (float) Math.pow(face, 1.25) * near;
                if (pack) {
                    light = 0.55F * light + 0.34F * (float) Math.sqrt(light);   // lifts the faint rim, leaves the bright middle
                }
                q[3] = (float) i / segs + roll;
                q[4] = s * 0.55F - time * 0.045F;
                q[5] = light * (col[0] + (1F - col[0]) * hot);
                q[6] = light * (col[1] + (1F - col[1]) * hot);
                q[7] = light * (col[2] + (1F - col[2]) * hot);
            }
            used = j;
            if (last) {
                break;
            }
        }
        for (int j = 0; j < used; j++) {
            for (int i = 0; i < segs; i++) {
                float[] q00 = GRID[j * (BELL_SEGMENTS + 1) + i];
                float[] q01 = GRID[j * (BELL_SEGMENTS + 1) + i + 1];
                float[] q10 = GRID[(j + 1) * (BELL_SEGMENTS + 1) + i];
                float[] q11 = GRID[(j + 1) * (BELL_SEGMENTS + 1) + i + 1];
                corner(q00);
                corner(q01);
                corner(q11);
                corner(q10);
                Glow.quads++;
            }
        }
    }

    private static void corner(float[] q) {
        Glow.v(q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7]);
    }

    private static void glows(Plume p, float w, boolean pack) {
        float[] s = sheath(p.kind);
        float[] k = core(p.kind);
        int size = p.size();
        float lit = p.kind == ThrusterKind.AIR ? 0.35F * p.lit : 1F;
        float open = p.expansion;
        // the mouth: white-hot, its halo in the flame's colour
        float mouth = whisper(w) * (0.35F + 0.65F * w) * lit * (1F + 0.9F * p.ignite) * (p.drowned ? 0.5F : 1F) * (pack ? 0.95F : 0.8F);
        float h = 0.55F * size * (1F + 0.35F * open);
        Glow.facing(p.x, p.y, p.z, h, k[0] * mouth * 0.75F, k[1] * mouth * 0.75F, k[2] * mouth * 0.75F);
        Glow.facing(p.x, p.y, p.z, h * 2.6F, s[0] * mouth * 0.30F, s[1] * mouth * 0.30F, s[2] * mouth * 0.30F);
        // looking along the flame: discs of light down its length, as strong as the strip is thin
        float length = p.length(w);
        float end = 1F - smooth(0.18F, 0.62F, across(p, length * 0.4F));
        if (end <= 0F) {
            return;
        }
        float half = p.halfWidth(w);
        int discs = 6;
        for (int i = 1; i <= discs; i++) {
            float t = (float) i / discs;
            float at = length * t * 0.85F;
            if (at > p.free) {
                break;
            }
            float x = p.x + p.ex * at;
            float y = p.y + p.ey * at;
            float z = p.z + p.ez * at;
            float d = (float) Math.sqrt(x * x + y * y + z * z);
            float a = end * mouth * 0.34F * (1F - t) * (1F - 0.6F * open) * Math.min(1F, d / (half * 1.5F));
            float r = half * (0.38F + 0.55F * t);
            Glow.facing(x, y, z, r * 1.35F, s[0] * a, s[1] * a, s[2] * a);
        }
    }

    /** The flame spread out on what it hits. */
    private static void splash(Plume p, float w, float strength, Vec3 cam, float time, boolean pack) {
        Vector3d n = p.hitNormal;
        float nx = (float) n.x;
        float ny = (float) n.y;
        float nz = (float) n.z;
        float x = (float) (p.hit.x - cam.f_82479_) + nx * 0.06F;
        float y = (float) (p.hit.y - cam.f_82480_) + ny * 0.06F;
        float z = (float) (p.hit.z - cam.f_82481_) + nz * 0.06F;
        float hx = Math.abs(ny) < 0.9F ? 0F : 1F;
        float hy = Math.abs(ny) < 0.9F ? 1F : 0F;
        float ax = -nz * hy;
        float ay = nz * hx;
        float az = nx * hy - ny * hx;
        float al = Math.max(1.0E-4F, (float) Math.sqrt(ax * ax + ay * ay + az * az));
        ax /= al;
        ay /= al;
        az /= al;
        float bx = ny * az - nz * ay;
        float by = nz * ax - nx * az;
        float bz = nx * ay - ny * ax;
        float half = p.halfWidth(w) * (1.5F + 1.6F * strength) * (0.94F + 0.06F * (float) Math.sin(time * 1.7F + (p.key & 7)));
        float turn = time * 0.11F + (p.key & 31);
        float c = (float) Math.cos(turn) * half;
        float s = (float) Math.sin(turn) * half;
        float gain = whisper(w) * (0.30F + 0.70F * w) * smooth(0F, 0.25F, strength) * (pack ? 0.95F : 0.75F);
        float[] col = sheath(p.kind);
        float[] hot = core(p.kind);
        float r = (col[0] * 0.7F + hot[0] * 0.3F) * gain;
        float g = (col[1] * 0.7F + hot[1] * 0.3F) * gain;
        float b = (col[2] * 0.7F + hot[2] * 0.3F) * gain;
        Glow.plane(x, y, z, ax * c + bx * s, ay * c + by * s, az * c + bz * s, bx * c - ax * s, by * c - ay * s, bz * c - az * s, r, g, b);
    }

    /** Far engines as hard points that never shrink away, and the frost of the steam engines. */
    private static void stars(int n, float pt, float time, Vec3 cam, boolean pack) {
        boolean open = false;
        for (int i = 0; i < n && i < 400; i++) {
            Plume p = ORDER.get(i);
            float far = smooth(34F, 90F, p.distance);
            if (far <= 0F || p.kind == ThrusterKind.AIR) {
                continue;
            }
            if (!open) {
                Glow.begin(VIEW, Glow.STAR, false);
                open = true;
            }
            float w = p.shown(pt);
            // brightest looking into the nozzle, still a point from the side
            float into = -(p.x * p.ex + p.y * p.ey + p.z * p.ez) / Math.max(1F, p.distance);
            float seen = 0.65F + 0.35F * smooth(-0.3F, 0.8F, into);
            float h = Math.max(0.8F * p.size(), p.distance * (0.050F + 0.016F * (p.size() - 1))) * (0.55F + 0.45F * w) * (0.75F + 0.25F * seen);
            float twinkle = 0.94F + 0.06F * (float) Math.sin(time * 2.3F + (p.key & 63));
            float a = whisper(w) * far * seen * (0.4F + 0.6F * w) * twinkle * (pack ? 1.0F : 0.9F);
            float[] s = sheath(p.kind);
            float x = p.x + p.ex * 0.6F * p.size();
            float y = p.y + p.ey * 0.6F * p.size();
            float z = p.z + p.ez * 0.6F * p.size();
            Glow.facing(x, y, z, h, (0.45F + 0.55F * s[0]) * a, (0.45F + 0.55F * s[1]) * a, (0.45F + 0.55F * s[2]) * a);
            Glow.facing(x, y, z, h * 0.38F, a, a, a);   // its white-hot point
        }
        for (Spark s : SPARKS) {
            float x = (float) (s.x + s.vx * pt - cam.f_82479_);
            float y = (float) (s.y + s.vy * pt - cam.f_82480_);
            float z = (float) (s.z + s.vz * pt - cam.f_82481_);
            if (x * x + y * y + z * z > 90F * 90F) {
                continue;
            }
            if (!open) {
                Glow.begin(VIEW, Glow.STAR, false);
                open = true;
            }
            float age = (s.age + pt) / s.life;
            float glint = (float) Math.pow(0.5 + 0.5 * Math.sin(s.phase + time * 0.55F), 6.0);
            float a = (0.12F + 0.88F * glint) * smooth(0F, 0.12F, age) * (1F - smooth(0.6F, 1F, age));
            Glow.facing(x, y, z, s.size * 3.2F, 0.85F * a, 0.95F * a, a);
        }
        if (open) {
            Glow.end();
        }
    }
}
