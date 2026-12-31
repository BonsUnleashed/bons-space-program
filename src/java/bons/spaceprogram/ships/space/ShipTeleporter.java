package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.api.ShipTravelEvent;
import bons.spaceprogram.ships.helm.Aboard;
import bons.spaceprogram.ships.item.DeckHold;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.primitives.AABBd;
import org.joml.primitives.AABBdc;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.api.ships.ServerShipTransformProvider;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.core.internal.ShipTeleportData;
import org.valkyrienskies.core.internal.world.VsiServerShipWorld;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;

/**
 * Moves groups of ships from one level to another with everything aboard. A group = the ship that crossed the line, every
 * ship joined to it by Valkyrien Skies joints (Clockwork bearings, propellers...) and, repeatedly, every loaded ship
 * within 10 blocks of a member. All members keep their places relative to the leader; the group is turned by
 * {@code turn} around the leader's origin in the WORLD frame (orientation, offsets, velocity and spin alike) and shifted
 * so that, going up, its lowest member arrives at the target height and, coming down, its highest member does (nothing
 * pokes above the atmosphere it just came through). Entities travel with the same transform: everything within 8 blocks
 * of a member (its riders, cargo, players standing on deck) and every entity filed in a member's shipyard.
 *
 * <p>Fixes against Starlance's TeleportationHandler: orientation was multiplied on the wrong side (ship frame) and the
 * spin was not turned at all, so a group arriving at a rotated planet face came out twisted; the height shift was applied
 * to ships but not to their riders; a frozen ship's saved motion could be null.
 */
final class ShipTeleporter {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    static final double SHIP_COLLECT_RANGE = 10.0;
    static final double ENTITY_COLLECT_RANGE = 8.0;
    private static final double SHIPYARD_ENTITY_RANGE = 64.0;
    /** 2.6.0 (R1): blocks kept between an arriving group and a ship already at its arrival point. */
    static final double ARRIVAL_CLEARANCE = 3.0;
    /** 2.6.0 (R1): rings of sideways steps tried (8 directions each) before a group arrives where it was going anyway. */
    private static final int CLEARANCE_RINGS = 8;
    private static final int[][] SIDEWAYS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

    private final ServerLevel from;
    private final ServerLevel to;
    private final boolean descending;
    private final Leg leg;
    private final VsiServerShipWorld ships;
    private final String fromDim;
    private final String toDim;
    private final Long2ObjectLinkedOpenHashMap<Jump> jumps = new Long2ObjectLinkedOpenHashMap<>();
    private final Map<Entity, Rider> riders = new LinkedHashMap<>();
    /** 2.6.8 (J3): the arrival boxes of the groups this teleporter has queued so far. */
    private final List<AABBd> placed = new ArrayList<>();
    /** 2.6.12 (F7): the box clearance() stepped a group to in the add() running now; null when it did not step. */
    private AABBd steppedBox;
    /** 2.6.12 (F7): the sideways step of the last add() that did not queue its group (see takeDeferred). */
    private Vector3d deferredStep;

    private record Jump(LoadedServerShip ship, Vector3d pos, Quaterniond rot, Vector3d vel, Vector3d omega) {
    }

    /** Which ShipTravelEvent the members are announced with; SPACE_TO_SPACE (2.1.0) = a jump through Cosmic Horizons' planet selector. */
    enum Leg {
        PLANET_TO_SPACE, SPACE_TO_PLANET, SPACE_TO_SPACE
    }

    ShipTeleporter(ServerLevel from, ServerLevel to, boolean descending) {
        this(from, to, descending ? Leg.SPACE_TO_PLANET : Leg.PLANET_TO_SPACE);
    }

    /** Going up (and across: SPACE_TO_SPACE) the lowest member arrives at the target height, coming down the highest. */
    ShipTeleporter(ServerLevel from, ServerLevel to, Leg leg) {
        this.from = from;
        this.to = to;
        this.leg = leg;
        this.descending = leg == Leg.SPACE_TO_PLANET;
        this.ships = VSGameUtilsKt.getShipObjectWorld(from);
        this.fromDim = VSGameUtilsKt.getDimensionId(from);
        this.toDim = VSGameUtilsKt.getDimensionId(to);
    }

