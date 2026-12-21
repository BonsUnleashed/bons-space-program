package bons.spaceprogram.compat.mixin;

import earth.terrarium.adastra.api.systems.PlanetData;
import java.util.Map;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Access to Ad Astra's per-position store of a level: AdAstraFastPaths only asks whether it is empty; since 2.4.0 the life
 * support part's CabinAir also removes a jumping ship's cells from it (and from stale leftovers in the world it jumps to).
 */
@Mixin(targets = "earth.terrarium.adastra.common.handlers.PlanetHandler", remap = false)
public interface AdAstraPlanetHandlerAccessor {
    @Accessor(value = "planetData", remap = false)
    Map<BlockPos, PlanetData> bsp_compat$planetData();
}
