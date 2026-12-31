package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.api.TravelEvent;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Ships travelling between Cosmic Horizons' worlds, run at the end of every level tick (server thread).
 *
 * <p><b>Leaving</b> (any world with an atmosphere entry, the overworld included): a moving ship whose origin rises past
 * atmosphere_y - 10 goes to the world above, 120 blocks over the matching planet's top, turned like that planet, unless
 * it has just landed there (then it may climb to atmosphere_y + 128 first, so it can come down without bouncing).
 *
 * <p><b>Arriving</b> (star systems): a moving ship (or one frozen for its landing menu) within 128 blocks of a planet's
 * surface descends into that planet's world at its atmosphere_y, above the spot it last launched from (HISTORY), a
 * spot its commander picks (PLAYER_MENU), or the first time a random spot first_landing chunks from 0,0. A ship that
 * has just left a planet is not caught by it again until it is more than 128 blocks clear or touches it.
 *
 * <p>Ships are processed largest first, so a big ship takes the small ones near it along instead of the other way
 * round. Static ships never travel (except frozen ones). Players near a planet see how far they are from entering it.
 *
 * <p><b>Between star systems</b> (2.1.0): Cosmic Horizons' planet selector, pressed by a pilot on a ship (ShipLightspeed).
 */
public final class ShipTravel {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    public static final double CAPTURE_RANGE = 128.0;
    static final double FREEZE_RANGE = 16.0;
    static final double HINT_RANGE = 256.0;
    static final double ARRIVAL_ABOVE_TOP = 120.0;
    static final double EXIT_MARGIN = 10.0;
    public static final double LANDED_CLIMB = 128.0;
    /** Whole blocks (2.0.0 showed tenths, which changed every tick on a moving ship). */
    private static final DecimalFormat DISTANCE = new DecimalFormat("0");

    private static long groupedAt = Long.MIN_VALUE;
    private static Map<String, List<LoadedServerShip>> shipsByDim = Map.of();

    private ShipTravel() {
    }

    public static void tick(ServerLevel level) {
        if (!SpaceWorlds.cosmosLoaded()) {
            return;
        }
        if (ShipsConfig.on(ShipsConfig.DISABLE_TELEPORT)) {
            ShipLightspeed.forget(level);
            return;
        }
        // jumps asked for through Cosmic Horizons' planet selector since the last tick (2.1.0)
        ShipLightspeed.runQueued(level);
        WorldInfo info = SpaceWorlds.of(level);
        boolean exits = info.upper() != null;
        if (!exits && !info.hasPlanets()) {
            return;
        }
        List<LoadedServerShip> ships = ships(level);
        if (exits && !ships.isEmpty()) {
            leave(level, info, ships);
        }
        if (info.hasPlanets()) {
            arrive(level, info, ships(level));
        }
    }