    boolean has(LoadedServerShip ship) {
        return jumps.containsKey(ship.getId());
    }

    boolean isEmpty() {
        return jumps.isEmpty();
    }

    List<LoadedServerShip> pending() {
        List<LoadedServerShip> out = new ArrayList<>(jumps.size());
        for (Jump j : jumps.values()) {
            out.add(j.ship);
        }
        return out;
    }

    /**
     * 2.6.11 (space sweep 6 F1): true when every ship of {@code lead}'s group keeps all its blocks in the target world;
     * otherwise the jump is refused (ShipFit logs it and tells the crew) and false. The callers ask before they announce
     * a jump; add() asks once more before it queues anything.
     */
    boolean fits(LoadedServerShip lead) {
        ShipFit.Misfit misfit = ShipFit.misfit(group(lead), to);
        if (misfit == null) {
            return true;
        }
        ShipFit.refuse(from, to, lead, misfit);
        return false;
    }

    /**
     * Queue {@code lead} and its group. {@code target} = where the leader's origin arrives, {@code turn} = rotation applied
     * to the group (world frame). {@code arrivalVelocity}: the leader's arrival velocity (others keep their difference to it);
     * null = everyone keeps their own (turned) motion.
     */
    void add(LoadedServerShip lead, Vector3dc target, Quaterniondc turn, Vector3dc arrivalVelocity) {
        if (jumps.containsKey(lead.getId())) {
            return;
        }
        List<LoadedServerShip> group = group(lead);
        // 2.6.11 (space sweep 6 F1): the last check before anything of this group is queued (the group may have grown
        // since the caller's fits(): a ship that came within SHIP_COLLECT_RANGE)
        ShipFit.Misfit misfit = ShipFit.misfit(group, to);
        if (misfit != null) {
            ShipFit.refuse(from, to, lead, misfit);
            return;
        }
        Vector3dc origin = new Vector3d(lead.getTransform().getPositionInWorld());
        Vector3dc leadVelocity = motion(lead, true);
        Vector3d velocityShift = arrivalVelocity == null ? null : new Vector3d(arrivalVelocity).sub(leadVelocity);
        List<Jump> added = new ArrayList<>(group.size());
        double extreme = 0.0;
        for (LoadedServerShip ship : group) {
            if (jumps.containsKey(ship.getId())) {
                continue;
            }
            Vector3d rel = new Vector3d(ship.getTransform().getPositionInWorld()).sub(origin);
            if (!descending) {
                extreme = Math.min(extreme, rel.y);
            }
            turn.transform(rel);
            if (descending) {
                extreme = Math.max(extreme, rel.y);
            }
            Vector3d vel = new Vector3d(motion(ship, true));
            if (velocityShift != null) {
                vel.add(velocityShift);
            }
            turn.transform(vel);
            Vector3d omega = turn.transform(new Vector3d(motion(ship, false)));
            Quaterniond rot = new Quaterniond(turn).mul(ship.getTransform().getShipToWorldRotation()).normalize();
            Jump jump = new Jump(ship, rel.add(target), rot, vel, omega);
            jumps.put(ship.getId(), jump);
            added.add(jump);
        }
        // going up: the lowest member (before turning) ends at the target height; coming down: the highest (after turning)
        Vector3d shift = new Vector3d(0.0, -extreme, 0.0);
        if (!descending) {
            turn.transform(shift);
        }
        Vector3d step = clearance(added, turn, shift);
        shift.add(step);
        if (descending && steppedBox != null && LandingPrep.enabled() && !LandingPrep.ready(to, new Vector3d(target).add(step))) {
            // 2.6.12 (space sweep 6 F7): the step moved the group off the site LandingPrep had loaded, and the new site was
            // only asked for in this tick: placing the crew there now made the server generate its terrain on its own
            // thread, the stall LandingPrep exists to avoid. The group is not queued; ShipTravel.descend makes the stepped
            // site the descent's new pending site and waits for it like any other.
            for (Jump j : added) {
                jumps.remove(j.ship.getId());
            }
            placed.remove(steppedBox);
            deferredStep = step;
            return;
        }
        for (Jump j : added) {
            j.pos.add(shift);
            MinecraftForge.EVENT_BUS.post(switch (leg) {
                case SPACE_TO_PLANET -> new ShipTravelEvent.SpaceToPlanet(j.ship, from.m_46472_(), to.m_46472_(), j.pos, j.rot, j.vel, j.omega);
                case PLANET_TO_SPACE -> new ShipTravelEvent.PlanetToSpace(j.ship, from.m_46472_(), to.m_46472_(), j.pos, j.rot, j.vel, j.omega);
                case SPACE_TO_SPACE -> new ShipTravelEvent.SpaceToSpace(j.ship, from.m_46472_(), to.m_46472_(), j.pos, j.rot, j.vel, j.omega);
            });
        }
        for (Jump j : added) {
            collectRiders(j, added, origin, target, turn, shift);
        }
    }

