package bons.spaceprogram.lifesupport;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.joml.Matrix4d;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.4.0 (JOURNEY): where a ship that has just jumped into a level will be, for the air lookups of the people on it.
 *
 * <p>Valkyrien Skies applies a jump a few ticks after it is asked for (1 to 5 in the journey rigs); until then it still places
 * the ship where it was in the old world, so a crew member already standing in the new world found no ship around and
 * had no air for those ticks. ShipSpace also maps the crew's points through the transform the ship is jumping to, until
 * Valkyrien Skies reports the ship there (or 3 seconds pass). Fed by CabinAir from ShipTravelEvent.
 */
public final class ArrivalMap {
    private static final int MAX_TICKS = 60;
    private static final double ARRIVED = 0.5;

    /** before = where Valkyrien Skies had the ship when it jumped (in the old world): once it reports another place in the new
     *  world, the jump is applied, even if the ship has moved on from its target since. */
    private record Arrival(ResourceKey<Level> level, String dimension, Matrix4d worldToShip, Vector3dc target, Vector3dc before, long until) {
    }

    /** By ship id; read from Ad Astra's entity checks, written on the server thread. */
    private static final Map<Long, Arrival> ARRIVALS = new ConcurrentHashMap<>();

    private ArrivalMap() {
    }

    static void arrive(ServerShip ship, ServerLevel to, Vector3dc position, Quaterniondc rotation, long now) {
        ShipTransform t = ship.getTransform();
        Vector3dc inShip = t.getPositionInShip();
        Matrix4d shipToWorld = new Matrix4d().translation(position).rotate(rotation).scale(t.getShipToWorldScaling())
                .translate(-inShip.x(), -inShip.y(), -inShip.z());
        ARRIVALS.put(ship.getId(), new Arrival(to.m_46472_(), VSGameUtilsKt.getDimensionId(to), shipToWorld.invert(new Matrix4d()),
                new Vector3d(position), new Vector3d(t.getPositionInWorld()), now + MAX_TICKS));
    }

    /** Adds the shipyard cells of ships still arriving in {@code level} that the world point x, y, z lies in. */
    static void map(Level level, double x, double y, double z, BlockPos asked, List<BlockPos> out) {
        if (ARRIVALS.isEmpty()) {
            return;
        }
        ResourceKey<Level> key = level.m_46472_();
        for (Arrival a : ARRIVALS.values()) {
            if (!a.level.equals(key)) {
                continue;
            }
            Vector3d v = a.worldToShip.transformPosition(new Vector3d(x, y, z));
            BlockPos p = BlockPos.m_274561_(v.x, v.y, v.z);
            if (!p.equals(asked) && !out.contains(p) && VSGameUtilsKt.isBlockInShipyard(level, p)) {
                out.add(p);
            }
        }
    }

    /**
     * 2.6.0 (space sweep 4 R3): the world point {@code at} in the shipyard of a ship still arriving (Valkyrien Skies has not
     * applied its jump yet), or null when it is not arriving. ArrivalHold keeps a crew member's place in it at a logout.
     */
    public static Vector3d toShip(long shipId, Vector3dc at) {
        Arrival a = ARRIVALS.get(shipId);
        return a == null ? null : a.worldToShip.transformPosition(new Vector3d(at));
    }

    /** Server tick end: an arrival ends when Valkyrien Skies has the ship at its target, or after MAX_TICKS. */
    static void tick(MinecraftServer server) {
        if (ARRIVALS.isEmpty()) {
            return;
        }
        long now = server.m_129921_();
        ARRIVALS.entrySet().removeIf(e -> {
            Arrival a = e.getValue();
            if (now >= a.until) {
                return true;
            }
            LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips().getById(e.getKey());
            if (ship == null || !a.dimension.equals(ship.getChunkClaimDimension())) {
                return false;
            }
            Vector3dc at = ship.getTransform().getPositionInWorld();
            return at.distance(a.target) < ARRIVED || at.distance(a.before) > ARRIVED;
        });
    }

    static void clear() {
        ARRIVALS.clear();
    }
}
