package bons.spaceprogram.lifesupport;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** Valkyrien Skies only (called from ShipBubbleMixin, which applies only with VS installed). */
public final class ShipSpace {
    /**
     * True while Ad Astra checks an entity (air at its eyes, its temperature tick; set by ShipAirContextMixin and
     * ShipWarmthContextMixin through {@link #enter}): only then does a world position also count as the ship positions
     * around it. In airless worlds Ad Astra's block ticks ask about terrain thousands of times a tick, and those never need
     * the far dearer ship lookup; blocks on a ship already sit in ship coordinates, where a distributor's bubble lives.
     */
    public static final ThreadLocal<Boolean> ENTITY = ThreadLocal.withInitial(() -> Boolean.FALSE);
    /** The entity being checked while {@link #ENTITY} is true (null when unknown): the innermost check's entity. */
    public static final ThreadLocal<Entity> SUBJECT = new ThreadLocal<>();
    /**
     * 2.6.12 (space sweep 6 L3-06): true while the innermost check is Ad Astra's temperature tick (its freeze / burn
     * decision for SUBJECT), false for a question about an entity's air or temperature.
     */
    public static final ThreadLocal<Boolean> TICK = ThreadLocal.withInitial(() -> Boolean.FALSE);
    /**
     * 2.6.12 (L3-06): the last answer of {@link #shipPositions} within the open check: {level, subject, pos, cells}. The
     * temperature tick asks about the feet block twice (hot, then cold) and each answer mapped every point through every
     * ship again; cleared when the outermost check ends ({@link #reset}).
     */
    private static final ThreadLocal<Object[]> LAST = new ThreadLocal<>();
    /** How far above the feet the temperature check's point lies (inside the body: a deck a hair higher never counts). */
    static final double FEET_LIFT = 0.1;
    /**
     * 2.6.0 (space sweep 4 K3): how far a ship may have moved in one tick for its previous place to be looked at (16 blocks
     * a tick = 320 m/s; the journey rigs' fastest fall was about 5 blocks a tick).
     */
    private static final double PREVIOUS_REACH = 16.0;
    /**
     * 2.6.2: how far the world position may be from VS's ship-relative record of the player for that record to count; 2.6.8:
     * plus two ticks of the ship's movement (standing).
     */
    private static final double STANDING_REACH = 4.0;
    /** The outer checks: {entity (NO_ENTITY for none; ArrayDeque holds no null), TICK} per level. */
    private static final ThreadLocal<ArrayDeque<Object[]>> STACK = ThreadLocal.withInitial(ArrayDeque::new);
    private static final Object NO_ENTITY = new Object();
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private ShipSpace() {
    }

    /**
     * An entity check begins. Checks nest (the temperature tick asks for the entity's temperature, an event listener may
     * check another entity): each level keeps its own entity, so the outer check gets its own back when the inner ends.
     */
    public static void enter(Entity entity) {
        enter(entity, false);
    }

    /** 2.6.12 (L3-06): an entity check begins; tick = it is Ad Astra's temperature tick for that entity. */
    public static void enter(Entity entity, boolean tick) {
        DEPTH.get()[0]++;
        ENTITY.set(Boolean.TRUE);
        Entity current = SUBJECT.get();
        STACK.get().push(new Object[] {current == null ? NO_ENTITY : current, TICK.get()});
        if (entity != null) {
            SUBJECT.set(entity);
        }
        TICK.set(tick);
    }

    /** The matching end of {@link #enter}. */
    public static void exit() {
        int[] depth = DEPTH.get();
        depth[0] = Math.max(depth[0] - 1, 0);
        Object[] previous = STACK.get().poll();
        if (depth[0] == 0) {
            reset();
            return;
        }
        if (previous != null && previous[0] instanceof Entity outer) {
            SUBJECT.set(outer);
        } else {
            SUBJECT.remove();
        }
        TICK.set(previous != null && Boolean.TRUE.equals(previous[1]));
    }