    /**
     * Teleport every queued ship, then everything that was aboard. 2.4.0 (JOURNEY): with players aboard, the ships arrive
     * standing still and stay so until those players are ready (ArrivalHold), which then gives them their motion back.
     */
    void finish() {
        if (jumps.isEmpty()) {
            return;
        }
        List<ServerPlayer> crew = new ArrayList<>();
        for (Entity root : riders.keySet()) {
            if (root instanceof ServerPlayer p) {
                crew.add(p);
            }
            for (Entity passenger : root.m_146897_()) {
                if (passenger instanceof ServerPlayer p && !crew.contains(p)) {
                    crew.add(p);
                }
            }
        }
        // 2.14.0 (bug sweep T1): a loose animal (or a thing lying) aboard a ship nobody is on: held for a moment, too, or the
        // ship had left it behind before it could be noted as aboard (ArrivalHold.aboard)
        it.unimi.dsi.fastutil.longs.LongSet loose = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();   // the chunks they arrive in
        riders.forEach((e, rider) -> {
            if (!(e instanceof ServerPlayer) && org.valkyrienskies.mod.common.util.EntityDragger.isDraggable(e) && !VSGameUtilsKt.isBlockInShipyard(from, e.m_20182_())) {
                loose.add(new net.minecraft.world.level.ChunkPos(net.minecraft.core.BlockPos.m_274446_(rider.destination())).m_45588_());
            }
        });
        boolean hold = ArrivalHold.enabled() && (!crew.isEmpty() || !loose.isEmpty());
        List<java.util.UUID> crewIds = new ArrayList<>();
        for (ServerPlayer p : crew) {
            crewIds.add(p.m_20148_());
        }
        List<ArrivalHold.Member> held = new ArrayList<>();
        for (Jump j : jumps.values()) {
            LoadedServerShip ship = j.ship;
            if (ships.getLoadedShips().getById(ship.getId()) == null || !fromDim.equals(ship.getChunkClaimDimension())) {
                LOG.warn("Bons Space Program [ships]: ship {} ({}) left {} before its jump; skipped", ship.getSlug(), ship.getId(), fromDim);
                continue;
            }
            LOG.info("Bons Space Program [ships]: ship {} ({}) -> {} {}{}", ship.getSlug(), ship.getId(), to.m_46472_().m_135782_(), fmt(j.pos),
                    !hold ? "" : crew.isEmpty() ? " (held for a moment: something loose is aboard)" : " (held until its crew is ready)");
            ship.setStatic(false);
            if (hold) {
                teleport(ship, j.pos, j.rot, new Vector3d(), new Vector3d());
                ship.setStatic(true);
                LandingRecord.get(ship).settle(j.vel, j.omega, crewIds);
                held.add(new ArrivalHold.Member(ship.getId(), new Vector3d(j.pos), new Vector3d(j.vel), new Vector3d(j.omega)));
            } else {
                teleport(ship, j.pos, j.rot, j.vel, j.omega);
            }
        }
        jumps.clear();
        List<EntityTravel.Remount> later = hold ? new ArrayList<>() : null;
        // 2.6.12 (space sweep 6 F4): one entity whose move throws (any mod's level-join listener) used to end the whole
        // level tick: the server stopped with the ships moved and saved as held, part of the crew in the old world and no
        // hold registered. Each root moves on its own now; one that fails stays behind (logged), and the hold is
        // registered whatever happened, without a player who did not arrive (it would wait for them in vain).
        try {
            riders.forEach((entity, rider) -> {
                try {
                    EntityTravel.move(entity, to, rider.destination(), rider.mapper(), later);
                } catch (Throwable t) {
                    if (t instanceof VirtualMachineError fatal) {
                        throw fatal;
                    }
                    LOG.error("Bons Space Program [ships]: {} ({}) could not travel to {} with its ship; it stays in {}",
                            net.minecraft.world.entity.EntityType.m_20613_(entity.m_6095_()), entity.m_20148_(),
                            to.m_46472_().m_135782_(), from.m_46472_().m_135782_(), t);
                }
            });
        } finally {
            riders.clear();
            if (hold) {
                crew.removeIf(p -> p.m_9236_() != to);
                ArrivalHold.hold(to, held, crew, later, loose);
            }
        }
    }

