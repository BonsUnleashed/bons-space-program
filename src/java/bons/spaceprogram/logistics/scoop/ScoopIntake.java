package bons.spaceprogram.logistics.scoop;

import bons.spaceprogram.logistics.compat.VsBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.ModList;

/**
 * What the scoop's intake faces: the first non-air block up to reach blocks ahead. A scoop on a Valkyrien Skies ship
 * sits in the shipyard, where the block ahead is the ship's own neighbour; there each step ahead is mapped to world
 * space through the ship's transform (only while the shipyard cell is air, i.e. the intake looks out of the hull).
 */
public final class ScoopIntake {
    /** The block found, where, and whether it is part of the scoop's own ship (a hull in the way). */
    public record Hit(BlockState state, BlockPos pos, boolean ownHull) {
    }

    private static final boolean VS = ModList.get().isLoaded("valkyrienskies");

    private ScoopIntake() {
    }

    public static Hit look(Level level, BlockPos pos, Direction facing, int reach) {
        if (VS) {
            Hit h = VsBridge.lookFromShip(level, pos, facing, reach);
            if (h != VsBridge.NOT_ON_SHIP) {
                return h;
            }
        }
        for (int k = 1; k <= reach; k++) {
            BlockPos p = pos.m_5484_(facing, k);
            if (!level.m_46749_(p)) {
                return null;
            }
            BlockState s = level.m_8055_(p);
            if (!s.m_60795_()) {
                return new Hit(s, p, false);
            }
        }
        return null;
    }
}