    /**
     * Server tick start (BonsLifeSupport): no entity check is open between ticks. A check that threw between enter (HEAD)
     * and exit (RETURN) would otherwise leave this thread in "entity" mode for good: every block question would pay the
     * ship lookup with a stale entity.
     */
    public static void reset() {
        DEPTH.get()[0] = 0;
        STACK.get().clear();
        ENTITY.set(Boolean.FALSE);
        SUBJECT.remove();
        TICK.set(Boolean.FALSE);
        LAST.remove();
    }

    /**
     * The shipyard positions that a world position maps to inside the ships around it (none when no ship is there).
     *
     * <p>Ad Astra asks about the block holding the entity's eyes (air) or its feet (temperature tick: blockPosition()).
     * A ship that has moved sits off the world grid, so that block's CENTRE maps to another ship cell than the entity
     * itself does, often the deck or the ceiling, and unsuited crew in a sealed cabin froze or burnt at about half of all
     * deck heights (an earlier pass LIFE-02, 2026-10-15). The entity's own points are mapped instead: its eyes, its body
     * centre and its feet (lifted 0.1 into the body), each when the block asked about is the block Ad Astra computes
     * from that point. 2.1.0: the feet are matched by blockPosition() itself, not by the lifted point (with the feet
     * less than 0.1 below a block boundary the lifted point lay in the next world block, nothing matched and the
     * block centre came back: the LIFE-02 failure at a tenth of all deck heights), and only shipyard cells are returned
     * (an image of a lifted point outside every ship was a world block). The block centre is used only when no entity is
     * known or none of its points is in that block.
     */
    public static List<BlockPos> shipPositions(Level level, BlockPos pos) {
        Entity subject = SUBJECT.get();
        Object[] last = LAST.get();
        if (last != null && last[0] == level && last[1] == subject && pos.equals(last[2])) {
            @SuppressWarnings("unchecked")
            List<BlockPos> again = (List<BlockPos>) last[3];
            return again;   // 2.6.12 (L3-06): the same question again within this check (the tick's cold question after its hot one)
        }
        List<BlockPos> out = new ArrayList<>(2);
        for (double[] c : points(subject, pos)) {
            for (Vector3d v : VSGameUtilsKt.transformToNearbyShipsAndWorld(level, c[0], c[1], c[2], 0.5)) {
                BlockPos p = BlockPos.m_274561_(v.x, v.y, v.z);
                if (!p.equals(pos) && !out.contains(p) && VSGameUtilsKt.isBlockInShipyard(level, p)) {
                    out.add(p);
                }
            }
            previous(level, c, pos, out);
            // 2.4.0 (JOURNEY): ships that have just jumped here, before Valkyrien Skies places them (ArrivalMap)
            ArrivalMap.map(level, c[0], c[1], c[2], pos, out);
        }
        standing(level, subject, pos, out);
        List<BlockPos> cells = List.copyOf(out);
        if (DEPTH.get()[0] > 0) {
            LAST.set(new Object[] {level, subject, pos.m_7949_(), cells});
        }
        return cells;
    }