    /**
     * 2.6.0 (space sweep 4 R1): every ship leaving a planet arrives at the same point in space (Cosmic Horizons' travel
     * point), and a ship held there for its crew (ArrivalHold, up to arrival_hold_seconds) or parked there stays put: the
     * next one arrived inside it, and Valkyrien Skies had to push two overlapping hulls apart. Returns the sideways step for
     * the whole group (its riders follow through {@code shift}) that keeps its arrival box ARRIVAL_CLEARANCE away from every
     * other ship in the target world, loaded or not; zero when it is clear already, or when no step within CLEARANCE_RINGS
     * rings is (logged). Each member's box is taken as the sphere around its current world box, turned with the group.
     */
    private Vector3d clearance(List<Jump> added, Quaterniondc turn, Vector3dc shift) {
        steppedBox = null;
        AABBd arrival = null;
        for (Jump j : added) {
            AABBdc box = j.ship.getWorldAABB();
            double dx = box.maxX() - box.minX(), dy = box.maxY() - box.minY(), dz = box.maxZ() - box.minZ();
            double r = 0.5 * Math.sqrt(dx * dx + dy * dy + dz * dz);
            Vector3d centre = new Vector3d((box.minX() + box.maxX()) * 0.5, (box.minY() + box.maxY()) * 0.5, (box.minZ() + box.maxZ()) * 0.5)
                    .sub(j.ship.getTransform().getPositionInWorld());
            turn.transform(centre).add(j.pos).add(shift);
            AABBd one = new AABBd(centre.x - r, centre.y - r, centre.z - r, centre.x + r, centre.y + r, centre.z + r);
            arrival = arrival == null ? one : arrival.union(one);
        }
        if (arrival == null) {
            return new Vector3d();
        }
        ServerShip first = blocker(arrival);
        boolean ours = first == null && takenByThisJump(arrival);
        if (first == null && !ours) {
            placed.add(new AABBd(arrival));
            return new Vector3d();
        }
        String what = ours ? "another group of this jump" : first.getSlug() + " (" + first.getId() + ")";
        double step = Math.max(arrival.maxX() - arrival.minX(), arrival.maxZ() - arrival.minZ()) + 2 * ARRIVAL_CLEARANCE;
        for (int ring = 1; ring <= CLEARANCE_RINGS; ring++) {
            for (int[] d : SIDEWAYS) {
                Vector3d off = new Vector3d(d[0] * ring * step, 0.0, d[1] * ring * step);
                if (leg == Leg.PLANET_TO_SPACE) {
                    // 2.6.8 (space sweep 5 review J7): along the planet's own surface frame, never toward the planet: the
                    // arrival lies above its turned up axis (Uranus' points along world X: +X stepped into the planet)
                    turn.transform(off);
                }
                AABBd moved = new AABBd(arrival).translate(off);
                if (blocker(moved) == null && !takenByThisJump(moved)) {
                    placed.add(moved);
                    steppedBox = moved;
                    LOG.info("Bons Space Program [ships]: {} ({}) would arrive inside {} in {}; it arrives {} blocks to the side",
                            added.get(0).ship.getSlug(), added.get(0).ship.getId(), what, to.m_46472_().m_135782_(), Math.round(off.length()));
                    if (descending && LandingPrep.enabled()) {
                        // 2.6.8 (J6): the step can leave the site LandingPrep loaded for the descent: its new spot starts
                        // loading now (the descent takes seconds; the 7 x 7 chunks around the old spot were loaded for nothing)
                        LandingPrep.request(to, new Vector3d((moved.minX + moved.maxX) * 0.5, moved.minY, (moved.minZ + moved.maxZ) * 0.5),
                                added.get(0).ship.getId());
                    }
                    return off;
                }
            }
        }
        LOG.warn("Bons Space Program [ships]: {} ({}) arrives inside {} in {}: no clear spot within {} steps of {} blocks",
                added.get(0).ship.getSlug(), added.get(0).ship.getId(), what, to.m_46472_().m_135782_(), CLEARANCE_RINGS, Math.round(step));
        placed.add(new AABBd(arrival));
        return new Vector3d();
    }

