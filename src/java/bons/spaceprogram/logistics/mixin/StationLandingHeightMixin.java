package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.stations.Stations;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Ad Astra's ModUtils.land: a landing over one of this jar's stations starts 14 blocks above it instead of at y 600
 * (Stations.landingOverStation). Only Y changes, only in a star system over a recorded station; Bons Space Compat's dry
 * landing leaves star-system landings alone (their flat floor counts as dry). Priority 900 like compat's landing guard.
 */
@Mixin(targets = "earth.terrarium.adastra.common.utils.ModUtils", remap = false, priority = 900)
public abstract class StationLandingHeightMixin {
    @ModifyVariable(method = "land(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("HEAD"), argsOnly = true, remap = false)
    private static Vec3 bsp_logistics$lowDrop(Vec3 pos, ServerPlayer player, ServerLevel target, Vec3 original) {
        return Stations.landingOverStation(target, pos);
    }
}
