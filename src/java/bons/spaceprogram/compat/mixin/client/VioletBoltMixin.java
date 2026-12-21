package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.AirEffects;
import net.minecraft.client.renderer.entity.LightningBoltRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * 2.6.18 (space sweep 7 VE5, the owner 2026-11-22 "DO IT ALL!"): violet forks in Venus' acid storm. Minecraft draws a bolt as
 * four layers of additive quads through LightningBoltRenderer.quad, each call handed the same colour (0.45, 0.45, 0.5);
 * on Venus (venus_violet_lightning, AirEffects.violet) these three arguments become a violet. Everything else about the
 * bolt (shape, flash, thunder, Oculus' own lightning render type) is untouched; elsewhere the colour stays Minecraft's.
 * Premise (tools/compat_javap_proofs.py vanilla_sites): render calls quad four times and quad colours its vertices
 * from those arguments.
 */
@Mixin(value = LightningBoltRenderer.class, remap = false)
public abstract class VioletBoltMixin {
    private static final String RENDER = "m_7392_(Lnet/minecraft/world/entity/LightningBolt;FFLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
    private static final String QUAD = "Lnet/minecraft/client/renderer/entity/LightningBoltRenderer;m_115272_(Lorg/joml/Matrix4f;"
            + "Lcom/mojang/blaze3d/vertex/VertexConsumer;FFIFFFFFFFZZZZ)V";

    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = QUAD, remap = false), index = 7, remap = false)
    private float bsp_compat$violetRed(float red) {
        return AirEffects.violet() ? 0.55F : red;
    }

    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = QUAD, remap = false), index = 8, remap = false)
    private float bsp_compat$violetGreen(float green) {
        return AirEffects.violet() ? 0.30F : green;
    }

    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = QUAD, remap = false), index = 9, remap = false)
    private float bsp_compat$violetBlue(float blue) {
        return AirEffects.violet() ? 0.72F : blue;
    }
}
