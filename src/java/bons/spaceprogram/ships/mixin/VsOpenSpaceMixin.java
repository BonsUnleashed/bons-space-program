package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.OpenSpace;
import org.joml.Vector3ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.valkyrienskies.core.internal.physics.VSVoxelCollisionShapeData;

/**
 * 2.21.0: the ground of the star systems counts as loaded everywhere, so ships are not held back there where nothing is loaded ({@link OpenSpace}).
 * The physics asks this once, when it makes a body of blocks: a ship's, or the ground of a world.
 */
@Mixin(value = VSVoxelCollisionShapeData.class, remap = false)
public abstract class VsOpenSpaceMixin {
    @Shadow
    public abstract Vector3ic getMinDefined();

    @Shadow
    public abstract Vector3ic getMaxDefined();

    @Inject(method = "getShipVoxelsFullyLoaded", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void bsp_ships$openSpace(CallbackInfoReturnable<Boolean> cir) {
        if (OpenSpace.isGround(getMinDefined(), getMaxDefined())) {
            cir.setReturnValue(true);
        }
    }
}
