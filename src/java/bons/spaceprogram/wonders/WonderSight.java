package bons.spaceprogram.wonders;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.ships.space.ArrivalListener;
import bons.spaceprogram.ships.space.InPlay;
import bons.spaceprogram.worlds.WorldsConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Wonders on the horizon (2.13.0; the owner: "I want distant horizons to display these structures before we visit them").
 * Distant Horizons draws what it has seen of a chunk; it does not build structures itself, and in the star systems it
 * builds nothing at all. So the server goes there first: where a wonder stands follows from the seed, and when one comes
 * within the far view range of a player its chunks are generated once, a few at a time and only while the server keeps up,
 * Distant Horizons stores them like any chunk that was visited, and its far view goes to every player in range.
 *
 * <p>Everything runs on the server tick except working out the seats (background) and Distant Horizons' own storage. A
 * wonder that is already stored costs one look into that storage. A wonder under Europa's ice is left alone: nobody can see
 * it from outside.
 *
 * <p>2.14.0, land first: on a planet the wonder waits until Distant Horizons has the land around it and on the way to the
 * players. Before that it stood there as a bare block of ground, two or three kilometres out in the black sky, until the land
 * had reached it. Where Distant Horizons makes no land (switched off, or beyond its draw distance) the wonder is not shown.
 * The land below the wonder has to be there too: Distant Horizons makes its land without looking at chunks that are loaded but
 * not saved yet, so land made there later would replace the wonder with bare ground.
 */
final class WonderSight {
    /** Chunks generated at the same time. */
    private static final int BATCH = 8;
    /** Above this average tick (ms) no further chunk is asked for. */
    private static final float BUSY = 42.0F;
    /** Ticks a player's game has to be in play in a level before anything is sent: it is still setting its far terrain up. */
    private static final int SETTLED = 160;
    private static final int PLANS = 4;
    private static final int STORE_WAIT = 1200;
    private static final int RETRY = 6000;
    /** Planets: ticks a player is in play before a wonder may come up for them (stored land is still on its way to their game). */
    private static final int LANDED = 600;
    /** Planets: ticks between two looks for the land of the same wonder. */
    private static final int LAND_AGAIN = 300;
    /** Planets: ticks from "stored" to "sent", for the players who were there. */
    private static final int LAND_SEND = 200;
    /** Ticks after its last chunk came before what is not stored is offered to Distant Horizons, and between two offers. */
    private static final int OFFER = 100;
    /** Planets: the ring of land asked for, chunks outside the wonder; blocks between two points on the way; blocks a player sees by themselves. */
    private static final int RING = 4;
    private static final int STRIDE = 96;
    private static final int NEAR = 128;
    /** Sites kept in mind; past that the list starts afresh (a stored one is known again after one look into the storage). */
    private static final int MANY = 2048;
    private static final TicketType<ChunkPos> TICKET = TicketType.m_9465_("bons_space_program_far_view", Comparator.comparingLong(ChunkPos::m_45588_), 6000);

    private enum Phase {
        PLANNING, PLANNED, CHECKING, LOADING, SETTLING, READY, NONE, FAILED
    }

    private record Key(ResourceKey<Level> level, long start) {
    }

    private static final class Site {
        final Key key;
        volatile Phase phase = Phase.PLANNING;
        volatile WonderGround.Stand stand;
        List<ChunkPos> chunks = List.of();
        int next;
        int loaded;
        final Set<ChunkPos> waiting = new LinkedHashSet<>();
        final List<ChunkPos> held = new ArrayList<>();
        /** The chunks that are not stored. */
        CompletableFuture<List<ChunkPos>> answer;
        int since;
        int asked;
        int offered;
        long began;
        /** Planets: the land is there; when it was last looked for; the players who were there when the wonder was built. */
        boolean land;
        int landAsked = -LAND_AGAIN;
        final Set<UUID> owed = new HashSet<>();

        Site(Key key) {
            this.key = key;
        }
    }

    /** One player's stay in one level and what has been sent to them there. */
    private static final class Viewer {
        final ResourceKey<Level> level;
        final Set<Long> sent = new HashSet<>();
        /** Server ticks: the client has accepted the move here; it is in play. */
        private int accepted = -1;
        private int ready = -1;
        private final InPlay game = new InPlay();

