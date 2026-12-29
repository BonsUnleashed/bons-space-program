package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.helm.Aboard;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.mixinducks.feature.tickets.PlayerKnownShipsDuck;

/**
 * 2.4.0 (JOURNEY): after a jump between worlds with players aboard, the ships stay where they arrived until every player
 * aboard is ready, then move on with the motion they arrived with.
 *
 * <p>The journey rigs (2026-10-18/19) showed what happened without it: Valkyrien Skies applies a jump a few ticks late, a
 * player's client needs a moment to take the new world and to be sent the ship, and a ship that kept moving meanwhile
 * (falling towards a planet, coasting in space) left its crew floating beside the hull or fell away under them. Ready =
 * Valkyrien Skies has the ship at its arrival point, the player's client has accepted the jump's teleport
 * (ArrivalListener: ServerPlayer.teleportTo never sets isChangingDimension) and has sent a movement packet in a later tick
 * (a client sends them only while the chunk under its player is loaded: it is out of the loading screen and playing; journey4
 * 2026-10-23 let a ship go before that and it fell away from a standing crew member), and the server has sent it every ship
 * of the group; then 10 ticks more. At most arrival_hold_seconds. Riders of seats on the ship mount again only once the ship stands at its arrival point
 * (EntityTravel), so they are not placed by the ship's old position meanwhile. Held ships are saved as such
 * (LandingRecord.settling): one stopped by a server stop is let go when it loads again. Server thread only.
 *
 * <p>2.5.1 (space sweep 4 review): a crew member who is offline stays in the crew, not ready, until the time limit (2.4.0
 * dropped them, so a client that crashed mid-jump let the ship move on at once and its player came back to empty air); a
 * new hold takes its ships out of any older hold, and a ship is let go only in the hold's own world; a ship held when the
 * server stopped waits for its saved crew again (its time limit starts when the first of them is back), instead of moving on
 * before anyone has logged in; MOVED is emptied once no hold is left.
 *
 * <p>2.14.0 (bug sweep T1): whoever is aboard is noted as aboard before the ships move on (Aboard.keep): the jump made Valkyrien
 * Skies forget them, and without gravity nobody touches the deck again. A ship with nobody but a loose animal or thing aboard is
 * held until the chunks round it are there and for the settle time, or it was gone before the animal could be noted.
 *
 * <p>2.14.0 (T21): one movement packet is no proof that a game runs: it sends one and then draws its first picture of the new
 * world, for seconds. Each crew member's game has to run for a moment (InPlay), and one that stands still again before the ship
 * is let go is waited for again.
 *
 * <p>2.6.7 (space sweep 5 review J1): the time limit no longer ends a hold while a crew member who is online in its world is
 * still loading it, for at most LOADING_CAP_TICKS. The limit counted from the jump, or from the login of a crew member
 * coming back, and a game needs longer than 20 s for either now and then: the owner's logins took 15.7-21.0 s and a cold
 * shader build 23-30 s (2026-10-29/30 logs), so the ship moved on before its player had it and left them in empty air or
 * vacuum. A crew member who comes back while their ship is held joins that hold (J4).
 */
public final class ArrivalHold {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final int SETTLE_TICKS = 10;
    private static final int ORPHAN_SWEEP_TICKS = 20;
    private static final double AT_TARGET = 0.5;
    /** A crew member still loading the world holds the ship past its time limit this long at most (the arrival shield's 90 s). */
    private static final long LOADING_CAP_TICKS = 90L * 20L;

    /** A held ship: its id, where it arrives, the motion it arrives with. */
    record Member(long shipId, Vector3dc target, Vector3dc velocity, Vector3dc omega) {
    }

    private static final class Hold {
        final ResourceKey<Level> level;
        final String dimension;
        final List<Member> members;
        final Set<UUID> crew;
        final List<EntityTravel.Remount> remounts;
        /**
         * 2.14.0 (T1): the chunks that animals and things aboard came to: they are not in the game before their chunk is. Null: not
         * known any more (a server stop), every chunk under the ships.
         */
        final LongSet loose;
        /** 2.14.0 (T6): held again after a server stop for the crew saved with its ships; null: a hold of this run. */
        Set<UUID> saved;
        /** Start of the time limit; -1 for a hold restored after a server stop until the first crew member is back. */
        long since;
        /** Per player: the tick this hold first saw the client's acceptance of the jump (isChangingDimension cleared). */
        final java.util.Map<UUID, Long> accepted = new java.util.HashMap<>();
        /** 2.6.12 (F9): the crew's names, for the notice aboard while one of them is offline (none after a server stop). */
        final java.util.Map<UUID, String> names = new java.util.HashMap<>();
        long applied = -1;
        long ready = -1;

