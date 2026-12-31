package bons.spaceprogram.ships.compat;

import java.util.Set;
import mekanism.common.content.network.BoxedChemicalNetwork;
import mekanism.common.tile.transmitter.TileEntityPressurizedTube;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/** 2.15.0: where a pressurized tube's line ends. Loaded only through ReactorPort, which checks for Mekanism first. */
public final class MekanismTubes {
    private MekanismTubes() {
    }

    /** Touches what this class needs of Mekanism once: throws a LinkageError if it changed shape. */
    public static boolean ready() {
        return TileEntityPressurizedTube.class != null && BoxedChemicalNetwork.class != null;
    }

    public static boolean isTube(BlockEntity be) {
        return be instanceof TileEntityPressurizedTube;
    }

    /** The sides of the block at {@code end} that the tube's line is connected to (none: it does not get there). */
    public static Set<Direction> sides(BlockEntity tube, BlockPos end) {
        BoxedChemicalNetwork line = tube instanceof TileEntityPressurizedTube t ? t.getTransmitter().getTransmitterNetwork() : null;
        return line != null && line.hasAcceptor(end) ? line.getAcceptorDirections(end) : Set.of();
    }
}