    /**
     * 2.6.8 (space sweep 5 review J3): a group queued earlier by this same teleporter (the same tick: two ships leaving one
     * planet, or descending to one site) is still in its old world, so blocker() could not see it: its arrival box counts.
     */
    private boolean takenByThisJump(AABBdc box) {
        for (AABBdc p : placed) {
            if (p.minX() - ARRIVAL_CLEARANCE < box.maxX() && p.maxX() + ARRIVAL_CLEARANCE > box.minX()
                    && p.minY() - ARRIVAL_CLEARANCE < box.maxY() && p.maxY() + ARRIVAL_CLEARANCE > box.minY()
                    && p.minZ() - ARRIVAL_CLEARANCE < box.maxZ() && p.maxZ() + ARRIVAL_CLEARANCE > box.minZ()) {
                return true;
            }
        }
        return false;
    }

    /** 2.6.0 (R1): a ship of the target world (not one of this teleporter's own) within ARRIVAL_CLEARANCE of {@code box}. */
    private ServerShip blocker(AABBdc box) {
        AABBd near = new AABBd(box.minX() - ARRIVAL_CLEARANCE, box.minY() - ARRIVAL_CLEARANCE, box.minZ() - ARRIVAL_CLEARANCE,
                box.maxX() + ARRIVAL_CLEARANCE, box.maxY() + ARRIVAL_CLEARANCE, box.maxZ() + ARRIVAL_CLEARANCE);
        for (ServerShip other : ships.getAllShips().getIntersecting(near, toDim)) {
            if (!jumps.containsKey(other.getId())) {
                return other;
            }
        }
        return null;
    }

    /**
     * 2.6.12 (space sweep 6 F7): the sideways step of the last add() that left its group unqueued because the stepped
     * landing site was not loaded yet; null when add() queued it (or did not step). Reading clears it.
     */
    Vector3dc takeDeferred() {
        Vector3d out = deferredStep;
        deferredStep = null;
        return out;
    }

    /** 2.4.0: the ships that would travel with {@code lead} (LandingPrep freezes them while the lead waits). */
    List<LoadedServerShip> groupOf(LoadedServerShip lead) {
        return group(lead);
    }

