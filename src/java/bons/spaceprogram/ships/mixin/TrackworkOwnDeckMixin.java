package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.frontier.rover.Decks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import edn.stratodonut.trackwork.TrackworkUtil;
import edn.stratodonut.trackwork.tracks.forces.OleoWheelController;
import edn.stratodonut.trackwork.tracks.forces.PhysicsTrackController;
import edn.stratodonut.trackwork.tracks.forces.SimpleWheelController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 2.19.0 (DS7): a rover that is docked in a ship's hold and the ship are one body, so its wheels cannot push it off that deck
 * ({@link Decks}). They still feel for it, so they are seen standing on it. Every push of a wheel or track is counted times the one
 * number that is set to 0 here: spring, damper and grip.
 */
@Mixin(value = {SimpleWheelController.class, PhysicsTrackController.class, OleoWheelController.class}, remap = false)
public abstract class TrackworkOwnDeckMixin {
    @ModifyExpressionValue(method = "computeForce", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Ledn/stratodonut/trackwork/TrackworkUtil;clipAndResolvePhys(Lorg/valkyrienskies/core/api/world/PhysLevel;Lorg/valkyrienskies/core/api/ships/PhysShip;Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;DI[J)Ledn/stratodonut/trackwork/TrackworkUtil$ClipResult;"))
    private TrackworkUtil.ClipResult bsp_ships$ownDeck(TrackworkUtil.ClipResult clip, @Local(argsOnly = true) LocalDoubleRef power) {
        if (clip.groundVelocity() instanceof Decks.Deck) {
            power.set(0.0);
        }
        return clip;
    }
}
