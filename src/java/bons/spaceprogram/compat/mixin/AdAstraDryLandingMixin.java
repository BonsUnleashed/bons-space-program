package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.DryLanding;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Ad Astra's landing (rocket menu -> lander) on a Cosmic Horizons planet comes down on dry ground: see DryLanding. */
@Mixin(targets = "earth.terrarium.adastra.common.utils.ModUtils", remap = false)
public abstract class AdAstraDryLandingMixin {
    @ModifyVariable(method = "land(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("HEAD"), argsOnly = true, remap = false)
    private static Vec3 bsp_compat$dry(Vec3 pos, ServerPlayer player, ServerLevel target, Vec3 original) {
        return DryLanding.adjust(player, target, pos);
    }
}
