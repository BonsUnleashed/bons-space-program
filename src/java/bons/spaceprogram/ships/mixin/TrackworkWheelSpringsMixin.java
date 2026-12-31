package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.frontier.rover.Wheels;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import edn.stratodonut.trackwork.tracks.forces.SimpleWheelController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.valkyrienskies.core.impl.game.ships.PhysShipImpl;

/** 2.19.0 (DS7): springs made for the Earth throw a rover off the Moon: aboard a ship with a helm they suit the world's gravity. */
@Mixin(value = SimpleWheelController.class, remap = false)
public abstract class TrackworkWheelSpringsMixin {
    @ModifyExpressionValue(method = "computeForce", remap = false, at = @At(value = "FIELD", remap = false,
            target = "Ledn/stratodonut/trackwork/tracks/forces/SimpleWheelController;suspensionStiffness:F"))
    private float bsp_ships$springs(float stiffness, @Local(argsOnly = true) PhysShipImpl ship) {
        return stiffness * Wheels.springs(ship.getId());
    }
}