package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.assembly.ShipBuilder;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.internal.world.VsiServerShipWorld;
import org.valkyrienskies.core.internal.world.chunks.VsiTerrainUpdate;
import org.valkyrienskies.mod.common.assembly.ShipAssembler;

/**
 * After an assembly, Valkyrien Skies 2.4.11 rebuilds the block connectivity of every non-empty section of every chunk
 * involved, the plain-world chunks the blocks came from included, even with world connectivity switched off (it never
 * reads that data then). Over terrain that took seconds per rocket (a 20-block rocket: 3 s on the ship rig; 8 decks: 1 to
 * 9 minutes) and leaves those terrain sections tracked from then on. For ships made by our rocket assembler, the
 * plain-world sections are skipped while world connectivity is off; the ship's own chunks are rebuilt as before. Other
 * mods' assemblies are left as they are. (Starlance's assembler moved blocks itself and never triggered this.)
 */
@Mixin(value = ShipAssembler.class, remap = false)
public abstract class VsAssemblyConnectivityMixin {
    @WrapOperation(method = "moveBlocksFromTo$lambda$16", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lorg/valkyrienskies/core/internal/world/VsiServerShipWorld;forceUpdateConnectivityChunk(Ljava/lang/String;IIILorg/valkyrienskies/core/internal/world/chunks/VsiTerrainUpdate;)V"))
    private static void bsp_ships$shipChunksOnly(VsiServerShipWorld world, String dimension, int chunkX, int sectionY, int chunkZ,
                                                        VsiTerrainUpdate update, Operation<Void> original,
                                                        @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true, ordinal = 1) ServerShip toShip) {
        if (ShipBuilder.skipWorldConnectivity(level, toShip, chunkX, chunkZ)) {
            return;
        }
        original.call(world, dimension, chunkX, sectionY, chunkZ, update);
    }
}