        Viewer(ResourceKey<Level> level) {
            this.level = level;
        }

        /**
         * 2.14.0 (bug sweep T4): their game takes what is sent. Distant Horizons opens its level there only when the loading
         * screen and the shader build are over, 15 to 30 s into a login or a first arrival; what came earlier (it was sent after
         * a fixed 8 s) was dropped, and as it counted as sent the wonder stayed out of sight for the whole stay. The same signal
         * as ArrivalShield's: movement packets without a break since the one that answers the teleport (T21).
         */
        boolean settled(ServerPlayer player, int now) {
            return stays(player, now) >= SETTLED;
        }

        /** Ticks in play, -1 before that. */
        int stays(ServerPlayer player, int now) {
            if (ready < 0) {
                boolean awaits = player.m_8958_() || player.f_8906_ instanceof ArrivalListener l && l.bsp_ships$awaitingTeleport();
                if (accepted < 0 && !awaits) {
                    accepted = now;
                }
                if (accepted >= 0 && game.runs(accepted, now)) {
                    ready = now;
                }
            }
            return ready < 0 ? -1 : now - ready;
        }
    }

    private static volatile FarView view;
    private static final Map<Key, Site> SITES = new HashMap<>();
    private static final Map<UUID, Viewer> VIEWERS = new HashMap<>();
    private static Site work;
    /** The one look for land under way, and since when. */
    private static Site coast;
    private static CompletableFuture<Boolean> coastAnswer;
    private static int coastSince;
    private static int generated;
    private static int sent;
    private static int offers;

    private WonderSight() {
    }

    static void use(FarView far) {
        view = far;
    }

    /** Forgets every plan (data reload, space size changed, server stopped). */
    static void clear(MinecraftServer server) {
        if (work != null && server != null) {
            release(server.m_129880_(work.key.level()), work);
        }
        work = null;
        coast = null;
        coastAnswer = null;
        SITES.clear();
        VIEWERS.clear();
    }

    /** ArrivalPacketMixin: a movement packet of {@code player} was handled with no teleport pending. */
    static void clientMoved(ServerPlayer player) {
        Viewer viewer = VIEWERS.get(player.m_20148_());
        if (viewer != null) {
            viewer.game.moved(player.f_8924_.m_129921_());
        }
    }

    static void tick(MinecraftServer server) {
        FarView far = view;
        if (far == null) {
            return;
        }
        int now = server.m_129921_();
        if (now % 4 != 1) {
            return;
        }
        try {
            if (work != null) {
                step(server, far, work, now);
            }
            if (now % 40 == 1) {
                look(server, far, now);
            }
        } catch (LinkageError | RuntimeException e) {           // never cost the server its tick: off for this run
            BonsSpaceProgram.LOG.warn("Bons Space Program [wonders]: the far view of wonders is switched off for this run", e);
            clear(server);
            view = null;
        }
    }

    // ---------------------------------------------------------------- who could see what

