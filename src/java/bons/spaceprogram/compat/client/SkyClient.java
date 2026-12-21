package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.AirSignals;
import bons.spaceprogram.compat.CompatNetwork;
import bons.spaceprogram.compat.PlanetWeather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;

/**
 * 2.6.18 (space sweep 7 A17 / A18, lane air_big): what this client knows of its world's sky, and the clocks every effect
 * of the lane reads. The server's CompatNetwork.Sky (phase, ticks left, doWeatherCycle, squall, shower) is anchored at the
 * client game time it arrived; from then on the front, the storm and the shower are told by the game time alone, which
 * every player of the world shares (vanilla syncs it every second). The sky events (impacts, quakes) are handed to their
 * effects here.
 */
public final class SkyClient {
    public static final ResourceLocation MOON = new ResourceLocation("cosmos", "earth_moon");
    public static final ResourceLocation MERCURY = new ResourceLocation("cosmos", "mercury_wasteland");
    public static final ResourceLocation VENUS = new ResourceLocation("cosmos", "venuslands");
    public static final ResourceLocation MARS = new ResourceLocation("cosmos", "marslands");
    public static final ResourceLocation JUPITER = new ResourceLocation("cosmos", "jupiterlands");
    public static final ResourceLocation EUROPA = new ResourceLocation("cosmos", "europa_lands");
    public static final ResourceLocation SATURN = new ResourceLocation("cosmos", "saturn_lands");
    public static final ResourceLocation URANUS = new ResourceLocation("cosmos", "uranus_lands");
    public static final ResourceLocation NEPTUNE = new ResourceLocation("cosmos", "neptune_lands");
    public static final ResourceLocation GLACIO = new ResourceLocation("cosmos", "glacio_lands");
    public static final ResourceLocation J1407B = new ResourceLocation("cosmos", "j_1407blands");
    public static final ResourceLocation J1900 = new ResourceLocation("cosmos", "j_1900");
    /** A front: the last FRONT_TICKS of the clear phase and the 10 s announcement. */
    static final int FRONT_WINDOW = PlanetWeather.FRONT_TICKS + 200;
    private static final int KIND_SQUALL = PlanetWeather.Kind.SQUALL.ordinal();
    private static final int KIND_CLEAR = PlanetWeather.Kind.CLEAR.ordinal();
    private static final int STORM = 2;
    private static final int BREWING = 1;

    private static int seenSky = -1;
    private static int seenEvents;
    private static ResourceLocation dim;
    private static int kind = KIND_CLEAR;
    private static int phase;
    private static int ticks;
    private static boolean running;
    private static float squallTarget;
    private static float squall;
    private static int showerLeft;
    private static int showerLen;
    private static int showerSeed;
    private static long anchor;
    private static float frontYaw = Float.NaN;
    /**
     * The world the last sky packet arrived in. Held weakly (2.6.18, lane stability): a strong static reference kept that
     * ClientLevel, with every chunk the client had loaded there, reachable after the player left it, until the next sky
     * packet arrived in another world (none comes in the Overworld). Every use is an identity test against the current
     * world, which a collected world can never equal, so nothing an effect shows changes.
     */
    private static java.lang.ref.WeakReference<ClientLevel> anchoredIn = new java.lang.ref.WeakReference<>(null);
    private static long packets;

    private SkyClient() {
    }

    static void reset() {
        dim = null;
        kind = KIND_CLEAR;
        squall = squallTarget = 0F;
        showerLeft = 0;
        anchoredIn = new java.lang.ref.WeakReference<>(null);
        seenSky = -1;
        seenEvents = AirSignals.eventCount();
    }

    static String report() {
        return packets == 0 ? "" : "sky states " + packets;
    }

    /** Once per client tick (AirEffects), before the effects. */
    static void tick(ClientLevel level) {
        int n = AirSignals.skyCount();
        if (n != seenSky) {
            seenSky = n;
            CompatNetwork.Sky s = AirSignals.sky();
            if (s != null) {
                dim = s.dimension();
                kind = s.kind();
                phase = s.phase();
                ticks = s.ticks();
                running = s.running();
                squallTarget = s.squall();
                showerLeft = s.showerLeft();
                showerLen = s.showerLen();
                showerSeed = s.showerSeed();
                frontYaw = s.frontYaw();
                anchor = level.m_46467_();
                anchoredIn = new java.lang.ref.WeakReference<>(level);
                packets++;
            }
        }
        if (anchoredIn.get() != level || !ours(level)) {
            squallTarget = 0F;
        }
        float target = squallTarget;
        squall = target > squall ? Math.min(target, squall + 0.01F) : Math.max(target, squall - 0.01F);
        int e = AirSignals.eventCount();
        if (seenEvents > e) {
            seenEvents = e;   // a new connection restarted the count
        }
        while (seenEvents < e) {
            CompatNetwork.SkyEvent ev = AirSignals.event(seenEvents++);
            if (ev == null || !ev.dimension().equals(level.m_46472_().m_135782_())) {
                continue;
            }
            if (ev.type() == CompatNetwork.SkyEvent.IMPACT) {
                MeteorShowers.impact(level, ev);
            } else if (ev.type() == CompatNetwork.SkyEvent.QUAKE) {
                Quakes.start(level, ev);
            } else if (ev.type() == CompatNetwork.SkyEvent.DEVIL) {
                DustDevils.called(level, ev);
            }
        }
    }

