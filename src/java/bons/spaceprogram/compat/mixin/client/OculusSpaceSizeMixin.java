package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.ShaderSpaceSize;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2.14.0: beside the camera's position, shader programs can ask for this world's space size ({@link ShaderSpaceSize}). */
@Mixin(targets = "net.irisshaders.iris.uniforms.CameraUniforms", remap = false)
public abstract class OculusSpaceSizeMixin {
    @Inject(method = "addCameraUniforms(Lnet/irisshaders/iris/gl/uniform/UniformHolder;Lnet/irisshaders/iris/uniforms/FrameUpdateNotifier;)V",
            at = @At("RETURN"), remap = false)
    private static void bsp_compat$spaceSize(@Coerce Object uniforms, @Coerce Object frames, CallbackInfo ci) {
        ShaderSpaceSize.offer(uniforms);
    }
}