    /**
     * 2.6.2 (the Moon-descent freeze, the owner 2026-10-28 "continue to try to find and fix that bug"): the cell where Valkyrien
     * Skies itself keeps a player standing on a ship. A check sees the server's world position, which can run a tick or two
     * AHEAD of a falling ship (journey F2: the crew's feet 0.15-0.88 blocks inside the deck at five of fifteen checks of
     * the Moon descent; Ad Astra's temperature tick reads the feet block, which was the deck: -173 C and freeze damage,
     * while the air check at the eyes passed) as well as behind it (K3's case). VS keeps the player's place on the ship
     * as a ship-relative position (the client's ship-relative packets, else the server's own drag), which does not drift
     * with the world clock. That place counts for the block the check asked about (the eyes block for air, the feet block
     * for the temperature tick, the centre's block), only on the ship the player last stood on, and only when the world
     * position is within {@link #STANDING_REACH} of where the record puts the player (a stale record is no cabin).
     */
    private static void standing(Level level, Entity subject, BlockPos asked, List<BlockPos> out) {
        if (!(subject instanceof org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider provider)) {
            return;
        }
        org.valkyrienskies.mod.common.util.EntityDraggingInformation info = provider.getDraggingInformation();
        Long id = info.getLastShipStoodOn();
        org.joml.Vector3dc rel = info.bestRelativeEntityPosition();
        if (id == null || rel == null || !info.isEntityBeingDraggedByAShip()) {
            return;
        }
        double x = subject.m_20185_();
        double y = subject.m_20186_();
        double z = subject.m_20189_();
        Vec3 eyes = subject.m_146892_();
        AABB box = subject.m_20191_();
        double centre = (box.f_82289_ + box.f_82292_) * 0.5;
        // the height above the feet that the asked block stands for (feet blocks: the temperature tick's lifted point)
        double h;
        if (subject.m_20183_().equals(asked)) {
            h = FEET_LIFT;
        } else if (BlockPos.m_274561_(eyes.f_82479_, eyes.f_82480_, eyes.f_82481_).equals(asked)) {
            h = eyes.f_82480_ - y;
        } else if (BlockPos.m_274561_(x, centre, z).equals(asked)) {
            h = centre - y;
        } else {
            return;
        }
        // 2.6.12 (space sweep 6 L3-01): the ship by its id. 2.6.8 let the accepted distance grow with the ship's speed (below)
        // but still found the ship through a fixed 4-block box around the lagging world position, which a fast ship has left
        // behind (about 50-70 m/s, the speed limit is 150): crew in a sealed cabin got no air and no warmth. The distance
        // check below still decides whether the record counts.
        Ship ship = VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips().getById(id);
        if (ship == null || !VSGameUtilsKt.getDimensionId(level).equals(ship.getChunkClaimDimension())) {
            return;
        }
        AABBic yard = ship.getShipAABB();
        if (yard == null) {
            return;
        }
        Vector3d feet = ship.getTransform().getShipToWorld().transformPosition(new Vector3d(rel));
        // 2.6.8 (space sweep 5 C2): the world position runs up to two ticks of the ship's own movement off its record (4.74
        // blocks in a fast Earth free fall, journey J13 2026-10-29: Life Support fell back to the lagging world position),
        // so the reach grows with the ship's speed (m/s, 20 ticks a second)
        double reach = STANDING_REACH + 2.0 * ship.getVelocity().length() / 20.0;
        if (feet.distance(x, y, z) > reach) {
            return;
        }
        Vector3d v = ship.getTransform().getWorldToShip().transformPosition(new Vector3d(feet.x, feet.y + h, feet.z));
        if (v.x < yard.minX() - 1 || v.x > yard.maxX() + 1 || v.y < yard.minY() - 1 || v.y > yard.maxY() + 1
                || v.z < yard.minZ() - 1 || v.z > yard.maxZ() + 1) {
            return;
        }
        BlockPos p = BlockPos.m_274561_(v.x, v.y, v.z);
        if (!p.equals(asked) && !out.contains(p)) {
            out.add(p);
        }
    }

    /**
     * 2.6.0 (space sweep 4 K3): the ships around a point, mapped through where they were a tick ago. A standing player's
     * server position comes from their client, which stands them on the ship as it last saw it, about one tick behind the
     * server (journey5-7, 2026-10-23: height above the floor = ship speed x 0.6-1.4 ticks). On a fast enough ship that point
     * leaves the cabin by this tick's transform, while the previous one still puts it where the player stands. Only cells
     * inside that ship's own shipyard box count (a far point mapped through an old transform is no cabin).
     */
    private static void previous(Level level, double[] c, BlockPos asked, List<BlockPos> out) {
        AABB around = new AABB(c[0] - PREVIOUS_REACH, c[1] - PREVIOUS_REACH, c[2] - PREVIOUS_REACH,
                c[0] + PREVIOUS_REACH, c[1] + PREVIOUS_REACH, c[2] + PREVIOUS_REACH);
        for (Ship ship : VSGameUtilsKt.getShipsIntersecting(level, around)) {
            AABBic yard = ship.getShipAABB();
            if (yard == null) {
                continue;
            }
            Vector3d v = ship.getPrevTickTransform().getWorldToShip().transformPosition(new Vector3d(c[0], c[1], c[2]));
            if (v.x < yard.minX() - 1 || v.x > yard.maxX() + 1 || v.y < yard.minY() - 1 || v.y > yard.maxY() + 1
                    || v.z < yard.minZ() - 1 || v.z > yard.maxZ() + 1) {
                continue;
            }
            BlockPos p = BlockPos.m_274561_(v.x, v.y, v.z);
            if (!p.equals(asked) && !out.contains(p)) {
                out.add(p);
            }
        }
    }

