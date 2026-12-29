package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.ships.helm.client.HelmClient;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2.10.0: the same when a screen closes and the game looks up which keys are down (see HelmClient.held). */
@Mixin(value = KeyMapping.class, remap = false)
public abstract class KeyHeldMixin {
    @Inject(method = "m_90829_()V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_ships$heldKeys(CallbackInfo ci) {
        if (HelmClient.held()) {
            ci.cancel();
        }
    }
}