    private static void look(MinecraftServer server, FarView far, int now) {
        VIEWERS.keySet().removeIf(id -> server.m_6846_().m_11259_(id) == null);
        if (SITES.size() > MANY) {
            SITES.values().removeIf(s -> s != work);
        }
        if (coast != null && (coastAnswer.isDone() || now - coastSince > STORE_WAIT)) {
            coast.land = coastAnswer.isDone() && yes(coastAnswer);
            if (coast.land) {
                BonsSpaceProgram.LOG.debug("Bons Space Program [wonders]: the land out to {} in {} is there", coast.stand.wonder().wonder, coast.key.level().m_135782_());
            }
            coast = null;
        }
        Site best = null;
        double bestAt = Double.MAX_VALUE;
        Site dry = null;                                        // planned, its land not there yet
        double dryAt = 0;
        int planning = 0;
        for (Site s : SITES.values()) {
            planning += s.phase == Phase.PLANNING ? 1 : 0;
        }
        for (ServerLevel level : server.m_129785_()) {
            if (level.m_6907_().isEmpty() || !Wonders.enabled() || !WonderGround.any(level) || !far.open(level)) {
                continue;
            }
            boolean space = WonderGround.space(level);
            for (ServerPlayer player : level.m_6907_()) {
                if (!far.sees(level, player)) {
                    continue;
                }
                Viewer viewer = VIEWERS.get(player.m_20148_());
                if (viewer == null || viewer.level != level.m_46472_()) {
                    VIEWERS.put(player.m_20148_(), viewer = new Viewer(level.m_46472_()));
                }
                boolean settled = viewer.settled(player, now);
                boolean landed = viewer.stays(player, now) >= LANDED;
                int range = WorldsConfig.wonderFarView(space);
                boolean gave = false;
                for (WonderGround.Try t : range <= 0 ? List.<WonderGround.Try>of() : WonderGround.tries(level, player.m_20185_(), player.m_20189_(), range)) {
                    Key key = new Key(level.m_46472_(), t.start().m_45588_());
                    Site site = SITES.get(key);
                    if (site == null) {
                        if (planning < PLANS) {
                            planning++;
                            SITES.put(key, site = new Site(key));
                            plan(level, site, t.start());
                        }
                        continue;
                    }
                    if (site.phase == Phase.FAILED && now - site.since > RETRY) {
                        site.phase = Phase.PLANNED;
                    }
                    if (site.phase == Phase.PLANNED && (space || site.land)) {
                        if (t.distance() < bestAt) {
                            best = site;
                            bestAt = t.distance();
                        }
                    } else if (site.phase == Phase.PLANNED && landed && now - site.landAsked >= LAND_AGAIN && (dry == null || site.landAsked < dry.landAsked
                            || site.landAsked == dry.landAsked && t.distance() < dryAt)) {      // the one that has waited longest, then the nearest
                        dry = site;
                        dryAt = t.distance();
                    }
                    // one wonder per player and look: Distant Horizons' own bandwidth limit does the rest
                    // on a planet only to those who were there when it was built: to everybody else Distant Horizons itself brings
                    // it together with the land around it
                    if (site.phase == Phase.READY && !gave && settled && (space || now - site.since >= LAND_SEND && site.owed.contains(player.m_20148_()))
                            && viewer.sent.add(key.start())) {
                        site.owed.remove(player.m_20148_());
                        far.send(level, player, site.chunks);
                        sent++;
                        gave = true;
                        BonsSpaceProgram.LOG.debug("Bons Space Program [wonders]: far view of {} in {} to {}, {} blocks away",
                                site.stand.wonder().wonder, level.m_46472_().m_135782_(), player.m_7755_().getString(), Math.round(t.distance()));
                    }
                }
            }
        }
        if (work == null && best != null) {
            work = best;
            best.phase = Phase.CHECKING;
            best.answer = null;
            best.since = now;
            best.began = System.nanoTime();
        }
        if (coast == null && dry != null) {
            ServerLevel level = server.m_129880_(dry.key.level());
            coast = dry;
            coastSince = dry.landAsked = now;
            coastAnswer = far.land(level, way(level, far, dry));
        }
    }

    /**
     * Planets: the chunks that must have land before the wonder comes up, the farthest first (the land grows outwards from the
     * players, so one that is missing is found at once): a ring around it, on the side towards each player who could see it (behind
     * it the land may end, at the edge of their draw distance), the way from there to them, and the ground it stands on.
     */
    private static List<ChunkPos> way(ServerLevel level, FarView far, Site s) {
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (ChunkPos c : WonderGround.chunks(s.stand, 1)) {
            x0 = Math.min(x0, c.f_45578_);
            z0 = Math.min(z0, c.f_45579_);
            x1 = Math.max(x1, c.f_45578_);
            z1 = Math.max(z1, c.f_45579_);
        }
        double x = (x0 + x1 + 1) * 8.0;
        double z = (z0 + z1 + 1) * 8.0;
        double halfX = (x1 - x0 + 1) * 8.0 + RING * 16;
        double halfZ = (z1 - z0 + 1) * 8.0 + RING * 16;
        int range = WorldsConfig.wonderFarView(false);
        Set<ChunkPos> out = new LinkedHashSet<>();
        for (ServerPlayer player : level.m_6907_()) {
            double dx = player.m_20185_() - x;
            double dz = player.m_20189_() - z;
            double d = Math.hypot(dx, dz);
            if (d < 1 || d > range + halfX + halfZ || !far.sees(level, player)) {
                continue;
            }
            for (int i = 0; i < 16; i++) {
                double cos = Math.cos(i * Math.PI / 8);
                double sin = Math.sin(i * Math.PI / 8);
                if (cos * dx + sin * dz >= 0) {
                    double edge = edge(cos, sin, halfX, halfZ);
                    out.add(chunk(x + cos * edge, z + sin * edge));
                }
            }
            for (double t = edge(dx / d, dz / d, halfX, halfZ); t < d - NEAR; t += STRIDE) {
                out.add(chunk(x + dx / d * t, z + dz / d * t));
            }
        }
        for (ChunkPos c : WonderGround.chunks(s.stand, 1)) {     // below it, all 16 chunks of each of its sections
            for (int i = 0; i < 16; i++) {
                out.add(new ChunkPos((c.f_45578_ & ~3) + (i & 3), (c.f_45579_ & ~3) + (i >> 2)));
            }
        }
        return List.copyOf(out);
    }

