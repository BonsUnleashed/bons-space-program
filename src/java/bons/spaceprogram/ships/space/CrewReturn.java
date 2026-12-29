package bons.spaceprogram.ships.space;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.internal.world.VsiServerShipWorld;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.6.0 (space sweep 4 R3): a crew member whose game dropped out during an arrival hold comes back aboard.
 *
 * <p>A jump clears Valkyrien Skies' note of the ship a player stands on (EntityTravel.forgetShip, against a second move by
 * the whole jump), and Valkyrien Skies uses that note to put a returning player back on their ship. A player who logged
 * out during the hold (a crashed game, a timeout) before standing on the deck again was therefore saved where the ship
 * arrived; when the hold ended without them the ship moved on, and they came back to empty air or vacuum. ArrivalHold
 * keeps their place in the ship at such a logout (here, in the overworld's saved data, for KEEP_TICKS); when they log in
 * anywhere else than that place on the ship as it is now, they are put back there at the end of that tick, and a moving
 * ship stands still for them as after a jump (an ArrivalHold with them as its crew, saved as held), until their game has
 * it; then it gets its motion back.
 */
public final class CrewReturn extends SavedData {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String FILE = "bons_space_program_crew_return";
    /** Places older than this (game ticks: 30 days) are forgotten at login. */
    private static final long KEEP_TICKS = 20L * 60L * 60L * 24L * 30L;
    /** Within this many blocks of their place a player counts as aboard already (Valkyrien Skies may have put them there). */
    private static final double ON_SPOT = 2.0;
    /** A ship slower than this (m/s, rad/s) is not held for the returning player: it is not going anywhere. */
    private static final double MOVING = 0.5;
    private static final double TURNING = 0.05;
    private static final List<UUID> LOGGED_IN = new ArrayList<>();
    private final Map<UUID, CompoundTag> places = new HashMap<>();

    static CrewReturn get(MinecraftServer server) {
        return server.m_129880_(Level.f_46428_).m_8895_().m_164861_(CrewReturn::load, CrewReturn::new, FILE);
    }

    private static CrewReturn load(CompoundTag tag) {
        CrewReturn out = new CrewReturn();
        CompoundTag all = tag.m_128469_("Places");
        for (String key : all.m_128431_()) {
            try {
                out.places.put(UUID.fromString(key), all.m_128469_(key));
            } catch (IllegalArgumentException notAPlayer) {
                // not a player id: ignored
            }
        }
        return out;
    }

    @Override
    public CompoundTag m_7176_(CompoundTag tag) {
        CompoundTag all = new CompoundTag();
        places.forEach((id, place) -> all.m_128365_(id.toString(), place));
        tag.m_128365_("Places", all);
        return tag;
    }

    /** ArrivalHold.loggedOut: {@code player} left during a hold, standing at {@code local} in ship {@code shipId}. */
    void remember(ServerPlayer player, long shipId, Vector3dc local) {
        remember(player, shipId, local, true);
    }

    private void remember(ServerPlayer player, long shipId, Vector3dc local, boolean hold) {
        CompoundTag place = new CompoundTag();
        place.m_128356_("Ship", shipId);
        place.m_128347_("X", local.x());
        place.m_128347_("Y", local.y());
        place.m_128347_("Z", local.z());
        place.m_128350_("Yaw", player.m_146908_());
        place.m_128356_("Tick", player.f_8924_.m_129880_(Level.f_46428_).m_46467_());
        places.put(player.m_20148_(), place);
        m_77762_();
        if (hold) {
            LOG.info("Bons Space Program [ships]: {} left during an arrival hold; their place in ship {} is kept for their return",
                    player.m_7755_().getString(), shipId);
        } else {
            LOG.debug("Bons Space Program [ships]: {} left aboard ship {}; their place in it is kept for their return",
                    player.m_7755_().getString(), shipId);
        }
    }

    /**
     * 2.6.12 (space sweep 6 F3), PlayerLoggedOutEvent when no arrival hold kept the player's place: a player who logs out
     * aboard a ship (seated on it, standing on its deck, or inside its hull) has their place in it kept too. 2.6.11 kept it
     * only for the crew of an arrival hold: a crew member who logged out aboard while someone else flew the ship to another
     * world, or a solo pilot whose game dropped out while the descent waited for its site, came back at the ship's new
     * coordinates in the OLD world (Valkyrien Skies' reconnect takes the ship's position and not its dimension), in rock, in
     * the air or in open space. At login they are now put back aboard the ship, in whatever world it is (putBack; nothing
     * happens when Valkyrien Skies has put them in place already).
     */
    public static void loggedOutAboard(ServerPlayer player) {
        if (!player.m_6084_() || player.m_5833_() || !(player.m_9236_() instanceof ServerLevel level)) {
            return;   // dead (they respawn at login) or a spectator
        }
        VsiServerShipWorld world = VSGameUtilsKt.getShipObjectWorld(player.f_8924_);
        String dimension = VSGameUtilsKt.getDimensionId(level);
        Vector3d at = new Vector3d(player.m_20185_(), player.m_20186_(), player.m_20189_());
        LoadedServerShip ship = null;
        // seated: the seat lives in the ship's shipyard
        net.minecraft.world.entity.Entity vehicle = player.m_20202_();
        if (vehicle != null) {
            ship = VSGameUtilsKt.getShipObjectManagingPos(level, vehicle.m_20185_(), vehicle.m_20186_(), vehicle.m_20189_());
        }
        // standing: Valkyrien Skies' note of the ship under the player's feet, if it is recent
        if (ship == null && player instanceof org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider p) {
            org.valkyrienskies.mod.common.util.EntityDraggingInformation info = p.getDraggingInformation();
            Long id = info.getLastShipStoodOn();
            if (id == null) {
                id = info.getLastShipStoodOnServerWriteOnly();
            }
            if (id != null && info.getTicksSinceStoodOnShip() <= STOOD_TICKS) {
                ship = world.getLoadedShips().getById(id);
            }
        }
        // inside the hull without touching the deck (a jump just placed them, floating in a zero-g hull): a ship whose box
        // holds them. 2.6.17 (bug sweep B1): only strictly inside the box (no 2-block margin), and only someone who is not
        // standing on the world's own ground or swimming. 2.6.12 also took a player standing on the ground beside or under a
        // parked ship (within 2 blocks of its box); at their next login, up to 30 days later, they were put "back" beside
        // that ship wherever it had flown since: another planet, open space, mid-air.
        if (ship == null && !player.m_20069_() && !player.m_20077_() && !onWorldGround(level, player)) {
            for (org.valkyrienskies.core.api.ships.Ship s : VSGameUtilsKt.getShipsIntersecting(level, player.m_20191_())) {
                LoadedServerShip loaded = world.getLoadedShips().getById(s.getId());
                if (loaded != null && insideStrict(loaded, local(loaded, level, at))) {
                    ship = loaded;
                    break;
                }
            }
        }
        if (ship == null || !dimension.equals(ship.getChunkClaimDimension()) || ship.getShipAABB() == null) {
            return;
        }
        Vector3d local = local(ship, level, at);
        if (!inside(ship, local)) {
            return;
        }
        get(player.f_8924_).remember(player, ship.getId(), local, false);
    }

    /** Valkyrien Skies' own window for "stands on a ship" (EntityDraggingInformation.TICKS_TO_DRAG_ENTITIES). */
    private static final int STOOD_TICKS = org.valkyrienskies.mod.common.util.EntityDraggingInformation.TICKS_TO_DRAG_ENTITIES;

    private static Vector3d local(LoadedServerShip ship, ServerLevel level, Vector3d at) {
        if (VSGameUtilsKt.isBlockInShipyard(level, at.x, at.y, at.z)) {
            return new Vector3d(at);
        }
        return ship.getTransform().getWorldToShip().transformPosition(new Vector3d(at));
    }

    /** 2.6.17 (B1): inside the box of the ship's blocks (ship space), no margin. */
    private static boolean insideStrict(LoadedServerShip ship, Vector3dc local) {
        var a = ship.getShipAABB();
        return a != null && local.x() >= a.minX() && local.x() <= a.maxX() + 1 && local.y() >= a.minY()
                && local.y() <= a.maxY() + 1 && local.z() >= a.minZ() && local.z() <= a.maxZ() + 1;
    }

    /**
     * 2.6.17 (B1): a world block with a collision shape within 2 blocks under the player's feet (the world's own blocks, not
     * a ship's: those live in the shipyard). Someone standing there is on the ground, not aboard a ship whose box holds them.
     */
    private static boolean onWorldGround(ServerLevel level, ServerPlayer player) {
        for (int dy = 0; dy <= 2; dy++) {
            net.minecraft.core.BlockPos p = net.minecraft.core.BlockPos.m_274561_(player.m_20185_(), player.m_20186_() - 0.05 - dy, player.m_20189_());
            if (!level.m_8055_(p).m_60812_(level, p).m_83281_()) {
                return true;
            }
        }
        return false;
    }

    /** Within 2 blocks of the ship's blocks (ship space), as ArrivalHold.loggedOut. */
    private static boolean inside(LoadedServerShip ship, Vector3dc local) {
        var a = ship.getShipAABB();
        return a != null && local.x() >= a.minX() - 2 && local.x() <= a.maxX() + 2 && local.y() >= a.minY() - 2
                && local.y() <= a.maxY() + 2 && local.z() >= a.minZ() - 2 && local.z() <= a.maxZ() + 2;
    }

    /** PlayerLoggedInEvent: the place is used at the end of this tick (the login has finished by then). */
    public static void loggedIn(ServerPlayer player) {
        LOGGED_IN.add(player.m_20148_());
    }

    /** 2.6.12 (F10): this player logged in during this tick and may still be put back aboard at its end. */
    static boolean pending(UUID id) {
        return LOGGED_IN.contains(id);
    }

    /** Server tick end. */
    public static void tick(MinecraftServer server) {
        if (LOGGED_IN.isEmpty()) {
            return;
        }
        List<UUID> ids = new ArrayList<>(LOGGED_IN);
        LOGGED_IN.clear();
        CrewReturn data = get(server);
        for (UUID id : ids) {
            CompoundTag place = data.places.remove(id);
            if (place == null) {
                continue;
            }
            data.m_77762_();
            ServerPlayer player = server.m_6846_().m_11259_(id);
            if (player != null) {
                putBack(server, player, place);
            }
        }
    }

    static void clear() {
        LOGGED_IN.clear();
    }

    private static void putBack(MinecraftServer server, ServerPlayer player, CompoundTag place) {
        if (server.m_129880_(Level.f_46428_).m_46467_() - place.m_128454_("Tick") > KEEP_TICKS) {
            return;
        }
        long shipId = place.m_128454_("Ship");
        VsiServerShipWorld world = VSGameUtilsKt.getShipObjectWorld(server);
        LoadedServerShip loaded = world.getLoadedShips().getById(shipId);
        ServerShip ship = loaded != null ? loaded : world.getAllShips().getById(shipId);
        if (ship == null) {
            return;   // the ship is gone: they stay where they were saved
        }
        ServerLevel level = null;
        for (ServerLevel l : server.m_129785_()) {
            if (VSGameUtilsKt.getDimensionId(l).equals(ship.getChunkClaimDimension())) {
                level = l;
                break;
            }
        }
        if (level == null) {
            return;
        }
        Vector3d at = ship.getTransform().getShipToWorld().transformPosition(
                new Vector3d(place.m_128459_("X"), place.m_128459_("Y"), place.m_128459_("Z")));
        if (player.m_9236_() == level) {
            double dx = player.m_20185_() - at.x, dy = player.m_20186_() - at.y, dz = player.m_20189_() - at.z;
            if (dx * dx + dy * dy + dz * dz <= ON_SPOT * ON_SPOT) {
                // aboard already: Valkyrien Skies put them back on the ship it last saw them on (journey 3, 2026-10-26: a
                // game killed during a hold had stood on the arrived ship for a moment, so VS knew the ship again)
                LOG.info("Bons Space Program [ships]: {} came back aboard {} ({}) in {} (already in place)", player.m_7755_().getString(),
                        ship.getSlug(), shipId, level.m_46472_().m_135782_());
                return;
            }
        }
        boolean held = hold(level, ship, loaded, player);
        carry(player, level, at.x, at.y + 0.05, at.z, place.m_128457_("Yaw"));
        LOG.info("Bons Space Program [ships]: {} came back aboard {} ({}) in {}{}", player.m_7755_().getString(), ship.getSlug(), shipId,
                level.m_46472_().m_135782_(), held ? "; the ship stands still until their game has it" : "");
    }

    /** A returning vehicle's chunk stays loaded until its rider's game has it. */
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> RETURNING = net.minecraft.server.level.TicketType.m_9465_(
            "bons_space_program_returning", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::m_45588_), 20 * 20);

    /**
     * 2.14.0 (bug sweep W6): puts a player who has just come back somewhere else, together with what they sit on. The game has
     * mounted them on their saved horse, boat or rover by then, and a teleport takes the player alone: the vehicle with its
     * cargo stayed at the old place, blocks or thousands of blocks away in empty space. A ship's seat is in the shipyard and
     * goes with the ship by itself.
     */
    public static void carry(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw) {
        net.minecraft.world.entity.Entity root = player.m_20201_();
        if (root == player || VSGameUtilsKt.isBlockInShipyard(player.m_9236_(), root.m_20182_())) {
            player.m_8999_(level, x, y, z, yaw, player.m_146909_());
            return;
        }
        net.minecraft.world.level.ChunkPos there = new net.minecraft.world.level.ChunkPos(net.minecraft.core.BlockPos.m_274561_(x, y, z));
        level.m_7726_().m_8387_(RETURNING, there, 2, there);
        level.m_6325_(there.f_45578_, there.f_45579_);          // an entity put into a chunk that is not loaded is unloaded with it
        net.minecraft.world.phys.Vec3 shift = new net.minecraft.world.phys.Vec3(x - player.m_20185_(), y - player.m_20186_(), z - player.m_20189_());
        player.m_146922_(yaw);
        EntityTravel.move(root, level, root.m_20182_().m_82549_(shift), e -> e.m_20182_().m_82549_(shift), null);
    }

    /**
     * A moving ship stands still for the returning player until their game has it, as after a jump. True when held. Only a
     * loaded ship (the rest of its crew flew on with it, the usual case): Valkyrien Skies keeps the attachments of an
     * unloaded one out of reach (its ServerShip attachment calls are hidden), so such a ship goes on as it was saved.
     */
    private static boolean hold(ServerLevel level, ServerShip ship, LoadedServerShip loaded, ServerPlayer player) {
        if (loaded == null || !ArrivalHold.enabled()) {
            return false;
        }
        if (ArrivalHold.isHeld(ship.getId())) {
            // 2.6.7 (space sweep 5 review J4): held already (a jump, or another crew member coming back): that hold waits for
            // this player too, and the saved crew names them (a server stop meanwhile)
            LandingRecord record = LandingRecord.peek(loaded);
            if (record != null && record.settling()) {
                java.util.Set<UUID> crew = record.settlingCrew();
                crew.add(player.m_20148_());
                record.settle(record.frozenVelocity(), record.frozenOmega(), crew);
            }
            return ArrivalHold.join(ship.getId(), player);
        }
        if (ship.isStatic()) {
            return false;
        }
        Vector3d v = new Vector3d(loaded.getVelocity());
        Vector3d w = new Vector3d(loaded.getAngularVelocity());
        if (v.length() < MOVING && w.length() < TURNING) {
            return false;
        }
        // 2.6.7 (J2): the crew is everyone aboard as well as the player coming back. With that player alone, a second drop-out
        // of theirs made the ship wait for them without end ("its whole crew is offline") while the rest stood aboard,
        // unable to fly a static ship; now the hold ends on its time limit as long as anyone aboard is online
        List<ServerPlayer> crew = new ArrayList<>(ShipTravel.playersAboard(loaded, level));
        if (!crew.contains(player)) {
            crew.add(player);
        }
        List<UUID> ids = crew.stream().map(ServerPlayer::m_20148_).toList();
        // as ShipTeleporter.finish holds an arriving ship: saved as held (a stop meanwhile restores it), static, a hold.
        // 2.6.8 (space sweep 5 review J5): the whole group a jump would take stands still with it (jointed parts, ships
        // docked within 10 blocks); only the hull did, and a docked shuttle or a jointed propeller kept its momentum against
        // it. A member that was static already (parked on purpose) stays out of the hold, so its release cannot start it.
        List<ArrivalHold.Member> members = new ArrayList<>();
        for (LoadedServerShip s : new ShipTeleporter(level, level, ShipTeleporter.Leg.SPACE_TO_SPACE).groupOf(loaded)) {
            if (s.getId() != loaded.getId() && s.isStatic()) {
                continue;
            }
            Vector3d sv = s.getId() == loaded.getId() ? v : new Vector3d(s.getVelocity());
            Vector3d sw = s.getId() == loaded.getId() ? w : new Vector3d(s.getAngularVelocity());
            LandingRecord.get(s).settle(sv, sw, ids);
            s.setStatic(true);
            members.add(new ArrivalHold.Member(s.getId(), new Vector3d(s.getTransform().getPositionInWorld()), sv, sw));
        }
        ArrivalHold.hold(level, members, crew, new ArrayList<>(), it.unimi.dsi.fastutil.longs.LongSets.EMPTY_SET);
        return true;
    }
}
