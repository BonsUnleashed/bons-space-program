package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.ships.helm.client.CrewAim;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 2.10.0: whoever walks on a ship clicks on what the crosshair showed (see CrewAim). */
@Mixin(value = Minecraft.class, remap = false)
public abstract class CrewAimMixin {
    @WrapOperation(method = "m_91398_()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;m_109087_(F)V", remap = false), remap = false)
    private void bsp_ships$aim(GameRenderer renderer, float partial, Operation<Void> original) {
        if (!CrewAim.keep()) {
            original.call(renderer, partial);
        }
    }
}