        Hold(ServerLevel level, List<Member> members, Set<UUID> crew, List<EntityTravel.Remount> remounts, LongSet loose, long since) {
            this.level = level.m_46472_();
            this.dimension = VSGameUtilsKt.getDimensionId(level);
            this.members = new ArrayList<>(members);
            this.crew = crew;
            this.remounts = remounts;
            this.loose = loose;
            this.since = since;
        }
    }

    private static final List<Hold> HOLDS = new ArrayList<>();
    /** Each player's movement packets (ArrivalPacketMixin; server thread, map kept thread-safe). */
    private static final java.util.Map<UUID, InPlay> MOVED = new java.util.concurrent.ConcurrentHashMap<>();

    private ArrivalHold() {
    }

    /** ArrivalPacketMixin: a movement packet of {@code player} was handled (only a client whose chunk is loaded sends them). */
    public static void clientMoved(ServerPlayer player) {
        if (player != null && !HOLDS.isEmpty()) {
            MOVED.computeIfAbsent(player.m_20148_(), id -> new InPlay()).moved(player.f_8924_.m_129921_());
        }
    }

    static boolean enabled() {
        return ShipsConfig.get(ShipsConfig.ARRIVAL_HOLD_SECONDS) > 0;
    }

    /**
     * ShipTeleporter.finish: the members have been teleported (static, no motion) and their riders moved. {@code loose}: the
     * chunks where something besides players arrived.
     */
    static void hold(ServerLevel level, List<Member> members, Collection<ServerPlayer> crew, List<EntityTravel.Remount> remounts, LongSet loose) {
        Set<UUID> ids = new HashSet<>();
        for (ServerPlayer p : crew) {
            ids.add(p.m_20148_());
        }
        // 2.5.1: a ship jumping again while still held (its pilot travelled on) belongs to this hold from now on
        Set<Long> taken = new HashSet<>();
        for (Member m : members) {
            taken.add(m.shipId);
        }
        for (Hold old : HOLDS) {
            old.members.removeIf(m -> taken.contains(m.shipId));
        }
        Hold hold = new Hold(level, members, ids, remounts, loose, level.m_7654_().m_129921_());
        for (ServerPlayer p : crew) {
            hold.names.put(p.m_20148_(), p.m_7755_().getString());
        }
        HOLDS.add(hold);
    }

    /** 2.14.0 (W13): a held ship was put somewhere else in the same world (the space size changed); it arrives there. */
    public static void moved(long shipId, Vector3dc at) {
        for (Hold h : HOLDS) {
            h.members.replaceAll(m -> m.shipId == shipId ? new Member(shipId, new org.joml.Vector3d(at), m.velocity, m.omega) : m);
        }
    }

