package bons.spaceprogram.ships.space;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3ic;
import org.valkyrienskies.core.api.world.LevelYRange;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.21.0: in space there is nothing where nothing is loaded.
 *
 * <p>Valkyrien Skies 2.4.11 gives every world one body for its ground, made once, and says of it that not all of it is loaded
 * (VSVoxelCollisionShapeData.shipVoxelsFullyLoaded = false). Between the bottom and the top of the world's height range ({@link VsHeight}) the
 * physics then holds a ship still before it comes to a place that is not loaded; the ship keeps its speed and goes on once the place is there. On a
 * planet that is right: nothing falls through ground that is still on its way. In space there is no ground, and it did harm. The physics has a
 * thread of its own and goes on while the server stands still, to save the world for example, so a ship at 150 blocks a second is at the end of
 * what is loaded within a second. Of two docked ships one was held there while the other flew on, and that tore at the joint between them: a ferry with
 * a rover in its hold went from 150 to 177 and to 76 blocks a second and tipped by 24 degrees.
 *
 * <p>So the ground of a star system counts as loaded everywhere (mixin.VsOpenSpaceMixin), as long as Cosmic Horizons calls that world space and
 * ships weigh nothing in it: nothing can fall there. Blocks that are loaded stop a ship as before. The body knows its height range, not its
 * world, so where any other world has the same range everything stays as it was.
 */
public final class OpenSpace {
    private record Ground(int bottom, int top, boolean open) {
    }

    private static final Map<String, Ground> GROUNDS = new ConcurrentHashMap<>();

    private OpenSpace() {
    }

    /** What the ground of {@code level} is like. Set while the world loads; the body of its ground is made after the server's first tick. */
    static void set(ServerLevel level, boolean open) {
        LevelYRange range = VSGameUtilsKt.getYRange(level);
        GROUNDS.put(VSGameUtilsKt.getDimensionId(level), new Ground(range.getMinY(), range.getMaxY(), open));
    }

    static void forget(ServerLevel level) {
        GROUNDS.remove(VSGameUtilsKt.getDimensionId(level));
    }

    /** Whether the body between these corners is the ground of open space (asked on the physics thread when a body is made). */
    public static boolean isGround(Vector3ic min, Vector3ic max) {
        if (min.x() != Integer.MIN_VALUE || max.x() != Integer.MAX_VALUE) {
            return false;                                                     // a ship
        }
        boolean open = false;
        for (Ground g : GROUNDS.values()) {
            if (g.bottom() == min.y() && g.top() == max.y()) {
                if (!g.open()) {
                    return false;
                }
                open = true;
            }
        }
        return open;
    }
}
