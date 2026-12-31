package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.frontier.client.Rolling;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import edn.stratodonut.trackwork.tracks.render.TrackBeltRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 2.19.0 (DS7): {@link TrackworkAngleMixin} for the belt. */
@Mixin(value = TrackBeltRenderer.ScalableScroll.class, remap = false)
public abstract class TrackworkScrollMixin {
    @ModifyExpressionValue(method = "<init>", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/createmod/catnip/animation/AnimationTickHolder;getRenderTime(Lnet/minecraft/world/level/LevelAccessor;)F"))
    private float bsp_ships$scroll(float time, @Local(argsOnly = true) KineticBlockEntity be) {
        return Rolling.time(be, be.getSpeed(), time);
    }
}