    /** From the middle of a box to its edge in this direction. */
    private static double edge(double cos, double sin, double halfX, double halfZ) {
        return Math.min(halfX / Math.max(1e-6, Math.abs(cos)), halfZ / Math.max(1e-6, Math.abs(sin)));
    }

    private static ChunkPos chunk(double x, double z) {
        return new ChunkPos((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
    }

    /** Planets: the wonder has just been built; these players may have the land there without it. */
    private static void witnesses(ServerLevel level, Site s) {
        for (ServerPlayer player : level.m_6907_()) {
            Viewer viewer = VIEWERS.get(player.m_20148_());
            if (viewer != null && viewer.level == s.key.level() && viewer.ready >= 0) {
                s.owed.add(player.m_20148_());                       // out of range by now: look() asks for that
            }
        }
    }

    private static void plan(ServerLevel level, Site site, ChunkPos start) {
        CompletableFuture.supplyAsync(() -> WonderGround.place(level, start), Util.m_183991_()).whenComplete((stand, error) -> {
            site.stand = stand;
            site.phase = stand == null || stand.wonder().underground() ? Phase.NONE : Phase.PLANNED;
            if (error != null) {
                BonsSpaceProgram.LOG.debug("Bons Space Program [wonders]: no seat worked out for chunk {}", start, error);
            }
        });
    }

    // ---------------------------------------------------------------- going there

    private static void step(MinecraftServer server, FarView far, Site s, int now) {
        ServerLevel level = server.m_129880_(s.key.level());
        if (level == null || !far.open(level)) {
            finish(level, s, Phase.FAILED, now);
            return;
        }
        if ((s.phase == Phase.CHECKING || s.phase == Phase.SETTLING) && s.answer != null && !s.answer.isDone() && now - s.since > STORE_WAIT) {
            finish(level, s, Phase.FAILED, now);                    // 2.14.0 (W9): an answer that never comes stopped all the others
            return;
        }
        switch (s.phase) {
            case CHECKING -> {
                if (s.answer == null) {
                    s.chunks = WonderGround.chunks(s.stand, s.stand.wonder().inSpace() ? 0 : 1);
                    s.answer = far.missing(level, s.chunks);
                } else if (s.answer.isDone()) {
                    if (missing(s).isEmpty()) {
                        finish(level, s, Phase.READY, now);
                    } else {
                        s.phase = Phase.LOADING;
                        s.next = -1;
                        s.loaded = 0;
                        s.since = now;
                    }
                }
            }
            case LOADING -> load(server, level, s, now);
            case SETTLING -> {
                if (s.answer == null && now - s.asked >= 40) {
                    s.answer = far.missing(level, s.chunks);
                } else if (s.answer != null && s.answer.isDone()) {
                    List<ChunkPos> missing = missing(s);
                    s.answer = null;
                    s.asked = now;
                    if (missing.isEmpty()) {
                        generated++;
                        BonsSpaceProgram.LOG.info("Bons Space Program [wonders]: {} in {} can be seen from afar now ({} chunks, {} s)", s.stand.wonder().wonder,
                                level.m_46472_().m_135782_(), s.chunks.size(), Math.round((System.nanoTime() - s.began) / 1e8) / 10.0);
                        finish(level, s, Phase.READY, now);
                        if (!s.stand.wonder().inSpace()) {
                            witnesses(level, s);
                        }
                    } else if (now - s.since > STORE_WAIT) {
                        BonsSpaceProgram.LOG.debug("Bons Space Program [wonders]: the far view of {} in {} was not stored; tried again later",
                                s.stand.wonder().wonder, level.m_46472_().m_135782_());
                        finish(level, s, Phase.FAILED, now);
                    } else if (now - s.offered >= OFFER) {
                        s.offered = now;
                        offers += missing.size();
                        far.offer(level, missing);
                        BonsSpaceProgram.LOG.debug("Bons Space Program [wonders]: {} of {} chunks of {} in {} were not stored, offered again",
                                missing.size(), s.chunks.size(), s.stand.wonder().wonder, level.m_46472_().m_135782_());
                    }
                }
            }
            default -> work = null;
        }
    }

    /** The start chunk first: only where the wonder really started (old chunks have none) the rest follows. */
    private static void load(MinecraftServer server, ServerLevel level, Site s, int now) {
        for (Iterator<ChunkPos> it = s.waiting.iterator(); it.hasNext(); ) {
            ChunkPos c = it.next();
            LevelChunk chunk = level.m_7726_().m_7131_(c.f_45578_, c.f_45579_);
            if (chunk == null) {
                continue;
            }
            it.remove();
            s.loaded++;
            s.since = now;
            if (c.m_45588_() == s.key.start()) {
                StructureStart start = chunk.m_213652_(s.stand.wonder());
                if (start == null || !start.m_73603_()) {
                    finish(level, s, Phase.NONE, now);
                    return;
                }
            }
        }
        if (now - s.since > STORE_WAIT) {                       // a chunk that does not come
            finish(level, s, Phase.FAILED, now);
            return;
        }
        if (s.next < 0) {
            ticket(level, s, new ChunkPos(s.key.start()));
            s.next = 0;
            return;
        }
        if (s.loaded == 0 || server.m_129903_() > BUSY) {
            return;
        }
        while (s.waiting.size() < BATCH && s.next < s.chunks.size()) {
            ChunkPos c = s.chunks.get(s.next++);
            if (c.m_45588_() != s.key.start()) {
                ticket(level, s, c);
            }
        }
        if (s.waiting.isEmpty() && s.next >= s.chunks.size()) {
            s.phase = Phase.SETTLING;
            s.answer = null;
            s.since = now;
            s.asked = now;
            s.offered = now;
        }
    }

    private static void ticket(ServerLevel level, Site s, ChunkPos c) {
        level.m_7726_().m_8387_(TICKET, c, 0, c);              // full, not ticking
        s.held.add(c);
        s.waiting.add(c);
    }

    private static void release(ServerLevel level, Site s) {
        if (level != null) {
            for (ChunkPos c : s.held) {
                level.m_7726_().m_8438_(TICKET, c, 0, c);
            }
        }
        s.held.clear();
        s.waiting.clear();
    }

    private static void finish(ServerLevel level, Site s, Phase phase, int now) {
        release(level, s);
        s.phase = phase;
        s.answer = null;
        s.since = now;
        work = null;
    }

    /** What its answer says; an answer that went wrong: all of them. */
    private static List<ChunkPos> missing(Site s) {
        return s.answer.isCompletedExceptionally() ? s.chunks : s.answer.getNow(s.chunks);
    }

    private static boolean yes(CompletableFuture<Boolean> answer) {
        return !answer.isCompletedExceptionally() && Boolean.TRUE.equals(answer.getNow(false));
    }

    /** For the operator command and the rig. */
    static List<String> describe() {
        List<String> out = new ArrayList<>();
        out.add("far view " + (view == null ? "off" : "on") + ", generated " + generated + ", sent " + sent + ", known " + SITES.size() + ", offered " + offers);
        for (Site s : SITES.values()) {
            WonderGround.Stand stand = s.stand;
            out.add(s.phase + " " + (stand == null ? "-" : stand.wonder().wonder + " " + stand.spot().centre().m_123341_() + " " + stand.spot().centre().m_123342_() + " "
                    + stand.spot().centre().m_123343_()) + " in " + s.key.level().m_135782_() + " chunk " + new ChunkPos(s.key.start()) + " chunks " + s.chunks.size()
                    + (s.phase == Phase.PLANNED && !stand.wonder().inSpace() && !s.land ? " waits for the land out to it" : ""));
        }
        return out;
    }
}
