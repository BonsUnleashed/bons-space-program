package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.lang.reflect.Field;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.7 (space sweep 5, the owner 2026-10-30: "make the transitions between worlds smoother"): Oculus 1.8.0 keeps the shader
 * programs it has patched in a cache (TransformPatcher, glsl-transformer's LRUCache of 400) keyed by the program's sources
 * and its patch parameters, and never finds anything in it: the parameters' shader type is part of their equals/hashCode,
 * the patch sets it stage by stage and leaves it at the last stage, and the entry is stored after that, while every later
 * look-up comes with a fresh parameters object (type null). So every world change patched every program of the shader
 * pack again: 70-77 % of a warm world change's 3-4.5 s on the render thread (JFR of the installed client, sweep 5 E6;
 * the graphics driver took about 1 %). OculusPatchCacheMixin clears the type before the entry is stored, and counts the
 * programs found and patched; one line per world change says how many.
 *
 * <p>Oculus' classes are reached by reflection (no compile dependency); a failure switches the fix off for the session
 * with one warning, and Oculus caches as before. [compat] oculus_shader_patch_cache = false is Oculus as it is.
 */
public final class ShaderPatchCache {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static Field keyParameters;
    private static Field parametersType;
    private static boolean broken;
    private static int found;
    private static int patched;

    private ShaderPatchCache() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(ShaderPatchCache::tick);
    }

    /** OculusPatchCacheMixin: a program found in the cache. */
    public static void found() {
        found++;
    }

    /** OculusPatchCacheMixin: a patched program goes into the cache under {@code key} (a TransformPatcher$CacheKey). */
    public static Object store(Object key) {
        patched++;
        if (broken || !CompatConfig.oculusShaderPatchCache()) {
            return key;
        }
        try {
            if (keyParameters == null) {
                Field f = key.getClass().getDeclaredField("parameters");
                f.setAccessible(true);
                keyParameters = f;
            }
            Object parameters = keyParameters.get(key);
            if (parameters != null) {
                if (parametersType == null) {
                    parametersType = parameters.getClass().getField("type");
                }
                parametersType.set(parameters, null);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            LOG.warn("Bons Space Program [compat]: Oculus' shader patch cache cannot be keyed ({}); it stays as Oculus has it", e.toString());
        }
        return key;
    }

    /** Client tick: once a world's shaders are built (the render thread is free again), one line about it. */
    private static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || found + patched == 0) {
            return;
        }
        LOG.info("Bons Space Program [compat]: Oculus built {} shader programs: {} from its cache, {} patched{}", found + patched, found,
                patched, broken || !CompatConfig.oculusShaderPatchCache() ? " (patch cache fix off)" : "");
        found = 0;
        patched = 0;
    }
}