    /**
     * The leader, its joined ships, and (repeatedly) every loaded ship within SHIP_COLLECT_RANGE of a member, same level only.
     * 2.5.1 (space sweep 4): not a ship held at its arrival point for its own crew (ArrivalHold): a jump starting next to
     * it took it along, and its first hold then let it go before its new crew was ready.
     */
    private List<LoadedServerShip> group(LoadedServerShip lead) {
        List<LoadedServerShip> group = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        group.add(lead);
        seen.add(lead.getId());
        for (int i = 0; i < group.size(); i++) {
            LoadedServerShip ship = group.get(i);
            LongArrayList joined = joined(ship.getId());
            for (int k = 0; k < joined.size(); k++) {
                long id = joined.getLong(k);
                if (seen.add(id)) {
                    LoadedServerShip other = ships.getLoadedShips().getById(id);
                    if (other != null && fromDim.equals(other.getChunkClaimDimension())) {
                        group.add(other);
                    }
                }
            }
            AABBdc box = ship.getWorldAABB();
            AABBd near = new AABBd(box.minX() - SHIP_COLLECT_RANGE, box.minY() - SHIP_COLLECT_RANGE, box.minZ() - SHIP_COLLECT_RANGE,
                    box.maxX() + SHIP_COLLECT_RANGE, box.maxY() + SHIP_COLLECT_RANGE, box.maxZ() + SHIP_COLLECT_RANGE);
            for (LoadedServerShip other : ships.getLoadedShips().getIntersecting(near, fromDim)) {
                if (seen.add(other.getId()) && !ArrivalHold.isHeld(other.getId())) {
                    group.add(other);
                }
            }
        }
        return group;
    }

    private LongArrayList joined(long shipId) {
        LongArrayList out = new LongArrayList();
        try {
            for (Long id : ValkyrienSkiesMod.getOrCreateGTPA(fromDim).getAllConnectedShips(shipId)) {
                if (id != null && id != shipId) {
                    out.add(id.longValue());
                }
            }
        } catch (RuntimeException e) {
            LOG.debug("Bons Space Program [ships]: joint lookup failed for ship {}", shipId, e);
        }
        return out;
    }

    /** Linear (velocity = true) or angular motion; a ship frozen for a landing menu reports the motion it had. */
    private static Vector3dc motion(LoadedServerShip ship, boolean velocity) {
        LandingRecord record = LandingRecord.peek(ship);
        if (ship.isStatic() && record != null && record.frozen) {
            return velocity ? record.frozenVelocity() : record.frozenOmega();
        }
        return velocity ? ship.getVelocity() : ship.getAngularVelocity();
    }

