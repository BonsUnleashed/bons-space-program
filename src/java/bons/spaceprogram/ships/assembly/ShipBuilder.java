package bons.spaceprogram.ships.assembly;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.impl.config.VSCoreConfig;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/**
 * Turns a set of blocks into a ship with Valkyrien Skies' own assembler (block entities, Create and Clockwork parts and
 * Valkyrien Skies' assembly events included), directly in the blocks' dimension. vtil copied blocks itself: it created
 * every ship in the overworld first, and its neighbour updates very probably broke assembled doors, beds and tall plants.
 * Ships made here are remembered for a minute so that Valkyrien Skies' post-assembly connectivity rebuild can leave out the
 * plain-world chunks they came from (see mixin.VsAssemblyConnectivityMixin).
 */
public final class ShipBuilder {
    private static final long REMEMBER_NANOS = 60_000_000_000L;
    private static final Map<Long, Long> RECENT = new ConcurrentHashMap<>();
    /** True while our assemble call runs (Valkyrien Skies runs the rebuild at once when every chunk already ticks). */
    private static final ThreadLocal<Boolean> ASSEMBLING = ThreadLocal.withInitial(() -> false);

    private ShipBuilder() {
    }

    public static ServerShip assemble(ServerLevel level, Set<BlockPos> blocks) {
        if (blocks.isEmpty()) {
            return null;
        }
        ServerShip ship;
        ASSEMBLING.set(true);
        try {
            ship = ShipAssembler.assembleToShip(level, blocks, 1.0);
        } finally {
            ASSEMBLING.set(false);
        }
        if (ship != null) {
            long now = System.nanoTime();
            RECENT.values().removeIf(at -> now - at > REMEMBER_NANOS);
            RECENT.put(ship.getId(), now);
        }
        return ship;
    }

    /**
     * Whether Valkyrien Skies' forced connectivity update of chunk (x, z) after assembling {@code toShip} can be left out:
     * a ship of ours, a plain-world chunk, world connectivity off (nothing reads world connectivity then).
     */
    public static boolean skipWorldConnectivity(ServerLevel level, ServerShip toShip, int chunkX, int chunkZ) {
        if (level == null || !(ASSEMBLING.get() || toShip != null && RECENT.containsKey(toShip.getId()))) {
            return false;
        }
        try {
            if (VSCoreConfig.SERVER.getSp().getEnableWorldConnectivity()) {
                return false;
            }
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        if (VSGameUtilsKt.isChunkInShipyard(level, chunkX, chunkZ)) {
            return false;
        }
        long id = toShip == null ? -1L : toShip.getId();
        if (LOGGED.add(id)) {
            if (LOGGED.size() > 64) {
                LOGGED.clear();
                LOGGED.add(id);
            }
            LOG.info("Bons Space Program [ships]: ship {} assembled; Valkyrien Skies' connectivity rebuild leaves out the world chunks it came from", id);
        }
        return true;
    }

    private static final Set<Long> LOGGED = ConcurrentHashMap.newKeySet();
    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("Bons Space Program");
}
