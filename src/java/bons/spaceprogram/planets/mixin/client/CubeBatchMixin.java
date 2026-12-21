package bons.spaceprogram.planets.mixin.client;

import bons.spaceprogram.planets.client.SphereBatch;
import bons.spaceprogram.planets.client.SphereOwnership;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.invoke.MethodHandles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cosmic Horizons' MCreator shape-builder template, identical in its four planet builders: begin(mode, texture,
 * update) starts the shared Tesselator builder, add(x, y, z, u, v, color) writes a vertex, end() uploads it into a new
 * VertexBuffer kept in the static field vertexBuffer (closing the previous one), clear() closes it. See SphereBatch.
 */
@Mixin(targets = {
        "net.lointain.cosmos.procedures.RenderMINTProcedure",
        "net.lointain.cosmos.procedures.TexturedcubeProcedure",
        "net.lointain.cosmos.procedures.TexturedCubeCuratedProcedure",
        "net.lointain.cosmos.procedures.CubeProcedure",
        "net.lointain.cosmos.procedures.RingsProcedure",
        "net.lointain.cosmos.procedures.Ring1Procedure",
        "net.lointain.cosmos.procedures.Ring2Procedure",
        "net.lointain.cosmos.procedures.Ring3Procedure",
        "net.lointain.cosmos.procedures.Ring4Procedure"}, remap = false)
public abstract class CubeBatchMixin {
    @Shadow(remap = false)
    private static BufferBuilder bufferBuilder;
    @Shadow(remap = false)
    private static VertexBuffer vertexBuffer;

    @Unique
    private static SphereBatch bsp_planets$batch;

    @Unique
    private static SphereBatch bsp_planets$batch() {
        SphereBatch b = bsp_planets$batch;
        if (b == null) {
            b = SphereBatch.forTarget(MethodHandles.lookup().lookupClass());
            bsp_planets$batch = b;
        }
        return b;
    }

    @Inject(method = "begin", at = @At("RETURN"), remap = false)
    private static void bsp_planets$begin(VertexFormat.Mode mode, boolean texture, boolean update, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            bsp_planets$batch().start(mode, texture);
        }
    }

    @Inject(method = "add(DDDFFI)V", at = @At("HEAD"), remap = false)
    private static void bsp_planets$add(double x, double y, double z, float u, float v, int color, CallbackInfo ci) {
        bsp_planets$batch().add(x, y, z, u, v, color);
    }

    @Inject(method = "add(DI)V", at = @At("HEAD"), remap = false)
    private static void bsp_planets$cube(double size, int color, CallbackInfo ci) {
        bsp_planets$batch().poison();
    }

    @Inject(method = "end", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_planets$end(CallbackInfo ci) {
        VertexBuffer sphere = bsp_planets$batch().finish(bufferBuilder);
        if (sphere != null) {
            if (vertexBuffer != null && vertexBuffer != sphere && !SphereOwnership.owns(vertexBuffer)) {
                vertexBuffer.close();
            }
            vertexBuffer = sphere;
            ci.cancel();
        }
    }

    /** Cosmic Horizons closes the previous buffer before each rebuild; cached spheres are closed only by the cache. */
    @Redirect(method = {"clear", "end"}, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;close()V"), remap = false)
    private static void bsp_planets$close(VertexBuffer buffer) {
        if (!SphereOwnership.owns(buffer)) {
            buffer.close();
        }
    }
}