    static boolean isHeld(long shipId) {
        for (Hold h : HOLDS) {
            for (Member m : h.members) {
                if (m.shipId == shipId) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Server tick end. */
    public static void tick(MinecraftServer server) {
        long now = server.m_129921_();
        if (!HOLDS.isEmpty()) {
            Iterator<Hold> it = HOLDS.iterator();
            while (it.hasNext()) {
                Hold h = it.next();
                if (step(server, h, now)) {
                    it.remove();
                }
            }
            if (HOLDS.isEmpty()) {
                MOVED.clear();   // 2.5.1: only a hold reads them
            }
        }
        if (now % ORPHAN_SWEEP_TICKS == 0) {
            sweepOrphans(server);
        }
    }

    /** One tick of a hold; true when it is over. */
    private static boolean step(MinecraftServer server, Hold h, long now) {
        ServerLevel level = server.m_129880_(h.level);
        // 2.6.0 (space sweep 4 R3): a member that no longer exists at all (a small jointed part that broke off and was
        // removed) can never be placed; 2.5.x waited for it until the time limit with the crew standing in the rest
        h.members.removeIf(m -> VSGameUtilsKt.getShipObjectWorld(server).getAllShips().getById(m.shipId) == null);
        if (level == null || h.members.isEmpty()) {
            return true;   // every ship of it jumped on in a newer hold (hold), which owns their riders too
        }
        // an online player who died or went to another world has left the crew; an offline one stays, not ready (crewReady).
        // 2.6.12 (space sweep 6 F10): asked before the wait for a crew restored after a stop, not after it: a crew member
        // online in another world kept that wait (and the ship static) going for good. A player who logged in during this
        // tick is not judged yet: CrewReturn may put them back aboard at its end.
        h.crew.removeIf(id -> {
            ServerPlayer p = server.m_6846_().m_11259_(id);
            return p != null && !CrewReturn.pending(id) && (!p.m_6084_() || p.m_9236_() != level);
        });
        if (h.since < 0 && h.crew.isEmpty()) {
            h.since = now;   // 2.6.12 (F10): nobody left to wait for: the hold ends as one whose crew is ready
        }
        if (h.since < 0) {
            // restored after a server stop: the time limit starts when the first of its crew is back in this world
            for (UUID id : h.crew) {
                ServerPlayer p = server.m_6846_().m_11259_(id);
                if (p != null && p.m_9236_() == level) {
                    h.since = now;
                    break;
                }
            }
            if (h.since < 0) {
                return false;
            }
        }
        if (h.applied < 0 && applied(server, h)) {
            h.applied = now;
            remount(h);
        }
        for (UUID id : h.crew) {
            ServerPlayer p = server.m_6846_().m_11259_(id);
            if (p == null) {
                h.accepted.remove(id);   // back later with a new connection: its acceptance is that one's
            } else if (!h.accepted.containsKey(id) && !awaiting(p)) {
                h.accepted.put(id, now);   // the first tick end after the client accepted the jump's teleport
            }
        }
        if (h.ready >= 0 && loading(server, h, level)) {
            h.ready = -1;   // 2.14.0 (T21): a game stands still again
        }
        if (h.applied >= 0 && h.ready < 0 && crewReady(server, h) && around(server, level, h)) {
            h.ready = now;
            LOG.info("Bons Space Program [ships]: arrival hold in {}: every player ready after {} ticks (ship placed after {})",
                    h.level.m_135782_(), now - h.since, h.applied - h.since);
        }
        if (h.ready < 0 && now % NOTICE_TICKS == 0) {
            tellAboard(server, h, level);
        }
        long limit = ShipsConfig.get(ShipsConfig.ARRIVAL_HOLD_SECONDS) * 20L;
        boolean timeUp = now - h.since >= limit && (now - h.since >= Math.max(limit, LOADING_CAP_TICKS) || !loading(server, h, level));
        if (timeUp && h.ready < 0 && !h.crew.isEmpty() && noneOnline(server, h)) {
            // 2.6.0 (space sweep 4 R3): the whole crew is offline (a solo pilot whose game crashed during the jump): nobody
            // aboard minds a ship that waits, and moving on would leave them in empty air or vacuum when they come back.
            // As after a server stop, the time limit starts again when the first of them is back in this world.
            LOG.info("Bons Space Program [ships]: arrival hold in {}: its whole crew of {} is offline; the ship waits for them",
                    h.level.m_135782_(), h.crew.size());
            h.since = -1;
            return false;
        }
        if (h.ready >= 0 && now - h.ready == SETTLE_TICKS / 2) {
            aboard(server, level, h, now);   // the players' own games hear it before the ship moves
        }
        if (h.ready >= 0 && now - h.ready >= SETTLE_TICKS || timeUp) {
            if (h.ready < 0) {
                LOG.info("Bons Space Program [ships]: arrival hold in {} ended after {} s without every player ready ({} left, ship placed: {})",
                        h.level.m_135782_(), (now - h.since) / 20, h.crew.size(), h.applied >= 0);
            }
            if (h.applied < 0) {
                remount(h);
            }
            aboard(server, level, h, now);
            release(server, level, h);
            return true;
        }
        return false;
    }

    /** Valkyrien Skies has every member at its arrival point in the new world. */
    private static boolean applied(MinecraftServer server, Hold h) {
        for (Member m : h.members) {
            LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips().getById(m.shipId);
            if (ship == null || !h.dimension.equals(ship.getChunkClaimDimension())
                    || ship.getTransform().getPositionInWorld().distance(m.target) > AT_TARGET) {
                return false;
            }
        }
        return true;
    }

    /**
     * 2.14.0 (T1): the chunks where something loose aboard arrived are there. The game knows an animal only once its chunk is: a
     * ship nobody was on moved on after half a second and left its animal behind whenever that chunk took longer. Not every
     * chunk under the ships (T6): a ship wider than what is loaded round its crew would have waited for the time limit.
     */
    private static boolean around(MinecraftServer server, ServerLevel level, Hold h) {
        if (h.loose != null) {
            for (long c : h.loose) {
                if (!there(level, ChunkPos.m_45592_(c), ChunkPos.m_45602_(c))) {
                    return false;
                }
            }
            return true;
        }
        for (Member m : h.members) {
            LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips().getById(m.shipId);
            if (ship == null || !h.dimension.equals(ship.getChunkClaimDimension())) {
                continue;
            }
            AABBdc b = ship.getWorldAABB();
            int maxX = Mth.m_14107_(b.maxX() + 3.0) >> 4;
            int maxZ = Mth.m_14107_(b.maxZ() + 3.0) >> 4;
            for (int x = Mth.m_14107_(b.minX() - 3.0) >> 4; x <= maxX; x++) {
                for (int z = Mth.m_14107_(b.minZ() - 3.0) >> 4; z <= maxZ; z++) {
                    if (!there(level, x, z)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean there(ServerLevel level, int x, int z) {
        return level.m_7726_().m_7131_(x, z) != null && level.m_143319_(ChunkPos.m_45589_(x, z));
    }

    /** The client has not accepted a teleport yet (ServerPlayer.teleportTo into another level leaves isChangingDimension false). */
    private static boolean awaiting(ServerPlayer p) {
        return p.m_8958_() || p.f_8906_ instanceof ArrivalListener l && l.bsp_ships$awaitingTeleport();
    }

    private static boolean crewReady(MinecraftServer server, Hold h) {
        for (UUID id : h.crew) {
            ServerPlayer p = server.m_6846_().m_11259_(id);
            if (p == null || !playerReady(h, p)) {
                return false;   // offline (a client that crashed mid-jump, or not back since a server stop), or still loading
            }
        }
        return true;
    }

    /** 2.6.7: one crew member's game has this hold's world and ships (crewReady's test, per player). */
    private static boolean playerReady(Hold h, ServerPlayer p) {
        Long accepted = h.accepted.get(p.m_20148_());
        if (accepted == null || awaiting(p)) {
            return false;   // the client has not accepted the move into this world yet
        }
        InPlay game = MOVED.get(p.m_20148_());
        if (game == null || !game.runs(accepted, p.f_8924_.m_129921_())) {
            return false;   // no movement after the acceptance yet, or it stands still: loading, or drawing its first picture (T21)
        }
        if (p instanceof PlayerKnownShipsDuck known) {
            for (Member m : h.members) {
                if (!known.vs_isKnownShip(m.shipId)) {
                    return false;   // the server has not sent this ship to that player yet
                }
            }
        }
        return true;
    }

    /** 2.6.7 (J1): a crew member is online in this hold's world, alive, and their game does not have it yet. */
    private static boolean loading(MinecraftServer server, Hold h, ServerLevel level) {
        for (UUID id : h.crew) {
            ServerPlayer p = server.m_6846_().m_11259_(id);
            if (p != null && p.m_6084_() && p.m_9236_() == level && !playerReady(h, p)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 2.6.7 (J4), CrewReturn: a crew member put back aboard a ship that is held already joins that hold, which waits for
     * them as for the rest of its crew (true), instead of moving on while their game still loads. False: not held.
     */
    static boolean join(long shipId, ServerPlayer player) {
        for (Hold h : HOLDS) {
            for (Member m : h.members) {
                if (m.shipId == shipId) {
                    h.crew.add(player.m_20148_());
                    h.names.put(player.m_20148_(), player.m_7755_().getString());
                    h.accepted.remove(player.m_20148_());
                    h.ready = -1;   // every player ready again only once they are
                    return true;
                }
            }
        }
        return false;
    }

    /** 2.6.12 (F9): how often the players aboard a held ship are told whom it waits for (the action bar shows 3 s). */
    private static final int NOTICE_TICKS = 40;

    /**
     * 2.6.12 (space sweep 6 F9): a held ship stood still for up to 90 s, or without limit while its whole crew was offline,
     * and nobody aboard was told why. Every player aboard who is not still loading it sees "Ship held for its crew: waiting
     * for <names>" in the action bar while anyone of the crew is not ready.
     */
    private static void tellAboard(MinecraftServer server, Hold h, ServerLevel level) {
        net.minecraft.network.chat.MutableComponent names = net.minecraft.network.chat.Component.m_237119_();
        int count = 0;
        for (UUID id : h.crew) {
            ServerPlayer p = server.m_6846_().m_11259_(id);
            if (p != null && playerReady(h, p)) {
                continue;
            }
            if (count++ > 0) {
                names.m_130946_(", ");
            }
            if (p != null) {
                names.m_7220_(p.m_5446_());
            } else {
                String name = h.names.get(id);
                names.m_7220_(name != null
                        ? net.minecraft.network.chat.Component.m_237110_("bons_space_program.message.hold.offline", new Object[] {name})
                        : net.minecraft.network.chat.Component.m_237115_("bons_space_program.message.hold.offline_unknown"));
            }
        }
        if (count == 0) {
            return;   // only the ship's own placement is awaited: a moment
        }
        net.minecraft.network.chat.Component text = net.minecraft.network.chat.Component.m_237110_(
                "bons_space_program.message.hold.waiting", new Object[] {names});
        Set<ServerPlayer> told = new HashSet<>();
        for (Member m : h.members) {
            LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips().getById(m.shipId);
            if (ship == null || !h.dimension.equals(ship.getChunkClaimDimension())) {
                continue;
            }
            for (ServerPlayer p : ShipTravel.playersAboard(ship, level)) {
                if (told.add(p) && (!h.crew.contains(p.m_20148_()) || playerReady(h, p))) {
                    p.m_5661_(text, true);
                }
            }
        }
    }

    private static boolean noneOnline(MinecraftServer server, Hold h) {
        for (UUID id : h.crew) {
            if (server.m_6846_().m_11259_(id) != null) {
                return false;
            }
        }
        return true;
    }

    /**
     * 2.6.0 (space sweep 4 R3), PlayerLoggedOutEvent: a crew member of a hold leaves (a crashed game, a timeout, a quit):
     * their place in the ship they stand in is kept (CrewReturn), so that a hold that ends without them does not leave them
     * where the ship arrived: a jump clears Valkyrien Skies' own note of the ship they stand on (EntityTravel.forgetShip),
     * so it could not put them back aboard at login.
     */
    public static boolean loggedOut(ServerPlayer player) {
        for (Hold h : HOLDS) {
            if (!h.crew.contains(player.m_20148_()) || player.m_9236_().m_46472_() != h.level) {
                continue;
            }
            Vector3d at = new Vector3d(player.m_20185_(), player.m_20186_(), player.m_20189_());
            for (Member m : h.members) {
                LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(player.f_8924_).getLoadedShips().getById(m.shipId);
                if (ship == null || ship.getShipAABB() == null) {
                    continue;
                }
                // placed: its own transform; not yet (Valkyrien Skies applies a jump a few ticks late): the arrival's
                Vector3d local = h.applied >= 0 && h.dimension.equals(ship.getChunkClaimDimension())
                        ? ship.getTransform().getWorldToShip().transformPosition(new Vector3d(at))
                        : bons.spaceprogram.lifesupport.ArrivalMap.toShip(m.shipId, at);
                var a = ship.getShipAABB();
                if (local != null && local.x >= a.minX() - 2 && local.x <= a.maxX() + 2 && local.y >= a.minY() - 2
                        && local.y <= a.maxY() + 2 && local.z >= a.minZ() - 2 && local.z <= a.maxZ() + 2) {
                    CrewReturn.get(player.f_8924_).remember(player, m.shipId, local);
                    return true;
                }
            }
        }
        return false;   // 2.6.12 (F3): not the crew of a hold here; ServerEvents asks CrewReturn.loggedOutAboard
    }

    private static void remount(Hold h) {
        for (EntityTravel.Remount r : h.remounts) {
            r.mount();
        }
        h.remounts.clear();
    }

    /** 2.14.0 (T1): everybody aboard counts as aboard. Not before the jump itself is out of the ships' last movement. */
    private static void aboard(MinecraftServer server, ServerLevel level, Hold h, long now) {
        if (h.applied < 0 || now - h.applied < 3) {
            return;
        }
        List<LoadedServerShip> group = new ArrayList<>();
        for (Member m : h.members) {
            LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips().getById(m.shipId);
            if (ship != null && h.dimension.equals(ship.getChunkClaimDimension())) {
                group.add(ship);
            }
        }
        Aboard.keep(level, group, p -> h.crew.contains(p.m_20148_()) ? playerReady(h, p) : !awaiting(p));
    }

    private static void release(MinecraftServer server, ServerLevel level, Hold h) {
        for (Member m : h.members) {
            LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips().getById(m.shipId);
            if (ship == null) {
                continue;   // unloaded meanwhile: still marked settling, let go when it loads (sweepOrphans)
            }
            if (!h.dimension.equals(ship.getChunkClaimDimension())) {
                continue;   // 2.5.1: no longer in this hold's world (another jump took it on)
            }
            let(ship, level, m.velocity, m.omega);
        }
    }

    private static void let(LoadedServerShip ship, ServerLevel level, Vector3dc velocity, Vector3dc omega) {
        LandingRecord record = LandingRecord.peek(ship);
        if (record != null) {
            record.settled();
        }
        ship.setStatic(false);
        ShipTeleporter.restoreMotion(ship, level, velocity, omega);
    }

    /**
     * A loaded ship marked settling that no hold of this run has (a server stop during the hold): 2.5.1 holds it again for
     * the crew saved with it (its time limit starts when the first of them is back); a ship without a saved crew (only something
     * loose was aboard, or 2.4.x held it) waits for the chunks round it, no longer than the time limit.
     */
    private static void sweepOrphans(MinecraftServer server) {
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips()) {
            LandingRecord record = LandingRecord.peek(ship);
            if (record == null || !record.settling() || isHeld(ship.getId())) {
                continue;
            }
            ServerLevel level = null;
            for (ServerLevel l : server.m_129785_()) {
                if (VSGameUtilsKt.getDimensionId(l).equals(ship.getChunkClaimDimension())) {
                    level = l;
                    break;
                }
            }
            if (level == null) {
                continue;
            }
            Vector3dc v = new Vector3d(record.frozenVelocity());
            Vector3dc w = new Vector3d(record.frozenOmega());
            Set<UUID> crew = record.settlingCrew();
            if (enabled()) {
                ship.setStatic(true);   // as it was held; the motion stays saved in the record
                Member m = new Member(ship.getId(), new Vector3d(ship.getTransform().getPositionInWorld()), v, w);
                // 2.14.0 (T1): with nobody to wait for, too: until the chunks round it are there, and whatever is loose aboard with them
                Hold with = beside(server, level, ship, crew);
                if (with != null) {
                    with.members.add(m);
                    with.crew.addAll(crew);
                    with.saved.addAll(crew);
                    with.applied = -1;
                    with.ready = -1;
                } else {
                    with = new Hold(level, List.of(m), new HashSet<>(crew), new ArrayList<>(), null, crew.isEmpty() ? server.m_129921_() : -1L);
                    with.saved = crew;
                    HOLDS.add(with);
                }
                LOG.info("Bons Space Program [ships]: {} ({}) was held after a jump when the server stopped; it waits {}",
                        ship.getSlug(), ship.getId(), crew.isEmpty() ? "until the place around it is loaded" : "for its crew of " + crew.size());
                continue;
            }
            LOG.info("Bons Space Program [ships]: {} ({}) was held after a jump when the server stopped; it moves on", ship.getSlug(),
                    ship.getId());
            Aboard.keep(level, List.of(ship), p -> !awaiting(p));
            let(ship, level, v, w);
        }
    }

    /**
     * 2.14.0 (T6): the hold a ship held at a server stop belongs to: of the same crew, in the same world, with a ship within ten
     * blocks (what jumps together). Each had a hold of its own, so a hull could be let go at full speed while the shuttle docked
     * to it still stood still. Holds that the ship lies between become one.
     */
    private static Hold beside(MinecraftServer server, ServerLevel level, LoadedServerShip ship, Set<UUID> crew) {
        AABBdc a = ship.getWorldAABB();
        Hold found = null;
        for (Hold h : HOLDS) {
            if (h.saved == null || h.level != level.m_46472_() || !h.saved.equals(crew) && java.util.Collections.disjoint(h.saved, crew)) {
                continue;
            }
            for (Member m : h.members) {
                LoadedServerShip other = VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips().getById(m.shipId);
                AABBdc b = other == null ? null : other.getWorldAABB();
                if (b == null || b.minX() > a.maxX() + 10.0 || b.maxX() < a.minX() - 10.0 || b.minY() > a.maxY() + 10.0 || b.maxY() < a.minY() - 10.0
                        || b.minZ() > a.maxZ() + 10.0 || b.maxZ() < a.minZ() - 10.0) {
                    continue;
                }
                if (found == null) {
                    found = h;
                } else {
                    found.members.addAll(h.members);   // the other one ends at the next tick: it has no ship left
                    found.crew.addAll(h.crew);
                    found.saved.addAll(h.saved);
                    h.members.clear();
                }
                break;
            }
        }
        return found;
    }

    static void clear() {
        HOLDS.clear();
        MOVED.clear();
    }
}
