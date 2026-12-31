package bons.spaceprogram.ships.helm.client;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.world.level.Level;
import org.joml.primitives.AABBd;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.21.0: the crosshair finds a ship where the picture shows it.
 *
 * <p>Valkyrien Skies draws a ship somewhere between its places of two ticks, and that is where it follows the crosshair, too. But whether it looks at a ship at
 * all it decided by the ship's box of the newer tick, one block wider: at 150 blocks a second that box is up to 7.5 blocks ahead of the picture. In the last
 * blocks of a fast ship the crosshair went through everything in some pictures and not in others, and a click on a chest there was lost now and then. The box
 * of the picture counts as well now.
 */
public final class DrawnShips {
    private DrawnShips() {
    }

    /** The ships a line could meet: {@code known} by their boxes of the tick, and those whose drawn box it meets. */
    public static Iterable<Ship> along(Level level, AABBdc line, Iterable<Ship> known) {
        if (!level.f_46443_) {
            return known;
        }
        AABBd box = new AABBd(line);
        String here = VSGameUtilsKt.getDimensionId(level);
        Set<Ship> all = null;
        for (Ship ship : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips()) {
            if (ship instanceof ClientShip drawn && drawn.getRenderAABB().intersectsAABB(box) && ship.getChunkClaimDimension().equals(here)) {
                if (all == null) {
                    all = new LinkedHashSet<>();
                    known.forEach(all::add);
                }
                all.add(ship);
            }
        }
        return all == null ? known : all;
    }

    /** The box of the tick and the drawn one in one: it only says whether the ship is worth a closer look. */
    public static AABBdc box(Ship ship, AABBdc now) {
        return ship instanceof ClientShip drawn ? now.union(drawn.getRenderAABB(), new AABBd()) : now;
    }
}
