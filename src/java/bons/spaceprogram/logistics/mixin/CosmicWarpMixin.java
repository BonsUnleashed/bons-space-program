package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.advancement.SpaceProgressEvents;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmic Horizons' planet selector buttons: a warp press is remembered for the Space Program "first warp". */
@Mixin(targets = "net.lointain.cosmos.network.PlanetSelectorButtonMessage", remap = false)
public abstract class CosmicWarpMixin {
    @Inject(method = "handleButtonAction(Lnet/minecraft/world/entity/player/Player;IIII)V", at = @At("HEAD"), remap = false)
    private static void bsp_logistics$warp(Player entity, int buttonID, int x, int y, int z, CallbackInfo ci) {
        SpaceProgressEvents.warpButton(entity, buttonID);
    }
}
