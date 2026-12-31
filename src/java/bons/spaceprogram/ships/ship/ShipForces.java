package bons.spaceprogram.ships.ship;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.PhysShip;
import org.valkyrienskies.core.api.ships.ShipPhysicsListener;
import org.valkyrienskies.core.api.world.PhysLevel;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Everything on one ship that pushes it (thrusters, gyros, drag inducers, magnets): a transient Valkyrien Skies
 * attachment whose {@link #physTick} runs on the physics thread every physics step. Block entities register a
 * {@link ForceSource} under their shipyard position and change only that source's own immutable/volatile state from the
 * server thread; the physics thread never reads world or block-entity state. Drag inducers are summed per ship so that
 * many of them never overshoot (see {@link DragSource}). Rebuilt by the block entities after every load (not saved).
 */
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.NONE, isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        getterVisibility = JsonAutoDetect.Visibility.NONE, setterVisibility = JsonAutoDetect.Visibility.NONE)
public final class ShipForces implements ShipPhysicsListener {
    private static final double DEFAULT_STEP = 1.0 / 60.0;
    private final ConcurrentHashMap<Long, ForceSource> sources = new ConcurrentHashMap<>();
    private final DragSource.Total drag = new DragSource.Total();
    private final ThrusterSource.Total thrust = new ThrusterSource.Total();
    /** 2.6.8 (space sweep 5 review S7): one leveller per ship, fed by its LEVEL gyros. */
    private final GyroSource.Leveller leveller = new GyroSource.Leveller();
    /** 2.10.0: how the helm's gyros hold the ship between two server ticks; they join it like the leveller. */
    public final bons.spaceprogram.ships.helm.SteadyHand hand = new bons.spaceprogram.ships.helm.SteadyHand();
    private final org.joml.Vector3d held = new org.joml.Vector3d();
    private final org.joml.Vector3d heldWorld = new org.joml.Vector3d();
    /** 2.10.0: the ship's named channels (cockpit blocks, the helm's own demands) and the helm that flies it. */
    public final bons.spaceprogram.ships.helm.ShipBus bus = new bons.spaceprogram.ships.helm.ShipBus();
    /** 2.15.0 (ND2): the ship's fission reactors, as its Steam Regulators report them. */
    public final bons.spaceprogram.ships.reactor.ReactorWatch reactors = new bons.spaceprogram.ships.reactor.ReactorWatch();
    /** Counts every source put or removed: the helm looks for engines again when it changes. */
    private final java.util.concurrent.atomic.AtomicInteger changes = new java.util.concurrent.atomic.AtomicInteger();

    public static ShipForces of(LoadedServerShip ship) {
        return ship.getOrPutAttachment(ShipForces.class, ShipForces::new);
    }

    /** The forces of the ship whose shipyard holds {@code pos}, or null when {@code pos} is not on a loaded ship. */
    public static ShipForces at(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        return ship == null ? null : of(ship);
    }

    /** Register (or keep) {@code source} at {@code pos}; cheap when it is already there. */
    public void put(BlockPos pos, ForceSource source) {
        long key = pos.m_121878_();
        if (sources.get(key) != source) {
            sources.put(key, source);
            changes.incrementAndGet();
        }
    }

    /** 2.10.0: see {@link #changes}. */
    public int changes() {
        return changes.get();
    }

    /** 2.10.0: every position something is registered at (server thread). */
    public void eachPosition(java.util.function.BiConsumer<BlockPos, ForceSource> each) {
        sources.forEach((key, source) -> each.accept(BlockPos.m_122022_(key), source));
    }

    public ForceSource get(BlockPos pos) {
        return sources.get(pos.m_121878_());
    }

    /** Remove whatever is registered at {@code pos}. */
    public void remove(BlockPos pos) {
        sources.remove(pos.m_121878_());
        changes.incrementAndGet();
    }

    /** Remove {@code source} if it is still the one registered at {@code pos}. */
    public void remove(BlockPos pos, ForceSource source) {
        sources.remove(pos.m_121878_(), source);
        changes.incrementAndGet();
    }

    public int size() {
        return sources.size();
    }

    @Override
    public void physTick(PhysShip ship, PhysLevel level) {
        physTick(ship, level, DEFAULT_STEP);
    }

    @Override
    public void physTick(PhysShip ship, PhysLevel level, double step) {
        if (sources.isEmpty()) {
            return;
        }
        double dt = step > 0.0 && step < 1.0 ? step : DEFAULT_STEP;
        drag.reset();
        thrust.reset();
        leveller.reset();
        double led = 0.0;
        for (ForceSource source : sources.values()) {
            if (source instanceof ThrusterSource t) {
                t.addTo(thrust, ship);
            } else if (source instanceof JetSource j) {
                j.addTo(thrust, ship);
            } else if (source instanceof DragSource d) {
                d.addTo(drag);
            } else if (source instanceof GyroSource g) {
                g.addTo(leveller, ship, dt);
                led += g.led();
            } else {
                source.apply(ship, dt);
            }
        }
        thrust.limit(ship, dt);
        drag.apply(ship, dt);
        leveller.apply(ship);
        hold(ship, led, dt);
    }

    /** 2.10.0: the helm's gyros together, {@code most} N m about each axis (it also watches the ship when it has none). */
    private void hold(PhysShip ship, double most, double dt) {
        org.joml.Quaterniondc q = ship.getTransform().getShipToWorldRotation();
        org.joml.Vector3dc w = ship.getAngularVelocity();
        hand.torque(q, w, ship.getMomentOfInertia(), most, dt, held);
        if (held.lengthSquared() <= 0.0) {
            return;
        }
        if (GyroSource.tooFast(w) && q.transform(held, heldWorld).dot(w) >= 0.0) {
            hand.withheld();
            return;
        }
        ship.applyBodyTorque(held);
    }
}
