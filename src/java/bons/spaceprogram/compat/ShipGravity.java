package bons.spaceprogram.compat;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * T4: Valkyrien Skies lookups for gravity bubbles on ships. A normalizer on a ship flood-fills the ship's interior in
 * ship (shipyard) coordinates; the people on board are at world coordinates. VS's transformToNearbyShipsAndWorld maps a
 * world point into every ship whose world box is within 0.5 blocks of it (the same call Bons Space Life Support uses
 * for oxygen bubbles on ships), and the mapped block is looked up in the level's shipyard coverage. Common VS overloads
 * only (KNOWLEDGE 2026-10-11: never reflect on VSGameUtilsKt).
 */
public final class ShipGravity {
    private ShipGravity() {
    }

    static boolean inShipyard(ServerLevel level, BlockPos pos) {
        return VSGameUtilsKt.isBlockInShipyard(level, pos);
    }

    /** The bubble gravity at a world point inside a ship (NaN for none). */
    static float lookup(ServerLevel level, Long2FloatOpenHashMap ships, double x, double y, double z) {
        List<Vector3d> images = VSGameUtilsKt.transformToNearbyShipsAndWorld(level, x, y, z, 0.5);
        int wx = Mth.m_14107_(x);
        int wy = Mth.m_14107_(y);
        int wz = Mth.m_14107_(z);
        for (Vector3d v : images) {
            int bx = Mth.m_14107_(v.x);
            int by = Mth.m_14107_(v.y);
            int bz = Mth.m_14107_(v.z);
            if (bx == wx && by == wy && bz == wz) {
                continue;   // the world point itself
            }
            float g = ships.get(BlockPos.m_121882_(bx, by, bz));
            if (!Float.isNaN(g)) {
                return g;
            }
        }
        return Float.NaN;
    }

    /** L9: a spawn box near a ship (its world box) is refused. */
    static boolean nearShip(ServerLevel level, net.minecraft.world.phys.AABB box) {
        return VSGameUtilsKt.getShipsIntersecting(level, box).iterator().hasNext();
    }
}
