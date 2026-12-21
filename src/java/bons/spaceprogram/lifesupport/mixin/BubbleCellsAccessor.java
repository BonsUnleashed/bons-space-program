package bons.spaceprogram.lifesupport.mixin;

import java.util.Set;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 2.4.0 (JOURNEY): the cells an oxygen distributor or gravity normalizer filled at its last refresh (lastDistributedBlocks;
 * Ad Astra clears exactly these when the bubble shrinks or the machine stops). CabinAir writes them into the world a ship
 * jumps to, and hands them to the machine's copy there, which Ad Astra creates without them.
 */
@Mixin(targets = {"earth.terrarium.adastra.common.blockentities.machines.OxygenDistributorBlockEntity",
        "earth.terrarium.adastra.common.blockentities.machines.GravityNormalizerBlockEntity"}, remap = false)
public interface BubbleCellsAccessor {
    @Accessor(value = "lastDistributedBlocks", remap = false)
    Set<BlockPos> bsp_life$cells();
}
