package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.frontier.client.Rolling;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import edn.stratodonut.trackwork.tracks.render.PhysEntityTrackRenderer;
import edn.stratodonut.trackwork.tracks.render.SuspensionRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 2.19.0 (DS7): Trackwork turns its track wheels by time x speed. With a speed that changes all the time they would jump about, so
 * a driven ship's get the time that puts them where the way it has rolled puts them.
 */
@Mixin(value = {SuspensionRenderer.class, PhysEntityTrackRenderer.class}, remap = false)
public abstract class TrackworkAngleMixin {
    @ModifyExpressionValue(method = "getAngleForBE", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/createmod/catnip/animation/AnimationTickHolder;getRenderTime(Lnet/minecraft/world/level/LevelAccessor;)F"))
    private static float bsp_ships$angle(float time, @Local(argsOnly = true) KineticBlockEntity be) {
        return Rolling.time(be, be.getSpeed(), time);
    }
}