    private static boolean ours(ClientLevel level) {
        return dim != null && dim.equals(level.m_46472_().m_135782_());
    }

    private static long elapsed(ClientLevel level) {
        return running ? Math.max(0L, level.m_46467_() - anchor) : 0L;
    }

    /** Ticks until this world's storm (or squall) starts: 0 while it blows, -1 when no storm cycle is known here. */
    static long ticksToStorm(ClientLevel level) {
        if (!ours(level) || anchoredIn.get() != level || kind == KIND_CLEAR) {
            return -1L;
        }
        long left = ticks - elapsed(level);
        if (phase == STORM) {
            return left > 0 ? 0L : -1L;   // past its end and no new packet yet: unknown
        }
        if (phase == BREWING) {
            return Math.max(0L, left);
        }
        return Math.max(0L, left) + 200L;   // clear: the announcement follows
    }

    /** The front's progress, 0 (none) to 1 (the storm is here): the last FRONT_WINDOW ticks before the storm. */
    static float front(ClientLevel level, float partialTick) {
        long t = ticksToStorm(level);
        if (t <= 0L || t > FRONT_WINDOW) {
            return 0F;
        }
        return Math.max(0F, Math.min(1F, 1F - (t - partialTick) / (float) FRONT_WINDOW));
    }

    /** The storm phase blows now (by the server's clock). */
    static boolean storming(ClientLevel level) {
        return ticksToStorm(level) == 0L;
    }

    /** A squall's strength on this client (faded 0.01 a tick, like the dust storm). */
    static float squall() {
        return squall;
    }

    static boolean squallWorld(ClientLevel level) {
        return ours(level) && kind == KIND_SQUALL;
    }

    /**
     * The meteor shower running now, 0..1: it builds over its first 20 % and fades over its last 20 %; 0 when none.
     */
    static float shower(ClientLevel level, float partialTick) {
        if (!ours(level) || anchoredIn.get() != level || showerLeft <= 0 || showerLen <= 0) {
            return 0F;
        }
        double left = showerLeft - elapsed(level) - partialTick;
        if (left <= 0) {
            return 0F;
        }
        double age = showerLen - left;
        double edge = showerLen * 0.2;
        return (float) Math.max(0.0, Math.min(1.0, Math.min(age / edge, left / edge)));
    }

    static int showerSeed() {
        return showerSeed;
    }

    // ---- the sun and the wind (shared by several effects)

    /** The sun's height over the horizon, -1..1 (Cosmic Horizons' main sun follows Minecraft's own path on every world). */
    static float sunHeight(ClientLevel level, float partialTick) {
        return (float) Math.cos(level.m_46490_(partialTick));   // getSunAngle = timeOfDay x 2 pi, 0 = noon
    }

    /** The sun's direction, x and y (it crosses the sky east to west in the x-y plane). */
    static float sunX(ClientLevel level, float partialTick) {
        return (float) -Math.sin(level.m_46490_(partialTick));
    }

    /** Day time of the world, 0..23999. */
    static int dayTime(ClientLevel level) {
        return (int) Math.floorMod(level.m_46468_(), 24000L);
    }

    /**
     * The wind's direction (radians, the way the grains blow), turning slowly with the game time: on Mars exactly the dust
     * storm's (PlanetWeatherRenderer), elsewhere the same law shifted by the world, so every player of a world shares it.
     */
    static double windAngle(ClientLevel level) {
        double t = level.m_46467_();
        double shift = MARS.equals(level.m_46472_().m_135782_()) ? 0.0 : (level.m_46472_().m_135782_().hashCode() & 1023) / 1023.0 * Math.PI * 2.0;
        return 0.8 + shift + 0.6 * Math.sin(t / 1700.0) + 0.3 * Math.sin(t / 530.0);
    }

    /**
     * 2.6.18 photo review (session C4): a column the client really holds. ClientLevel.hasChunkAt answers true for every
     * column, and an unloaded one reads as the world's floor (y -192 on Mars); and the client's MOTION_BLOCKING_NO_LEAVES
     * heightmap read the floor even in loaded chunks: every heightmap read of this lane uses MOTION_BLOCKING (sent by the
     * server) behind this test.
     */
    static boolean loaded(ClientLevel level, int x, int z) {
        return level.m_7726_().m_7587_(x >> 4, z >> 4, net.minecraft.world.level.chunk.ChunkStatus.f_62326_, false) != null;
    }

    /** The yaw a camera turns to face this world's front when a command set its direction; NaN = from upwind (the wind law). */
    static float frontYaw(ClientLevel level) {
        return ours(level) && anchoredIn.get() == level ? frontYaw : Float.NaN;
    }

    static boolean is(ClientLevel level, ResourceLocation world) {
        return world.equals(level.m_46472_().m_135782_());
    }

    /** The owner's rule (Q5): nothing of this lane on Pluto. */
    static boolean pluto(ClientLevel level) {
        return PlanetWeather.PLUTO.equals(level.m_46472_().m_135782_());
    }
}