    /** Loaded ships of {@code level}, grouped once per server tick and re-checked (a ship may have jumped since). */
    private static List<LoadedServerShip> ships(ServerLevel level) {
        MinecraftServer server = level.m_7654_();
        long tick = server.m_129921_();
        if (tick != groupedAt) {
            Map<String, List<LoadedServerShip>> map = new HashMap<>();
            for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips()) {
                map.computeIfAbsent(ship.getChunkClaimDimension(), d -> new ArrayList<>()).add(ship);
            }
            shipsByDim = map;
            groupedAt = tick;
        }
        String dim = VSGameUtilsKt.getDimensionId(level);
        List<LoadedServerShip> list = shipsByDim.getOrDefault(dim, List.of());
        List<LoadedServerShip> out = new ArrayList<>(list.size());
        for (LoadedServerShip ship : list) {
            if (dim.equals(ship.getChunkClaimDimension())) {
                out.add(ship);
            }
        }
        return out;
    }

    private static void leave(ServerLevel level, WorldInfo info, List<LoadedServerShip> ships) {
        ServerLevel space = level.m_7654_().m_129880_(info.upper());
        if (space == null) {
            return;
        }
        Planet planet = SpaceWorlds.of(space).planet(level.m_46472_());
        if (planet == null) {
            return;
        }
        double atmosphere = info.atmosphereY();
        ShipTeleporter jump = null;
        for (LoadedServerShip ship : ships) {
            if (ship.isStatic() || jump != null && jump.has(ship)) {
                continue;
            }
            Vector3dc pos = ship.getTransform().getPositionInWorld();
            if (pos.y() + EXIT_MARGIN < atmosphere) {
                LandingRecord record = LandingRecord.peek(ship);
                if (record != null && record.landing) {
                    record.landing = false;
                }
                continue;
            }
            LandingRecord record = LandingRecord.get(ship);
            if (record.landing && pos.y() < atmosphere + LANDED_CLIMB) {
                continue;
            }
            Vector3d target = new Vector3d(0.0, planet.radius() + ARRIVAL_ABOVE_TOP, 0.0);
            planet.rotation().transform(target).add(planet.position());
            Quaterniond turn = new Quaterniond(planet.rotation());
            if (jump == null) {
                jump = new ShipTeleporter(level, space, false);
            }
            if (!jump.fits(ship)) {
                continue;   // 2.6.11 (space sweep 6 F1): it would lose blocks up there, so it stays (ShipFit told its crew)
            }
            MinecraftForge.EVENT_BUS.post(new TravelEvent.PlanetToSpace(level.m_46472_(), new Vector3d(pos), info.upper(), target, turn));
            LOG.info("Bons Space Program [ships]: {} ({}) leaves {} for {}", ship.getSlug(), ship.getId(), level.m_46472_().m_135782_(),
                    info.upper().m_135782_());
            jump.add(ship, target, turn, null);
        }
        if (jump != null) {
            for (LoadedServerShip ship : jump.pending()) {
                Vector3dc p = ship.getTransform().getPositionInWorld();
                LandingRecord.get(ship).launched(level.m_46472_(), new ChunkPos(SectionPos.m_235865_(p.x()), SectionPos.m_235865_(p.z())));
            }
            jump.finish();
        }
    }

    /** 2.6.0 (R3): the ship this record waits beside is loaded and its descent still waits for its landing site. */
    private static boolean leadWaiting(ServerLevel level, LandingRecord record) {
        if (record.waitingWith == 0L) {
            return false;
        }
        LoadedServerShip lead = VSGameUtilsKt.getShipObjectWorld(level.m_7654_()).getLoadedShips().getById(record.waitingWith);
        LandingRecord leadRecord = lead == null ? null : LandingRecord.peek(lead);
        return leadRecord != null && leadRecord.pending != null;
    }

    private static void arrive(ServerLevel level, WorldInfo info, List<LoadedServerShip> ships) {
        boolean sphere = ShipsConfig.on(ShipsConfig.SPHERE_PLANETS);
        ShipsConfig.LandingMode mode = ShipsConfig.get(ShipsConfig.LANDING_MODE);
        Map<ResourceKey<Level>, ShipTeleporter> jumps = new LinkedHashMap<>();
        Map<ServerPlayer, WorldInfo.Nearest> hints = new HashMap<>();
        boolean hint = ShipsConfig.on(ShipsConfig.ENTERING_PLANET_HINT);
        long now = level.m_7654_().m_129921_();
        if (hint) {
            for (ServerPlayer player : level.m_8795_(p -> p.getClass() == ServerPlayer.class && !p.m_5833_())) {
                // on foot on a fast ship: where they really are, not where the server last heard of them
                net.minecraft.world.phys.AABB real = bons.spaceprogram.ships.helm.Aboard.box(player);
                net.minecraft.world.phys.Vec3 at = real == null ? player.m_20182_() : real.m_82399_();
                WorldInfo.Nearest n = info.nearest(at.f_82479_, at.f_82480_, at.f_82481_, sphere);
                if (n != null && n.distance() < HINT_RANGE) {
                    hints.put(player, n);
                }
            }
        }
        ships.sort((a, b) -> {
            int byVolume = Double.compare(volume(b.getWorldAABB()), volume(a.getWorldAABB()));
            return byVolume != 0 ? byVolume : Long.compare(a.getId(), b.getId());
        });
        for (LoadedServerShip ship : ships) {
            if (taken(jumps, ship)) {
                continue;
            }
            Vector3d centre = ship.getWorldAABB().center(new Vector3d());
            WorldInfo.Nearest nearest = info.nearest(centre.x, centre.y, centre.z, sphere);
            if (nearest == null) {
                continue;
            }
            Planet planet = nearest.planet();
            ServerLevel target = level.m_7654_().m_129880_(planet.dimension());
            if (target == null) {
                continue;
            }
            double distance = nearest.distance();
            if (distance > CAPTURE_RANGE) {
                LandingRecord record = LandingRecord.peek(ship);
                if (record != null) {
                    record.pending = null;
                    if (record.commander != null) {
                        CosmicLanding.release(record.commander, ship);
                        CosmicLanding.choosing(record.commander, false);
                        if (hint && distance < HINT_RANGE) {
                            hints.put(record.commander, nearest);
                        }
                        // 2.1.1 (SHIPS-03): picked again on the way back in, so choosing(true) runs again (2.1.0 kept the
                        // commander and reopened the menu with Cosmic Horizons' collision still on)
                        record.commander = null;
                    }
                    record.launching = false;
                    record.menuShown = false;
                    record.declined = false;
                    // 2.6.0 (space sweep 4 R3): frozen for a landing out here = beside a lead whose descent waits for its site
                    // (LandingPrep), which takes it down too. With the lead gone, or after a restart (frozen is saved,
                    // waitingWith is not), nothing else ever let it go: it stayed static for good.
                    if (record.frozen && !leadWaiting(level, record)) {
                        LOG.info("Bons Space Program [ships]: {} ({}) was frozen beside a landing that no longer waits; let go",
                                ship.getSlug(), ship.getId());
                        record.unfreeze(ship);
                    }
                }
                continue;
            }
            LandingRecord record = LandingRecord.get(ship);
            if (record.waitingWith != 0L) {
                LoadedServerShip lead = VSGameUtilsKt.getShipObjectWorld(level.m_7654_()).getLoadedShips().getById(record.waitingWith);
                LandingRecord leadRecord = lead == null ? null : LandingRecord.peek(lead);
                if (leadRecord != null && leadRecord.pending != null) {
                    continue;   // 2.4.0: frozen beside its lead while the lead's landing site loads; goes down with it
                }
                record.waitingWith = 0L;
            }
            if (record.launching && distance > 0.0) {
                continue;
            }
            if (ship.isStatic() && !record.frozen) {
                continue;
            }
            if (record.declined) {
                continue;   // its commander closed the landing menu: no landing until it has been out of range (SHIPS-03)
            }
            // 2.4.0 (JOURNEY): a descent already decided waits, frozen, until its landing site is loaded (LandingPrep)
            LandingRecord.Pending pending = record.pending;
            if (pending != null) {
                if (pending.dimension().equals(planet.dimension())) {
                    if (!LandingPrep.waiting(level, target, ship, pending, now) && landingFits(level, target, ship, record)) {
                        descend(level, ship, record, planet, target, pending.pos(), pending.turn(), pending.how(), jumps);
                    }
                    continue;
                }
                record.pending = null;
            }
            // 2.10.0: a ship its Navigator takes down has its landing spot already
            if (mode.openMenu && !(record.guided && record.commander == null) && (record.commander == null || !record.commander.m_6084_() || record.commander.m_9236_() != level)) {
                ServerPlayer previous = record.commander;
                ServerPlayer nearestPlayer = playerAboard(ship, level);
                if (previous != null && previous != nearestPlayer) {
                    // 2.1.1 (SHIPS-03): the commander who left (logged out, died, another world) gets planet entry back;
                    // 2.1.0 picked a new commander and left the old one's Cosmic Horizons collision off for good
                    CosmicLanding.choosing(previous, false);
                }
                record.commander = nearestPlayer;
                record.menuShown = false;
                if (nearestPlayer == null) {
                    if (!mode.useHistory) {
                        continue;
                    }
                } else {
                    CosmicLanding.choosing(nearestPlayer, true);
                }
            }
            ChunkPos chunk;
            boolean first = false;
            if (record.commander != null) {
                if (record.menuShown && !CosmicLanding.isOpenFor(record.commander, ship)) {
                    // 2.1.1 (SHIPS-03): the commander closed the menu (2.1.0 reopened it every tick, so Esc did nothing):
                    // planet entry back, the ship let go, no menu again until it has been out of capture range
                    CosmicLanding.choosing(record.commander, false);
                    record.commander.m_5661_(Component.m_237110_("bons_space_program.message.landing.declined",
                            new Object[] {(int) CAPTURE_RANGE}), false);
                    record.commander = null;
                    record.menuShown = false;
                    record.declined = true;
                    record.unfreeze(ship);
                    continue;
                }
                if (!ship.isStatic() && distance <= FREEZE_RANGE) {
                    record.freeze(ship);
                }
                CosmicLanding.open(record.commander, ship);
                record.menuShown = true;
                chunk = CosmicLanding.picked(record.commander, ship);
                if (chunk == null) {
                    continue;
                }
            } else {
                chunk = record.launchPosition(planet.dimension());
                if (chunk == null) {
                    chunk = ChunkPos.f_186419_;
                    first = true;
                }
            }
            int accuracy = ShipsConfig.get(first ? ShipsConfig.FIRST_LANDING_RANGE : ShipsConfig.LANDING_ACCURACY);
            int[] ring = ringOffset(level.f_46441_, accuracy);
            Vector3d pos = new Vector3d(SectionPos.m_123223_(chunk.f_45578_ + ring[0]), arrivalY(info.world(planet.dimension()), target),
                    SectionPos.m_123223_(chunk.f_45579_ + ring[1]));
            Quaterniond turn = new Quaterniond(planet.approachFace(centre.x, centre.y, centre.z).m_253075_());
            planet.rotation().mul(turn, turn).conjugate();
            String how = record.commander != null ? "chosen" : first ? "first" : "remembered";
            if (!landingFits(level, target, ship, record)) {
                continue;
            }
            if (LandingPrep.enabled() && !LandingPrep.ready(target, pos)) {
                waitForSite(level, target, ship, record, planet, pos, turn, how, now);
                continue;
            }
            descend(level, ship, record, planet, target, pos, turn, how, jumps);
        }
        for (ShipTeleporter jump : jumps.values()) {
            for (LoadedServerShip ship : jump.pending()) {
                LandingRecord record = LandingRecord.get(ship);
                if (record.commander != null) {
                    CosmicLanding.choosing(record.commander, false);
                    record.commander = null;
                }
                record.menuShown = false;
                record.landed();
            }
            jump.finish();
        }
        sendHints(level, hints);
    }

    /**
     * 2.6.11 (space sweep 6 F1): asked where a descent is decided, and again before a decided one goes down: a group that
     * would lose blocks in the planet's world does not land (ShipFit logs it and tells the crew). The landing is called
     * off as if its commander had closed the menu: no menu and no landing until the ship has been out of capture range
     * once, the commander gets Cosmic Horizons' planet entry back, a ship frozen for the landing is let go (its frozen
     * group members find their lead's descent gone and are let go by the same check).
     */
    private static boolean landingFits(ServerLevel level, ServerLevel target, LoadedServerShip ship, LandingRecord record) {
        if (new ShipTeleporter(level, target, true).fits(ship)) {
            return true;
        }
        record.pending = null;
        if (record.commander != null) {
            CosmicLanding.release(record.commander, ship);
            CosmicLanding.choosing(record.commander, false);
            record.commander = null;
        }
        record.menuShown = false;
        record.declined = true;
        if (record.frozen) {
            record.unfreeze(ship);
        }
        return false;
    }

    /**
     * 2.4.0: the decided descent waits, frozen at the edge of the atmosphere, until LandingPrep has loaded its site (2.6.12:
     * one method for the first decision and for a site stepped aside by ShipTeleporter, space sweep 6 F7).
     */
    private static void waitForSite(ServerLevel level, ServerLevel target, LoadedServerShip ship, LandingRecord record, Planet planet,
                                    Vector3d pos, Quaterniond turn, String how, long now) {
        record.pending = new LandingRecord.Pending(planet.dimension(), pos, turn, how, now);
        LandingPrep.request(target, pos, ship.getId());
        if (!ship.isStatic()) {
            record.freeze(ship);   // waits at the edge of the atmosphere, its motion kept for the descent
        }
        for (LoadedServerShip member : new ShipTeleporter(level, target, true).groupOf(ship)) {
            if (member.getId() != ship.getId()) {
                LandingRecord m = LandingRecord.get(member);
                m.waitingWith = ship.getId();
                if (!member.isStatic()) {
                    m.freeze(member);   // joined and nearby ships wait with it (a propeller on a bearing, a lander)
                }
            }
        }
        if (record.commander != null && CosmicLanding.isOpenFor(record.commander, ship)) {
            record.commander.m_6915_();   // the pick is made: close the landing menu while the site loads
        }
        LOG.info("Bons Space Program [ships]: {} ({}) waits for its landing site at {} {} in {} ({} landing)", ship.getSlug(),
                ship.getId(), (int) Math.floor(pos.x), (int) Math.floor(pos.z), planet.dimension().m_135782_(), how);
    }

    /** Queue the descent of {@code ship} (and its group) to {@code pos} in the planet's world. */
    private static void descend(ServerLevel level, LoadedServerShip ship, LandingRecord record, Planet planet, ServerLevel target, Vector3d pos,
                                Quaterniond turn, String how, Map<ResourceKey<Level>, ShipTeleporter> jumps) {
        record.pending = null;
        ShipTeleporter jump = jumps.computeIfAbsent(planet.dimension(), d -> new ShipTeleporter(level, target, true));
        jump.add(ship, pos, turn, null);
        Vector3dc step = jump.takeDeferred();
        if (step != null) {
            // 2.6.12 (space sweep 6 F7): another ship stands at the site, the group arrives beside it, and that new site is
            // not loaded yet: the descent waits for it (2.6.8 went down in the same tick and generated terrain under the crew)
            Vector3d stepped = new Vector3d(pos).add(step);
            LOG.info("Bons Space Program [ships]: {} ({}) would arrive beside another ship in {}; it waits for the site {} blocks to the side",
                    ship.getSlug(), ship.getId(), planet.dimension().m_135782_(), Math.round(step.length()));
            waitForSite(level, target, ship, record, planet, stepped, turn, how, level.m_7654_().m_129921_());
            return;
        }
        if (!jump.has(ship)) {
            return;   // not queued (ShipFit refused it and called the landing off)
        }
        MinecraftForge.EVENT_BUS.post(new TravelEvent.SpaceToPlanet(level.m_46472_(), new Vector3d(ship.getTransform().getPositionInWorld()),
                planet.dimension(), pos, turn));
        LOG.info("Bons Space Program [ships]: {} ({}) descends to {} at {} {} ({} landing)", ship.getSlug(), ship.getId(),
                planet.dimension().m_135782_(), (int) Math.floor(pos.x), (int) Math.floor(pos.z), how);
    }

    /**
     * 2.6.12 (space sweep 6 F10): where a descent into {@code target} starts: the planet world's atmosphere_y (the height its
     * ships leave it at). A planet without an atmospheric_collision_data entry has none, and its 0.0 put arriving ships at
     * y 0, inside the ground: they start 32 blocks under that world's build top instead (logged once per world).
     */
    private static double arrivalY(WorldInfo world, ServerLevel target) {
        if (world.upper() != null) {
            return world.atmosphereY();
        }
        double y = target.m_151558_() - 32.0;
        if (NO_ATMOSPHERE_LOGGED.add(world.dimension())) {
            LOG.warn("Bons Space Program [ships]: {} has no atmosphere entry in Cosmic Horizons' data; ships descending there start at y {}",
                    world.dimension().m_135782_(), (int) y);
        }
        return y;
    }

    private static final java.util.Set<ResourceKey<Level>> NO_ATMOSPHERE_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Server tick end (ServerEvents): held arrivals (2.4.0, ArrivalHold). */
    public static void afterTick(MinecraftServer server) {
        if (SpaceWorlds.cosmosLoaded()) {
            ArrivalHold.tick(server);
        }
    }

    /** Server stop: holds of this run end (held ships are saved as such and let go when they load again). */
    public static void stopped() {
        ArrivalHold.clear();
        CrewReturn.clear();
        ShipFit.clear();
        // 2.6.12 (space sweep 6 F10): the last tick's ships were kept past the stop. A world opened next in the same game
        // (single player) starts its tick count at 0 again and, at a tick number equal to the old one, was handed the old
        // server's ships for that tick
        shipsByDim = Map.of();
        groupedAt = Long.MIN_VALUE;
        NO_ATMOSPHERE_LOGGED.clear();
    }

    /**
     * The approach hint, "Entering Mars | 41m" (SHIPS-12 / JOURNEY-12): the planet's translated name (the cargo cards'
     * StarSystems.planetName), sent when the text changes (at most every HINT_MIN_GAP ticks) and repeated unchanged only
     * every HINT_REFRESH ticks so it does not fade; 2.0.0 sent it to every player near a planet every tick with the raw
     * dimension id, which also overwrote the wrench readout and the boots message.
     * 2.14.0 (bug sweep T10): only while it comes nearer. Whoever had just left the Earth read "Entering Earth" all the way out.
     * A player's place jumps back and forth by some blocks on a fast ship: they come nearer once they are HINT_TURN blocks
     * nearer than they have been, and go away once they are as much further off again.
     */
    private static void sendHints(ServerLevel level, Map<ServerPlayer, WorldInfo.Nearest> hints) {
        long now = level.m_7654_().m_129921_();
        hints.forEach((player, n) -> {
            String planet = n.planet().dimension().m_135782_().toString();
            SentHint last = SENT_HINTS.get(player);
            if (last == null || !last.planet().equals(planet)) {
                last = new SentHint("", now - HINT_MIN_GAP, planet, n.distance(), false);
            }
            boolean nearer = last.nearer() ? n.distance() < last.turn() + HINT_TURN : n.distance() <= last.turn() - HINT_TURN;
            double turn = nearer != last.nearer() ? n.distance() : nearer ? Math.min(last.turn(), n.distance()) : Math.max(last.turn(), n.distance());
            if (!nearer) {
                SENT_HINTS.put(player, new SentHint("", now - HINT_MIN_GAP, planet, turn, false));
                return;
            }
            String distance = DISTANCE.format(Math.max(n.distance() - CAPTURE_RANGE, 0.0));
            String key = planet + "|" + distance;
            long since = now - last.tick();
            if (key.equals(last.key()) ? since < HINT_REFRESH : since < HINT_MIN_GAP) {
                SENT_HINTS.put(player, new SentHint(last.key(), last.tick(), planet, turn, true));
                return;
            }
            SENT_HINTS.put(player, new SentHint(key, now, planet, turn, true));
            player.m_5661_(Component.m_237110_("bons_space_program.message.planet.entering",
                    new Object[] {bons.spaceprogram.logistics.StarSystems.planetName(n.planet().dimension()), distance}), true);
        });
        // a player who left the hint range here starts fresh next time
        SENT_HINTS.keySet().removeIf(p -> p.m_9236_() == level && !hints.containsKey(p));
    }

    /** {@code key}, {@code tick}: the text sent last; {@code nearer}: they come nearer; {@code turn}: the nearest they came since, or else the furthest they were. */
    private record SentHint(String key, long tick, String planet, double turn, boolean nearer) {
    }

    private static final Map<ServerPlayer, SentHint> SENT_HINTS = new java.util.WeakHashMap<>();
    /** Ticks between two different hint texts at most (a moving ship changes the distance every tick). */
    private static final int HINT_MIN_GAP = 5;
    /** An unchanged hint is sent again after this many ticks (the action bar shows a text for 60 ticks). */
    private static final int HINT_REFRESH = 50;
    /** Blocks nearer or further off before a player counts as having turned round. */
    private static final double HINT_TURN = 10.0;

    private static boolean taken(Map<ResourceKey<Level>, ShipTeleporter> jumps, LoadedServerShip ship) {
        for (ShipTeleporter t : jumps.values()) {
            if (t.has(ship)) {
                return true;
            }
        }
        return false;
    }

    private static double volume(AABBdc b) {
        return (b.maxX() - b.minX()) * (b.maxY() - b.minY()) * (b.maxZ() - b.minZ());
    }

    /** A random chunk offset on the square ring at Manhattan-ish "radius" {@code distance}: |x| + |z| = distance. */
    static int[] ringOffset(RandomSource random, int distance) {
        if (distance <= 0) {
            return new int[] {0, 0};
        }
        int x = random.m_188503_(distance + 1);
        int z = distance - x;
        return new int[] {random.m_188499_() ? x : -x, random.m_188499_() ? z : -z};
    }

    /** The nearest real player (no fake players, no spectators) within 10 blocks of the ship who is not on another ship. */
    static ServerPlayer playerAboard(LoadedServerShip ship, ServerLevel level) {
        AABBdc box = ship.getWorldAABB();
        double cx = (box.minX() + box.maxX()) / 2.0;
        double cy = (box.minY() + box.maxY()) / 2.0;
        double cz = (box.minZ() + box.maxZ()) / 2.0;
        ServerPlayer best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ServerPlayer p : playersAboard(ship, level)) {
            net.minecraft.world.phys.AABB real = bons.spaceprogram.ships.helm.Aboard.box(p);
            double d = (real == null ? p.m_20182_() : new net.minecraft.world.phys.Vec3(real.m_82399_().f_82479_, real.f_82289_, real.m_82399_().f_82481_))
                    .m_82531_(cx, cy, cz);
            if (d < bestDistance) {
                best = p;
                bestDistance = d;
            }
        }
        return best;
    }

    /** Every real player (no fake players, no spectators) within 10 blocks of the ship who is not on another ship. */
    static java.util.List<ServerPlayer> playersAboard(LoadedServerShip ship, ServerLevel level) {
        AABBdc box = ship.getWorldAABB();
        java.util.List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.m_6907_()) {
            if (p.getClass() != ServerPlayer.class || p.m_5833_()) {
                continue;
            }
            // 2.14.0: the server has somebody who walks the deck of a fast ship up to a second's way behind it
            net.minecraft.world.phys.AABB real = bons.spaceprogram.ships.helm.Aboard.box(p);
            net.minecraft.world.phys.AABB bb = real != null ? real : p.m_20191_();
            if ((bb.f_82291_ < box.minX() - 10 || bb.f_82288_ > box.maxX() + 10 || bb.f_82292_ < box.minY() - 10 || bb.f_82289_ > box.maxY() + 10
                    || bb.f_82293_ < box.minZ() - 10 || bb.f_82290_ > box.maxZ() + 10)
                    && !bons.spaceprogram.frontier.air.SafetyLines.holds(p, ship.getId())) {   // 2.19.0 (DS5): on its safety line
                continue;
            }
            Entity root = p.m_20201_();
            Ship on = VSGameUtilsKt.getShipManagingPos(level, root.m_20183_());
            if (on != null && on.getId() != ship.getId()) {
                continue;
            }
            out.add(p);
        }
        return out;
    }
}
