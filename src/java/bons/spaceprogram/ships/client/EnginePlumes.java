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
 *
 * <p>2.15.0: the inside of a nuclear engine's nozzle glows with its heat, long after the flame has gone ({@link #hot}, ND4);
 * in Overdrive its flame is longer and white-gold (ND7).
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
    private static final Long2ObjectOpenHashMap<Hot> HOT = new Long2ObjectOpenHashMap<>();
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

    /** 2.17.0: what each engine's flame looks like (until 2.16 these numbers stood in a switch each). */
    enum Style {
        /** Cold gas: lit by the day, no glowing core, no light of its own. */
        AIR(3.0F, 0.75F, 0.45F, 0.55F, true, false, 0F, 0F, 0F, SHEATH_COLD, CORE_WARM, SHEATH_COLD),
        PUFF(2.1F, 0.40F, 0.22F, 0.24F, true, false, 0F, 0F, 0F, SHEATH_COLD, CORE_WARM, SHEATH_COLD),
        HYDROGEN(7.0F, 1.05F, 1F, 0.55F, false, false, 0.42F, 0.80F, 0.15F, SHEATH_BLUE, CORE_WARM, BELL_VIOLET),
        CREATIVE(6.0F, 1.05F, 1F, 0.55F, false, false, 0.42F, 0.80F, 0.15F, SHEATH_ROSE, CORE_ROSE, BELL_ROSE),
        NUCLEAR(24.0F, 3.3F, 2.7F, 1.65F, false, true, 0.9F, 0.95F, 0.36F, SHEATH_CYAN, CORE_CYAN, BELL_CYAN),
        /** Kerosene and oxygen: a yellow flame with a sooty tail. */
        KEROSENE(8.5F, 1.15F, 1F, 0.60F, false, false, 0.60F, 0.52F, 0.20F, SHEATH_ORANGE, CORE_YELLOW, BELL_AMBER),
        /** A jet engine's afterburner: short and blue with a warm heart. */
        AFTERBURNER(4.6F, 0.80F, 0.6F, 0.50F, false, false, 0.30F, 0.70F, 0.10F, SHEATH_DUSK, CORE_WARM, BELL_AMBER),
        /** Solid propellant: the brightest of all, and a wall of white smoke. */
        SOLID(9.5F, 1.35F, 1F, 0.75F, false, false, 1.30F, 0.90F, 0.46F, SHEATH_ORANGE, CORE_WHITE, BELL_AMBER),
        HEAVY_HYDROGEN(20.0F, 3.0F, 2.7F, 1.65F, false, true, 0.60F, 0.96F, 0.26F, SHEATH_BLUE, CORE_WARM, BELL_VIOLET);

        /** The visible length at full power, half the width of its strip, the size of its vacuum bell and of its mouth, blocks. */
        final float length;
        final float half;
        final float bellSize;
        final float mouth;
        final boolean cold;
        /** Its exhaust is water: frost in vacuum. */
        final boolean frost;
        /** The smoke or steam behind it: puffs a tick, brightness, opacity. */
        final float smoke;
        final float grey;
        final float alpha;
        final float[] sheath;
        final float[] core;
        final float[] bell;

        Style(float length, float half, float bellSize, float mouth, boolean cold, boolean frost, float smoke, float grey, float alpha,
                float[] sheath, float[] core, float[] bell) {
            this.length = length;
            this.half = half;
            this.bellSize = bellSize;
            this.mouth = mouth;
            this.cold = cold;
            this.frost = frost;
            this.smoke = smoke;
            this.grey = grey;
            this.alpha = alpha;
            this.sheath = sheath;
            this.core = core;
            this.bell = bell;
        }

        static Style of(ThrusterKind kind) {
            return switch (kind) {
                case AIR -> AIR;
                case POWERFUL -> HYDROGEN;
                case CREATIVE -> CREATIVE;
                case HEAVY_NUCLEAR -> NUCLEAR;
                case LAUNCH -> KEROSENE;
                case JET -> AFTERBURNER;
                case SOLID -> SOLID;
                case HEAVY_ROCKET -> HEAVY_HYDROGEN;
                case MANEUVERING -> PUFF;
            };
        }
    }

    /** One engine's flame. */
    static final class Plume {
        final long key;
        /** The block it comes out of (packed): the four jets of a maneuvering thruster share one, their keys differ. */
        final long pos;
        ThrusterKind kind;
        Style style = Style.HYDROGEN;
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
        /** 2.15.0 (ND7): oxygen burns in it (0..1). */
        boolean overdrive;
        float gold;

        Plume(long key, long pos) {
            this.key = key;
            this.pos = pos;
        }

        int size() {
            return kind.size();
        }

        float shown(float pt) {
            return powerO + (power - powerO) * pt;
        }

        /** The visible length at full freedom, blocks. */
        float length(float p) {
            float base = style.length;
            float thick = pressure > 1.4F ? 1F / (1F + 0.22F * (pressure - 1.4F)) : 1F;   // thick gas stops a jet sooner
            float wet = drowned ? 0.35F : 1F;
            return base * (0.35F + 0.65F * p) * (1F + 0.55F * expansion) * thick * wet * (1F + 0.35F * gold);
        }

        /** Half the width of the jet's strip (its texture holds the widened tail), blocks. */
        float halfWidth(float p) {
            float base = style.half;
            return base * (0.75F + 0.25F * p) * (1F + 1.1F * expansion);
        }

        /** Where the flame starts, blocks out from the thruster's centre. */
        float nozzle() {
            return kind.size() * 0.5F - 0.12F;
        }
    }

    /** 2.15.0 (ND4): the inside of a nozzle that is hot. */
    private static final class Hot {
        final Vector3d c = new Vector3d();
        Direction exhaust;
        ClientShip ship;
        ThrusterKind kind;
        float heat;
        float heatO;
        long seen;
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
    static void fire(ClientLevel level, BlockPos pos, Direction exhaust, ThrusterKind kind, float power, boolean overdrive) {
        fire(level, pos.m_121878_(), pos, exhaust, kind, power, overdrive);
    }

    /** 2.17.0 (EN2): one of the four jets of a maneuvering thruster whose back is on the hull against {@code facing}. */
    static void jet(ClientLevel level, BlockPos pos, Direction facing, Direction exhaust, float power) {
        long key = pos.m_121878_() ^ (exhaust.ordinal() + 1) * 0x9E3779B97F4A7C15L;
        Plume p = fire(level, key, pos, exhaust, ThrusterKind.MANEUVERING, power, false);
        double low = -1.5 / 16.0;   // its nozzles sit a little below the middle of the block, towards the hull
        p.c.add(facing.m_122429_() * low, facing.m_122430_() * low, facing.m_122431_() * low);
    }

    private static Plume fire(ClientLevel level, long key, BlockPos pos, Direction exhaust, ThrusterKind kind, float power, boolean overdrive) {
        if (level != world.get()) {
            clear();
            world = new WeakReference<>(level);
        }
        Plume p = PLUMES.get(key);
        if (p == null) {
            p = new Plume(key, pos.m_121878_());
            PLUMES.put(key, p);
            fired++;
            peak = Math.max(peak, PLUMES.size());
        }
        p.kind = kind;
        p.style = Style.of(kind);
        p.target = Math.min(1F, Math.max(0F, power));
        p.lastFired = now;
        p.overdrive = overdrive;
        if (kind.size() > 1) {
            p.c.set(ThrusterShape.centre(pos, level.m_8055_(pos)));
        } else {
            p.c.set(pos.m_123341_() + 0.5, pos.m_123342_() + 0.5, pos.m_123343_() + 0.5);
        }
        p.e.set(exhaust.m_122429_(), exhaust.m_122430_(), exhaust.m_122431_());
        p.ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        return p;
    }

    /** 2.15.0 (ND4): one client tick of a hot nozzle (from its block entity's client tick). */
    static void hot(ClientLevel level, BlockPos pos, Direction exhaust, ThrusterKind kind, float heat) {
        if (level != world.get()) {
            clear();
            world = new WeakReference<>(level);
        }
        Hot h = HOT.get(pos.m_121878_());
        if (h == null) {
            h = new Hot();
            HOT.put(pos.m_121878_(), h);
            h.heat = heat;
        }
        h.heatO = h.heat;
        h.heat = heat;
        h.kind = kind;
        h.exhaust = exhaust;
        h.seen = now;
        h.c.set(pos.m_123341_() + 0.5, pos.m_123342_() + 0.5, pos.m_123343_() + 0.5);   // the core is the middle of a big engine too
        h.ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
    }

    private static void clear() {
        PLUMES.clear();
        HOT.clear();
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
            if (!PLUMES.isEmpty() || !SPARKS.isEmpty() || !HOT.isEmpty() || !PlumeLight.isEmpty()) {
                clear();
            }
            return;
        }
        if (!HOT.isEmpty()) {
            HOT.values().removeIf(h -> now - h.seen > 2);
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
            p.gold += ((p.overdrive && firing ? 1F : 0F) - p.gold) * 0.18F;
            if (!firing && p.power < 0.02F) {
                it.remove();
                continue;
            }
            if (!firing && p.ship != null) {
                long was = p.ship.getId();
                p.ship = VSGameUtilsKt.getLoadedShipManagingPos(level, BlockPos.m_122022_(p.pos));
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
        boolean thick = p.kind == ThrusterKind.SOLID;   // its smoke stays behind it for a while
        float free = Math.min(p.free, length);
        // behind the flame: steam of the nuclear engines, thin exhaust of the others, thick smoke in the giants' gas
        if (!p.style.cold && p.pressure > 0.02F && !p.drowned) {
            boolean dense = p.pressure > 1.8F;
            float rate = (steam ? 0.9F : dense ? Math.max(0.75F, p.style.smoke) : p.style.smoke) * (size > 1 ? 2.6F : 1F) * w * share * Math.min(1F, 0.25F + p.pressure);
            int n = (int) rate + (random.m_188501_() < rate - (int) rate ? 1 : 0);
            for (int i = 0; i < n; i++) {
                double t = free * (0.55 + 0.40 * random.m_188500_());
                double o = 0.18 * size * (1.0 + t / length);
                double jx = (random.m_188500_() - 0.5) * o;
                double jy = (random.m_188500_() - 0.5) * o;
                double jz = (random.m_188500_() - 0.5) * o;
                double s = (0.42 + 0.25 * random.m_188500_()) * (0.4 + 0.6 * w) * (dense ? 0.55 : 1.0);
                float grey = steam ? 0.95F : dense ? 0.34F : p.style.grey;
                float a = (steam ? 0.36F : dense ? 0.42F : p.style.alpha) * Math.min(1F, 0.4F + p.pressure);
                ExhaustPuffs.jet(level, c.x + e.x * t + jx, c.y + e.y * t + jy, c.z + e.z * t + jz, e.x * s + jx * 0.12 + vx,
                        e.y * s + jy * 0.12 + vy, e.z * s + jz * 0.12 + vz, (0.35F + 0.25F * random.m_188501_()) * (size > 1 ? 2.4F : 1F),
                        steam || thick ? 3.2F : 2.4F, steam ? 34 : dense ? 40 : thick ? 55 : 24, grey, grey * (dense ? 0.95F : 1F), grey * (dense ? 0.90F : 1.03F), a);
                used++;
            }
        }
        // steam freezes in vacuum: glitter that keeps flying
        if (p.style.frost && p.pressure <= 0.02F && SPARKS.size() < MAX_SPARKS) {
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
        if (p.hits && p.free < length * 1.25F && !p.style.cold) {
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
        if (PLUMES.isEmpty() && SPARKS.isEmpty() && HOT.isEmpty() && PlumeLight.isEmpty()) {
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
        if (!HOT.isEmpty()) {
            nozzles(cam, pt, pack);
        }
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
            float[] col = sheath(p);
            float gain = whisper(w) * (0.45F + 0.55F * w) * (1F - 0.72F * p.expansion) * (1F + 0.8F * p.ignite) * (p.style.cold ? p.lit : 1F)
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
            if (p.style.cold || p.drowned) {
                continue;
            }
            float w = p.shown(pt);
            float[] col = core(p);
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
            float[] col = bell(p);
            float gain = whisper(w) * open * (0.35F + 0.65F * w) * (1F + p.ignite) * (p.style.cold ? 0.5F * p.lit : 1F) * (pack ? 1.25F : 0.80F);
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
            if (!p.hits || p.free > length || p.style.cold || p.distance > 160F) {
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

    /**
     * 2.15.0 (ND4): the insides of the bells, as tools/thruster_art.py builds them, from the mouth to the throat: half the
     * opening and the depth where each step ends, pixels.
     */
    private static final float[][] BELL_1 = {{4F, 3F}, {2.5F, 5F}, {2F, 8.5F}};
    private static final float[][] BELL_3 = {{21F, 4F}, {16F, 9F}, {12F, 15F}, {8F, 19F}, {6F, 26F}};
    private static final double HOT_SEEN = 96.0;

    /** Each hot nozzle: light on its walls and steps, dull red near the mouth and up to white-hot at the throat. */
    private static void nozzles(Vec3 cam, float pt, boolean pack) {
        Vector3d c = new Vector3d();
        Vector3d e = new Vector3d();
        Vector3d a = new Vector3d();
        Vector3d b = new Vector3d();
        boolean open = false;
        int drawn = 0;
        for (Hot h : HOT.values()) {
            float heat = h.heatO + (h.heat - h.heatO) * pt;
            Direction x = h.exhaust;
            boolean big = h.kind.size() > 1;
            c.set(h.c).add(x.m_122429_() * 0.5 * h.kind.size(), x.m_122430_() * 0.5 * h.kind.size(), x.m_122431_() * 0.5 * h.kind.size());
            e.set(x.m_122429_(), x.m_122430_(), x.m_122431_());
            a.set(Math.abs(e.x) > 0.5 ? 0.0 : 1.0, Math.abs(e.x) > 0.5 ? 1.0 : 0.0, 0.0);
            e.cross(a, b);
            if (h.ship != null) {
                Matrix4dc m = h.ship.getRenderTransform().getShipToWorld();
                m.transformPosition(c);
                m.transformDirection(e);   // with the ship's scale, so that the light stays on the walls
                m.transformDirection(a);
                m.transformDirection(b);
            }
            c.sub(cam.f_82479_, cam.f_82480_, cam.f_82481_);
            // from behind nothing of it can be seen
            if (heat < 0.02F || c.dot(e) > 0.0 || c.length() > (big ? HOT_SEEN : 0.5 * HOT_SEEN) || ++drawn > 64) {
                continue;
            }
            if (!open) {
                Glow.begin(VIEW, Glow.SOFT, false);
                open = true;
            }
            float[][] steps = big ? BELL_3 : BELL_1;
            float deep = steps[steps.length - 1][1];
            float gain = pack ? 1.0F : 0.85F;
            float from = 0F;
            for (int i = 0; i < steps.length; i++) {
                float half = steps[i][0] - 0.12F;
                float to = steps[i][1];
                float[] near = ember(heat * (0.30F + 0.70F * from / deep), gain);
                float[] far = ember(heat * (0.30F + 0.70F * to / deep), gain);
                for (int s = 0; s < 4; s++) {
                    // a wall: its corners run along the opening's edge s, from the mouth's side to the throat's
                    float u0 = s == 0 || s == 3 ? -half : half;
                    float v0 = s < 2 ? -half : half;
                    float u1 = s < 2 ? half : -half;
                    float v1 = s == 0 || s == 3 ? -half : half;
                    at(c, a, b, e, u0, v0, from, near);
                    at(c, a, b, e, u1, v1, from, near);
                    at(c, a, b, e, u1, v1, to - 0.12F, far);
                    at(c, a, b, e, u0, v0, to - 0.12F, far);
                    Glow.quads++;
                }
                float in = i + 1 < steps.length ? steps[i + 1][0] : 0F;
                float d = to - 0.12F;
                if (in > 0F) {   // the step to the next, narrower ring
                    sheet(c, a, b, e, -half, -half, half, -in, d, far);
                    sheet(c, a, b, e, -half, in, half, half, d, far);
                    sheet(c, a, b, e, -half, -in, -in, in, d, far);
                    sheet(c, a, b, e, in, -in, half, in, d, far);
                } else {
                    sheet(c, a, b, e, -half, -half, half, half, d, ember(heat, gain));
                }
                from = to;
            }
        }
        if (open) {
            Glow.end();
        }
    }

    private static void sheet(Vector3d c, Vector3d a, Vector3d b, Vector3d e, float u0, float v0, float u1, float v1, float depth, float[] col) {
        at(c, a, b, e, u0, v0, depth, col);
        at(c, a, b, e, u1, v0, depth, col);
        at(c, a, b, e, u1, v1, depth, col);
        at(c, a, b, e, u0, v1, depth, col);
        Glow.quads++;
    }

    /** A corner {@code depth} pixels behind the mouth; the texture's bright middle everywhere, the light is in the colour. */
    private static void at(Vector3d c, Vector3d a, Vector3d b, Vector3d e, float u, float v, float depth, float[] col) {
        float k = 1F / 16F;
        Glow.v((float) (c.x + (a.x * u + b.x * v - e.x * depth) * k), (float) (c.y + (a.y * u + b.y * v - e.y * depth) * k),
                (float) (c.z + (a.z * u + b.z * v - e.z * depth) * k), 0.5F, 0.5F, col[0], col[1], col[2]);
    }

    /** The light of metal at this heat (0..1): dark, dull red, orange, yellow, nearly white. */
    private static float[] ember(float heat, float gain) {
        float t = Math.max(0F, Math.min(1F, heat));
        float r = smooth(0.02F, 0.55F, t);
        float g = smooth(0.22F, 0.95F, t) * 0.86F;
        float b = smooth(0.55F, 1.10F, t) * 0.70F;
        return new float[] {r * gain, g * gain, b * gain};
    }

    /** 2.15.0 (ND7): in Overdrive every part of the flame turns to white-gold. */
    private static float[] tinted(Plume p, float[] own, float[] gold) {
        float k = p.gold;
        return k < 0.01F ? own : new float[] {own[0] + (gold[0] - own[0]) * k, own[1] + (gold[1] - own[1]) * k, own[2] + (gold[2] - own[2]) * k};
    }

    private static float[] sheath(Plume p) {
        return tinted(p, p.style.sheath, SHEATH_GOLD);
    }

    private static float[] core(Plume p) {
        return tinted(p, p.style.core, CORE_GOLD);
    }

    private static float[] bell(Plume p) {
        return tinted(p, p.style.bell, BELL_GOLD);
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
    // 2.17.0: kerosene, solid propellant, the jet engine's afterburner
    private static final float[] SHEATH_ORANGE = {1.00F, 0.50F, 0.16F};
    private static final float[] SHEATH_DUSK = {0.52F, 0.46F, 0.86F};
    private static final float[] CORE_YELLOW = {1.00F, 0.86F, 0.52F};
    private static final float[] CORE_WHITE = {1.00F, 0.95F, 0.84F};
    private static final float[] BELL_AMBER = {0.92F, 0.52F, 0.34F};
    static final float[] SHEATH_GOLD = {1.00F, 0.72F, 0.34F};
    private static final float[] CORE_GOLD = {1.00F, 0.97F, 0.88F};
    private static final float[] BELL_GOLD = {1.00F, 0.62F, 0.30F};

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
        float size = p.style.bellSize;
        float length = 9.0F * size * (0.45F + 0.55F * w) * (scale < 0.8F ? 1.15F : 1F);
        float r0 = (p.size() > 1 ? 1.05F : Math.min(0.26F, 0.5F * p.style.mouth)) * (scale < 0.8F ? 0.6F : 1F);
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
        float[] s = sheath(p);
        float[] k = core(p);
        float lit = p.style.cold ? 0.35F * p.lit : 1F;
        float open = p.expansion;
        // the mouth: white-hot, its halo in the flame's colour
        float mouth = whisper(w) * (0.35F + 0.65F * w) * lit * (1F + 0.9F * p.ignite) * (p.drowned ? 0.5F : 1F) * (pack ? 0.95F : 0.8F);
        float h = p.style.mouth * (1F + 0.35F * open);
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
        float[] col = sheath(p);
        float[] hot = core(p);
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
            if (far <= 0F || p.style.cold) {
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
            float[] s = sheath(p);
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