    private void collectRiders(Jump jump, List<Jump> group, Vector3dc origin, Vector3dc target, Quaterniondc turn, Vector3dc shift) {
        LoadedServerShip ship = jump.ship;
        // 2.14.0 (bug sweep O1-1): whoever stands on this ship goes with it, from their place ON it. The server's place of a
        // player on foot is one to two ticks old: at 60 blocks a second they arrived 3 to 5 blocks below the deck they stood
        // on, in the hold or under the keel, and from about 150 on they were not found at all and stayed behind.
        // The same for the animal a player steers. Valkyrien Skies keeps the ship for 25 ticks after somebody has left it (a
        // waystone, a pearl, a jump over board): only who is on it or close beside it by now comes along this way.
        for (ServerPlayer p : from.m_6907_()) {
            Entity root = p.m_20201_();
            if (root.m_213877_() || root != p && root.m_6688_() != p || Aboard.carrier(root) != ship.getId()) {
                continue;
            }
            Vector3d on = Aboard.place(root, ship);
            if (!within(ship.getShipAABB(), on, ENTITY_COLLECT_RANGE)) {
                continue;
            }
            // 2.14.0 (bug sweep T14): and with the feet on the deck as the ship lies there
            Vector3d stands = root instanceof LivingEntity body ? DeckHold.stands(from, body, on, ship, jump.rot) : null;
            Vector3d late = ship.getTransform().getShipToWorld().transformPosition(stands != null ? stands : on).sub(root.m_20185_(), root.m_20186_(), root.m_20189_());
            // everybody on that animal is as late as the animal
            Mapper mapper = new Mapper(from, new Vector3d(origin).sub(late), new Vector3d(target), new Quaterniond(turn), new Vector3d(shift));
            riders.put(root, new Rider(mapper.apply(root), mapper));   // its own ship's group, whoever found them first
        }
        AABBd world = new AABBd(ship.getWorldAABB());
        AABBic yard = ship.getShipAABB();
        if (yard != null) {
            AABB yardBox = new AABB(yard.minX() - SHIPYARD_ENTITY_RANGE, yard.minY() - SHIPYARD_ENTITY_RANGE, yard.minZ() - SHIPYARD_ENTITY_RANGE,
                    yard.maxX() + SHIPYARD_ENTITY_RANGE, yard.maxY() + SHIPYARD_ENTITY_RANGE, yard.maxZ() + SHIPYARD_ENTITY_RANGE);
            for (Entity e : from.m_6249_(null, yardBox, e -> true)) {
                addRider(e, group, origin, target, turn, shift);
            }
            // where the ship was a tick ago counts too (a fast ship's riders lag a little behind its box)
            AABBd yardWorld = new AABBd(yard.minX(), yard.minY(), yard.minZ(), yard.maxX(), yard.maxY(), yard.maxZ())
                    .transform(ship.getPrevTickTransform().getShipToWorld());
            world.union(yardWorld);
        }
        AABB around = new AABB(world.minX - ENTITY_COLLECT_RANGE, world.minY - ENTITY_COLLECT_RANGE, world.minZ - ENTITY_COLLECT_RANGE,
                world.maxX + ENTITY_COLLECT_RANGE, world.maxY + ENTITY_COLLECT_RANGE, world.maxZ + ENTITY_COLLECT_RANGE);
        for (Entity e : from.m_6249_(null, around, e -> true)) {
            addRider(e, group, origin, target, turn, shift);
        }
        for (ServerPlayer p : from.m_6907_()) {   // 2.14.0 (T14): the game's index of who is where can miss one (Aboard.around)
            if (around.m_82390_(p.m_20182_())
                    || bons.spaceprogram.frontier.air.SafetyLines.holds(p, ship.getId())) {   // 2.19.0 (DS5): on its safety line
                addRider(p, group, origin, target, turn, shift);
            }
        }
    }

    private static boolean within(AABBic yard, Vector3dc at, double range) {
        return yard != null && at.x() > yard.minX() - range && at.x() < yard.maxX() + range && at.y() > yard.minY() - range
                && at.y() < yard.maxY() + range && at.z() > yard.minZ() - range && at.z() < yard.maxZ() + range;
    }

    private void addRider(Entity entity, List<Jump> group, Vector3dc origin, Vector3dc target, Quaterniondc turn, Vector3dc shift) {
        if (entity instanceof net.minecraftforge.entity.PartEntity<?>) {
            // 2.6.12 (space sweep 6 F2): Forge's Level.getEntities also returns the body parts of multipart mobs. A part
            // taken as a root became a fresh mob of its parent's type in the new world (EntityTravel copies by type): one
            // extra untamed mob per part at every jump. The parent itself is collected by its own box and brings its parts.
            return;
        }
        Entity root = entity.m_20201_();
        if (riders.containsKey(root) || root.m_213877_()) {
            return;
        }
        // 2.6.17 (bug sweep B2): Valkyrien Skies keeps a painting, item frame, leash knot, armour stand, minecart, seat or
        // contraption IN THE SHIPYARD when it is on a ship (its shipyard entity handler); one in world coordinates is on the
        // station or gantry beside the ship, never aboard. 2.6.0-2.6.16 took every entity within 8 blocks: such a painting or
        // framed item came out of the jump with no wall in the new world and dropped there as items, an armour stand or
        // minecart was left floating beside the ship, and the station kept bare walls.
        if (org.valkyrienskies.mod.common.entity.handling.VSEntityManager.isShipyardEntity(root)
                && !VSGameUtilsKt.isBlockInShipyard(from, root.m_20182_())) {
            return;
        }
        Vector3d start = new Vector3d(origin);
        if (root instanceof LivingEntity body && !VSGameUtilsKt.isBlockInShipyard(from, root.m_20182_())) {
            // 2.14.0 (bug sweep T14): whoever stands on a deck stands on it there, too, whichever way the ship lies then
            Vector3dc at = new Vector3d(root.m_20185_(), root.m_20186_(), root.m_20189_());
            for (Jump j : group) {
                Vector3d on = j.ship.getTransform().getWorldToShip().transformPosition(new Vector3d(at));
                Vector3d stands = within(j.ship.getShipAABB(), on, 3.0) ? DeckHold.stands(from, body, on, j.ship, j.rot) : null;
                if (stands != null) {
                    start.sub(j.ship.getTransform().getShipToWorld().transformPosition(stands).sub(at));
                    break;
                }
            }
        }
        Mapper mapper = new Mapper(from, start, new Vector3d(target), new Quaterniond(turn), new Vector3d(shift));
        riders.put(root, new Rider(mapper.apply(root), mapper));
    }

