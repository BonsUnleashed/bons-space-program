package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Distant Horizons' distant generator builds LODs beyond the loaded area with a rough surface estimate first. For a
 * flat world it guesses a solid surface, so in Cosmic Horizons' four star systems (empty flat worlds) it drew a huge
 * slab under every player in space (look tests 2026-10-11: gone with DH rendering off, unchanged with DH clouds off or
 * the floor layer removed). No distant generation in those dimensions: nothing to see there, and no CPU or disk spent
 * generating thousands of empty chunks around every flight. LODs of what players build in space still come from the
 * chunks that load. Covers the dedicated server (DhServerLevel calls this method through super) and singleplayer.
 */
@Mixin(targets = "com.seibel.distanthorizons.core.level.AbstractDhServerLevel", remap = false)
public abstract class DhSpaceWorldGenMixin {
    private static final Logger bsp_compat$LOG = LogManager.getLogger("Bons Space Program");
    private static final Map<Object, Boolean> bsp_compat$known = Collections.synchronizedMap(new WeakHashMap<>());

    @Inject(method = "shouldDoWorldGen()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$space(CallbackInfoReturnable<Boolean> cir) {
        Boolean skip = bsp_compat$known.get(this);
        if (skip == null) {
            skip = bsp_compat$isSkipped(this);
            bsp_compat$known.put(this, skip);
        }
        if (skip) {
            cir.setReturnValue(false);
        }
    }

    private static boolean bsp_compat$isSkipped(Object dhLevel) {
        try {
            Object wrapper = dhLevel.getClass().getMethod("getLevelWrapper").invoke(dhLevel);
            String dimension = (String) wrapper.getClass().getMethod("getDimensionName").invoke(wrapper);
            boolean skip = CompatConfig.dhNoDistantGeneration().contains(dimension);
            if (skip) {
                bsp_compat$LOG.info("Bons Space Program [compat]: no Distant Horizons distant generation in {} (empty flat world)", dimension);
            }
            return skip;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
