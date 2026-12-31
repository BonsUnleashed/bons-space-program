package bons.spaceprogram.lifesupport;

import bons.spaceprogram.lifesupport.mixin.BubbleCellsAccessor;
import java.util.Set;
import net.minecraft.core.BlockPos;

/** 2.19.0 (DS4): the blocks of the room an Ad Astra oxygen distributor keeps in air, as Ad Astra itself last found them. */
public final class RoomCells {
    private RoomCells() {
    }

    /** Null when the look into Ad Astra's distributor is not in place. */
    public static Set<BlockPos> of(Object distributor) {
        return distributor instanceof BubbleCellsAccessor cells ? cells.bsp_life$cells() : null;
    }
}