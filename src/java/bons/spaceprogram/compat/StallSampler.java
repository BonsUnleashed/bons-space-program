package bons.spaceprogram.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.8 (space sweep 5 P1): names what the server thread does during a long tick. The live server froze 3-15 s about
 * half a minute after logins (2026-10-26 15.1 s, 10-29 7.7 s, 10-30 4.4 s) and 8.1 s at a landing, with nothing in the
 * logs but "Can't keep up". A daemon thread looks every 100 ms whether the server has gone longer than [compat]
 * stall_sampler_ms without starting a tick; from then on it takes the server thread's stack every 100 ms until the next
 * tick starts, and logs once: how long, how many samples, and the three most common stacks (their top frames). Asleep
 * otherwise: two volatile reads a tenth of a second; Thread.getStackTrace only during a stall. 0 = off.
 *
 * <p>2.6.9 (space sweep 6): on a dedicated server the span runs from one tick's start to the next one's, so it also
 * covers what the server does after a tick: player packets, chunk tasks (2.6.8 stopped at the tick's END and missed the
 * 180 s handleMovePlayer hang of a 2026-11-01 journey rig). A stall still running after 10 s is reported every 30 s
 * meanwhile, so one the watchdog ends leaves its stacks in the log. An integrated server pauses with its game (no ticks
 * then), so there the span stays the tick itself, ServerTickEvent START to END.
 *
 * <p>2.6.12 (space sweep 6 K2, the rest): an integrated server whose pause flag can be read (IntegratedServer.paused,
 * f_120016_) gets the dedicated span too, without the time its game was paused: a tick start followed by a pause is
 * never sampled. Where the flag cannot be read it keeps START to END. And the sampler limits its own output: at most
 * REPORTS_PER_MINUTE finished stalls are written per minute; the next report says how many it left out (a server that
 * lags for minutes wrote one warning with three stacks per tick).
 */
public final class StallSampler {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final long PERIOD_MS = 100;
    private static final int FRAMES = 14;
    private static final long FIRST_INTERIM_NS = 10_000_000_000L;
    private static final long INTERIM_EVERY_NS = 30_000_000_000L;
    private static final int REPORTS_PER_MINUTE = 5;
    private static final long MINUTE_NS = 60_000_000_000L;
    private static volatile long tickStart;
    private static volatile long tickEnd;
    private static volatile boolean dedicated;
    private static volatile Thread serverThread;
    private static volatile Thread sampler;
    /** 2.6.12 (K2): the integrated server's pause flag, null on a dedicated server or when it cannot be read. */
    private static volatile java.lang.reflect.Field pausedFlag;
    private static volatile Object serverObject;
    /** 2.6.12 (K2): the tick start that a pause followed (never a stall); only the sampler thread writes it. */
    private static long pausedAfter;
    private static long windowStart;
    private static int windowReports;
    private static int leftOut;

