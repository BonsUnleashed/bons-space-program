package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.frontier.rover.Wheels;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import edn.stratodonut.trackwork.tracks.forces.PhysicsTrackController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.valkyrienskies.core.impl.game.ships.PhysShipImpl;

/** 2.19.0 (DS7): {@link TrackworkWheelSpringsMixin} for tracks. The first read is the spring's, the second the damper's, which stays. */
@Mixin(value = PhysicsTrackController.class, remap = false)
public abstract class TrackworkTrackSpringsMixin {
    @ModifyExpressionValue(method = "computeForce", remap = false, at = @At(value = "FIELD", ordinal = 0, remap = false,
            target = "Ledn/stratodonut/trackwork/tracks/forces/PhysicsTrackController;suspensionStiffness:F"))
    private float bsp_ships$springs(float stiffness, @Local(argsOnly = true) PhysShipImpl ship) {
        return stiffness * Wheels.springs(ship.getId());
    }
}