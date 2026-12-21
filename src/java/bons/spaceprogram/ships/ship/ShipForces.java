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
        }
    }

    public ForceSource get(BlockPos pos) {
        return sources.get(pos.m_121878_());
    }

    /** Remove whatever is registered at {@code pos}. */
    public void remove(BlockPos pos) {
        sources.remove(pos.m_121878_());
    }

    /** Remove {@code source} if it is still the one registered at {@code pos}. */
    public void remove(BlockPos pos, ForceSource source) {
        sources.remove(pos.m_121878_(), source);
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
        for (ForceSource source : sources.values()) {
            if (source instanceof ThrusterSource t) {
                t.addTo(thrust, ship);
            } else if (source instanceof DragSource d) {
                d.addTo(drag);
            } else if (source instanceof GyroSource g) {
                g.addTo(leveller, ship, dt);
            } else {
                source.apply(ship, dt);
            }
        }
        thrust.limit(ship, dt);
        drag.apply(ship, dt);
        leveller.apply(ship);
    }
}
