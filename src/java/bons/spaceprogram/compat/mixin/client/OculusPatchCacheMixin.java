package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.ShaderPatchCache;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 2.6.7 (space sweep 5): Oculus 1.8.0's shader patch cache stores every entry under a key its own patch has just changed,
 * so it never finds one, and every world change patched the whole shader pack again (see ShaderPatchCache). The cache's
 * put clears the key's shader type first; its get (reached only after containsKey found the key) counts a program found.
 * Both patch methods use the cache: the graphics programs (transform) and the compute ones (transformCompute).
 */
@Mixin(targets = "net.irisshaders.iris.pipeline.transform.TransformPatcher", remap = false)
public abstract class OculusPatchCacheMixin {
    private static final String TRANSFORM = "transform(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;"
            + "Ljava/lang/String;Ljava/lang/String;Lnet/irisshaders/iris/pipeline/transform/parameter/Parameters;)Ljava/util/Map;";
    private static final String COMPUTE = "transformCompute(Ljava/lang/String;Ljava/lang/String;"
            + "Lnet/irisshaders/iris/pipeline/transform/parameter/Parameters;)Ljava/util/Map;";

    @Redirect(method = {TRANSFORM, COMPUTE}, remap = false,
            at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", remap = false))
    private static Object bsp_compat$storeKey(Map<Object, Object> cache, Object key, Object value) {
        return cache.put(ShaderPatchCache.store(key), value);
    }

    @Redirect(method = {TRANSFORM, COMPUTE}, remap = false,
            at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;", remap = false))
    private static Object bsp_compat$foundKey(Map<Object, Object> cache, Object key) {
        ShaderPatchCache.found();
        return cache.get(key);
    }
}
