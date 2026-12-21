package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.stations.OrbitRecords;
import com.google.gson.JsonElement;
import earth.terrarium.adastra.api.planets.Planet;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * End of Ad Astra's planet reload (priority 1100: after Bons Space Compat's filter at the same TAIL): Earth's orbit
 * points at Sol's star system, and without Cosmic Horizons this jar's star-system records go again (OrbitRecords).
 */
@Mixin(targets = "earth.terrarium.adastra.common.planets.AdAstraData", remap = false, priority = 1100)
public abstract class PlanetRecordsMixin {
    @Shadow
    @Final
    private static Map<ResourceKey<Level>, Planet> PLANETS;

    @Shadow
    @Final
    private static Map<ResourceKey<Level>, ResourceKey<Level>> DIMENSIONS_TO_PLANETS;

    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("TAIL"), remap = false)
    private void bsp_logistics$orbits(Map<ResourceLocation, JsonElement> object, ResourceManager manager, ProfilerFiller profiler,
                                           CallbackInfo ci) {
        OrbitRecords.apply(PLANETS, DIMENSIONS_TO_PLANETS);
    }
}
