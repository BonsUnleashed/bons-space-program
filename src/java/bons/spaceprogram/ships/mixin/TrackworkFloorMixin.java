package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.frontier.rover.Decks;
import com.llamalad7.mixinextras.sugar.Local;
import edn.stratodonut.trackwork.TrackworkUtil;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.valkyrienskies.core.api.physics.RayCastResult;
import org.valkyrienskies.core.api.ships.PhysShip;

/**
 * 2.19.0 (DS7): Trackwork feels for the ground with three rays per wheel and adds up the speeds of what they hit, so a wheel on the
 * deck of a flying ship is dragged along three times as fast as the deck. The nearest of the three counts, with the speed the deck
 * has where the wheel is ({@link Decks}). On still ground nothing changes.
 */
@Mixin(value = TrackworkUtil.class, remap = false)
public abstract class TrackworkFloorMixin {
    @ModifyArg(method = "clipAndResolvePhys", remap = false, at = @At(value = "INVOKE", ordinal = 1, remap = false,
            target = "Ljava/util/stream/Stream;map(Ljava/util/function/Function;)Ljava/util/stream/Stream;"))
    private static Function<RayCastResult, TrackworkUtil.ReducedRayCastResult> bsp_ships$floor(Function<RayCastResult, TrackworkUtil.ReducedRayCastResult> own,
            @Local(argsOnly = true) PhysShip ship, @Local(argsOnly = true, ordinal = 1) Vector3dc start) {
        return Decks.on() ? ray -> new TrackworkUtil.ReducedRayCastResult(ray.getDistance(), Decks.floor(ship, ray, start)) : own;
    }

    @ModifyArg(method = "clipAndResolvePhys", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Ljava/util/stream/Stream;reduce(Ljava/util/function/BinaryOperator;)Ljava/util/Optional;"))
    private static BinaryOperator<TrackworkUtil.ReducedRayCastResult> bsp_ships$nearest(BinaryOperator<TrackworkUtil.ReducedRayCastResult> own) {
        return Decks.on() ? (a, b) -> b.distance() < a.distance() ? b : a : own;
    }
}