    private StallSampler() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(StallSampler::started);
        MinecraftForge.EVENT_BUS.addListener(StallSampler::stopping);
        MinecraftForge.EVENT_BUS.addListener(StallSampler::tick);
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            tickStart = System.nanoTime();
        } else {
            tickEnd = System.nanoTime();
        }
    }

    private static void started(ServerStartedEvent event) {
        int ms = CompatConfig.stallSamplerMs();
        // 2.6.17 (bug sweep LD1): a sampler left over from a server that ended without ServerStoppingEvent is stopped,
        // and the last server's tick times never count for this one (a second singleplayer world in one game session
        // read the first world's last tick start and logged a stall of minutes before its own first tick)
        clear();
        tickStart = 0L;
        tickEnd = 0L;
        if (ms <= 0) {
            return;
        }
        serverThread = Thread.currentThread();
        dedicated = event.getServer().m_6982_();
        serverObject = event.getServer();
        pausedFlag = dedicated ? null : pausedFlag(event.getServer());
        pausedAfter = 0L;
        windowStart = 0L;
        windowReports = 0;
        leftOut = 0;
        Thread t = new Thread(() -> loop(ms), "BSP stall sampler");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        sampler = t;
        t.start();
        LOG.info("Bons Space Program [compat]: stall sampler on: server ticks longer than {} ms{} are sampled and logged", ms,
                dedicated || pausedFlag != null ? " (with the work after them)" : "");
    }

    /** 2.6.12 (K2): IntegratedServer.paused (SRG f_120016_, set at each of its ticks from Minecraft.isPaused), or null. */
    private static java.lang.reflect.Field pausedFlag(Object server) {
        for (Class<?> c = server.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().equals("net.minecraft.client.server.IntegratedServer")) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField("f_120016_");
                    if (f.getType() == boolean.class) {
                        f.setAccessible(true);
                        return f;
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    LOG.debug("Bons Space Program [compat]: the integrated server's pause flag cannot be read ({})", e.toString());
                }
                return null;
            }
        }
        return null;
    }

    /** 2.6.12 (K2): the integrated server is paused (its ticks stop then). False when that cannot be read. */
    private static boolean paused() {
        java.lang.reflect.Field f = pausedFlag;
        Object s = serverObject;
        if (f == null || s == null) {
            return false;
        }
        try {
            return f.getBoolean(s);
        } catch (ReflectiveOperationException | RuntimeException e) {
            pausedFlag = null;
            return false;
        }
    }

    private static void stopping(ServerStoppingEvent event) {
        clear();
    }

    /**
     * 2.6.17 (bug sweep LD1): stops the sampler and drops every reference to the server. 2.6.8-2.6.16 cleared only the
     * sampler, so a stopped singleplayer (integrated) server stayed reachable through serverObject / serverThread with all
     * its levels until the next singleplayer world started. The tick times are reset in started() instead: a sampler
     * still finishing its report here reads them.
     */
    private static void clear() {
        Thread t = sampler;
        sampler = null;
        if (t != null) {
            t.interrupt();
        }
        serverObject = null;
        serverThread = null;
        pausedFlag = null;
    }

    /** The stall that began with the tick started at {@code start} is still running. */
    private static boolean stalled(long start) {
        if (tickStart != start) {
            return false;
        }
        if (dedicated) {
            return true;
        }
        if (pausedFlag == null) {
            return tickEnd < start;
        }
        // 2.6.12 (K2): an integrated server from tick start to tick start, but never across a pause of its game
        if (start == pausedAfter) {
            return false;
        }
        if (paused()) {
            pausedAfter = start;
            return false;
        }
        return true;
    }

    private static void loop(int thresholdMs) {
        long threshold = thresholdMs * 1_000_000L;
        Thread self = Thread.currentThread();
        try {
            while (sampler == self) {
                Thread.sleep(PERIOD_MS);
                long start = tickStart;
                Thread server = serverThread;
                if (server == null || start == 0 || !stalled(start) || System.nanoTime() - start < threshold) {
                    continue;
                }
                List<StackTraceElement[]> samples = new ArrayList<>();
                long nextInterim = start + FIRST_INTERIM_NS;
                while (sampler == self && stalled(start)) {
                    samples.add(server.getStackTrace());
                    if (System.nanoTime() >= nextInterim) {
                        report(start, samples, true);
                        nextInterim += INTERIM_EVERY_NS;
                    }
                    Thread.sleep(PERIOD_MS);
                }
                report(start, samples, false);
            }
        } catch (InterruptedException stop) {
            // server stopping
        } catch (RuntimeException e) {
            LOG.warn("Bons Space Program [compat]: stall sampler stopped ({})", e.toString());
        }
    }

    private static void report(long start, List<StackTraceElement[]> samples, boolean interim) {
        if (start == pausedAfter && !interim) {
            return;   // 2.6.12 (K2): the game was paused during it: not a stall
        }
        long now = System.nanoTime();
        String omitted = "";
        if (!interim) {
            // 2.6.12 (K2): at most REPORTS_PER_MINUTE finished stalls a minute; the next one written says how many were not
            if (windowStart == 0L || now - windowStart >= MINUTE_NS) {
                windowStart = now;
                windowReports = 0;
            }
            if (++windowReports > REPORTS_PER_MINUTE) {
                leftOut++;
                return;
            }
            if (leftOut > 0) {
                omitted = " (" + leftOut + " more long ticks before it were not written: at most " + REPORTS_PER_MINUTE + " a minute)";
                leftOut = 0;
            }
        }
        long end = interim ? now : dedicated || pausedFlag != null ? (tickStart != start ? tickStart : now)
                : (tickEnd > start ? tickEnd : now);
        if (end < start) {
            end = now;   // 2.6.17 (LD1): the tick times were reset by a new server start while this report was finishing
        }
        Map<String, Integer> stacks = new HashMap<>();
        for (StackTraceElement[] s : samples) {
            StringBuilder key = new StringBuilder();
            for (int i = 0; i < Math.min(FRAMES, s.length); i++) {
                key.append("\n      at ").append(s[i]);
            }
            stacks.merge(key.toString(), 1, Integer::sum);
        }
        List<Map.Entry<String, Integer>> top = new ArrayList<>(stacks.entrySet());
        top.sort((a, b) -> b.getValue() - a.getValue());
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(3, top.size()); i++) {
            out.append("\n  ").append(top.get(i).getValue()).append(" of ").append(samples.size()).append(" samples:")
                    .append(top.get(i).getKey());
        }
        LOG.warn("Bons Space Program [compat]: server tick {} {} ms{}{}; what the server thread did (sampled every {} ms):{}",
                interim ? "has run" : "took", (end - start) / 1_000_000L, interim ? " so far" : "", omitted, PERIOD_MS, out);
    }
}