    /** 2.6.0 (space sweep 4 C5): true while Valkyrien Skies carries this entity with a ship it stands on (either side). */
    public static boolean standsOnShip(Entity entity) {
        return entity instanceof org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider p
                && p.getDraggingInformation().isEntityBeingDraggedByAShip();
    }

    /**
     * 2.6.8 (space sweep 5 review J8): true while this entity sits on a seat that is part of a ship (the seat's position is in
     * a ship's shipyard). Valkyrien Skies drags no passenger (isEntityBeingDraggedByAShip is false while mounted), so a
     * seated pilot never counted as aboard for the cabin readout.
     */
    public static boolean seatedOnShip(Entity entity) {
        Entity vehicle = entity.m_20202_();
        return vehicle != null && VSGameUtilsKt.getShipManagingPos(entity.m_9236_(), vehicle.m_20183_()) != null;
    }

    /** The world points mapped for a check of block {@code pos} (see {@link #shipPositions}); /spaceprogram air shows them. */
    public static List<double[]> points(Entity subject, BlockPos pos) {
        List<double[]> points = new ArrayList<>(3);
        if (subject != null) {
            Vec3 eyes = subject.m_146892_();
            AABB box = subject.m_20191_();
            double x = subject.m_20185_();
            double z = subject.m_20189_();
            double centre = (box.f_82289_ + box.f_82292_) * 0.5;
            // 2.19.0: for whoever sits on a ship Valkyrien Skies gives the eyes where the ship's own up puts them, while Ad Astra
            // asks about the block straight above the feet. On a tilted ship these may be two blocks: then nothing matched, the
            // block's centre was looked up instead, in a low cabin often its ceiling, and a driver without a suit lost health
            // in a sealed rover each time its nose dipped
            if (BlockPos.m_274561_(eyes.f_82479_, eyes.f_82480_, eyes.f_82481_).equals(pos)
                    || BlockPos.m_274561_(x, subject.m_20188_(), z).equals(pos)) {
                points.add(new double[] {eyes.f_82479_, eyes.f_82480_, eyes.f_82481_});
            }
            if (BlockPos.m_274561_(x, centre, z).equals(pos)) {
                points.add(new double[] {x, centre, z});
            }
            if (subject.m_20183_().equals(pos)) {
                points.add(new double[] {x, box.f_82289_ + FEET_LIFT, z});
                // 2.6.2: the temperature tick asks about the feet block only; a body standing in a warm cabin is warm even
                // when its server position has run its feet into the deck of a falling ship (journey F2), so its centre
                // and eyes count for that question too (the air check still asks about the eyes alone)
                if (points.stream().noneMatch(q -> q[1] == centre)) {
                    points.add(new double[] {x, centre, z});
                }
                if (points.stream().noneMatch(q -> q[1] == eyes.f_82480_)) {
                    points.add(new double[] {eyes.f_82479_, eyes.f_82480_, eyes.f_82481_});
                }
            }
        }
        if (points.isEmpty()) {
            points.add(new double[] {pos.m_123341_() + 0.5, pos.m_123342_() + 0.5, pos.m_123343_() + 0.5});
        }
        return points;
    }
}