    /** A root entity's destination, worked out before anything moves, and how its riders' destinations are found. */
    private record Rider(Vec3 destination, Mapper mapper) {
    }

    /** Where an entity of the old level goes: world coordinates move with the group; shipyard coordinates stay (the shipyard
     *  moves with the ship). */
    private record Mapper(ServerLevel from, Vector3dc origin, Vector3dc target, Quaterniondc turn, Vector3dc shift)
            implements java.util.function.Function<Entity, Vec3> {
        @Override
        public Vec3 apply(Entity entity) {
            Vec3 pos = entity.m_20182_();
            if (VSGameUtilsKt.isBlockInShipyard(from, pos)) {
                return pos;
            }
            Vector3d rel = new Vector3d(pos.f_82479_, pos.f_82480_, pos.f_82481_).sub(origin);
            turn.transform(rel).add(target).add(shift);
            return new Vec3(rel.x, rel.y, rel.z);
        }
    }

    /**
     * Valkyrien Skies moves the ship (and its shipyard chunks) to the new level; its velocity is put back on the first
     * tick after the jump if the jump zeroed it (restoreMotion).
     */
    private void teleport(LoadedServerShip ship, Vector3dc pos, Quaterniondc rot, Vector3dc vel, Vector3dc omega) {
        double scale = ship.getTransform().getShipToWorldScaling().y();
        ShipTeleportData data = ValkyrienSkiesMod.getVsCore().newShipTeleportData(pos, rot, vel, omega, toDim, scale,
                ship.getTransform().getPositionInShip());
        ships.teleportShip(ship, data);
        restoreMotion(ship, to, vel, omega);
    }

    /**
     * Give a ship standing still the motion {@code vel} / {@code omega} on the next physics tick it has not moved (the same
     * transform-provider handshake vtil used); the provider then removes itself. After a jump, and when ArrivalHold lets a
     * held ship go.
     */
    static void restoreMotion(LoadedServerShip ship, ServerLevel level, Vector3dc vel, Vector3dc omega) {
        if (vel.lengthSquared() == 0.0 && omega.lengthSquared() == 0.0) {
            return;
        }
        final long id = ship.getId();
        final ServerShipTransformProvider previous = ship.getTransformProvider();
        final Vector3dc v = new Vector3d(vel);
        final Vector3dc w = new Vector3d(omega);
        final VsiServerShipWorld world = VSGameUtilsKt.getShipObjectWorld(level);
        ship.setTransformProvider(new ServerShipTransformProvider() {
            @Override
            public NextTransformAndVelocityData provideNextTransformAndVelocity(ShipTransform prev, ShipTransform current) {
                LoadedServerShip now = world.getLoadedShips().getById(id);
                if (now == null) {
                    return null;
                }
                if (!prev.getPositionInWorld().equals(current.getPositionInWorld())
                        || !prev.getShipToWorldRotation().equals(current.getShipToWorldRotation())) {
                    now.setTransformProvider(previous);
                    return null;
                }
                if (now.getVelocity().lengthSquared() == 0.0 && now.getAngularVelocity().lengthSquared() == 0.0) {
                    return new NextTransformAndVelocityData(current, v, w);
                }
                now.setTransformProvider(previous);
                return null;
            }
        });
    }

    private static String fmt(Vector3dc v) {
        return String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", v.x(), v.y(), v.z());
    }
}
