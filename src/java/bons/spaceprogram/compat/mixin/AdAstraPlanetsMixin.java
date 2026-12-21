package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.compat.KnownDimensions;
import com.google.gson.JsonElement;
import earth.terrarium.adastra.api.planets.Planet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ad Astra keeps one planet record per planet dimension (data/(any namespace)/planets/*.json). Its rocket menu builds its
 * list by calling getLevel() for every record and crashes the server on a missing level (PlanetsMenuProvider ->
 * SpaceStationHandler.read(null)), so records go when their dimension does: the removed namespaces
 * (WorldDimensionsMixin), any dimension the loaded world does not have (the list baked just before this reload), and
 * this jar's Cosmic Horizons records while ad_astra_rockets_to_cosmic_planets is off (then Earth is the only
 * destination, as before 2026-10-12). Ad Astra syncs this map to clients, so they see the same list.
 *
 * <p>2.1.0 (COMPAT-07): with the routes off, a Cosmic Horizons star-system record (a "space" record: no orbit of its own)
 * stays while its solar system keeps a planet record, so Sol space stays Earth's orbit (logistics' OrbitRecords points
 * Earth there right after this, at priority 1100) and space stations keep working. The other star systems go with
 * their planets, so the menu shows no empty system.
 */
@Mixin(targets = "earth.terrarium.adastra.common.planets.AdAstraData", remap = false)
public abstract class AdAstraPlanetsMixin {
    private static final Logger BONS_LOG = LogManager.getLogger("Bons Space Program");

    @Shadow
    @Final
    private static Map<ResourceKey<Level>, Planet> PLANETS;

    @Shadow
    @Final
    private static Map<ResourceKey<Level>, ResourceKey<Level>> DIMENSIONS_TO_PLANETS;

    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("TAIL"), remap = false)
    private void bsp_compat$planets(Map<ResourceLocation, JsonElement> object, ResourceManager manager, ProfilerFiller profiler,
                                           CallbackInfo ci) {
        Set<String> drop = CompatConfig.removedDimensionNamespaces();
        Set<ResourceLocation> known = KnownDimensions.get();
        boolean routes = CompatConfig.rocketRoutes();
        Predicate<ResourceKey<Level>> missing = key -> {
            ResourceLocation id = key.m_135782_();
            return drop.contains(id.m_135827_()) || (known != null && !known.contains(id));
        };
        // the solar systems that keep a planet once the Cosmic Horizons planets are gone (routes off): Earth's, normally
        Set<ResourceLocation> keptSystems = new HashSet<>();
        if (!routes) {
            for (Map.Entry<ResourceKey<Level>, Planet> e : PLANETS.entrySet()) {
                if (!missing.test(e.getKey()) && !cosmic(e.getKey()) && e.getValue() != null && !e.getValue().isSpace()) {
                    keptSystems.add(e.getValue().solarSystem());
                }
            }
        }
        Predicate<ResourceKey<Level>> gone = key -> {
            if (missing.test(key)) {
                return true;
            }
            if (routes || !cosmic(key)) {
                return false;
            }
            Planet p = PLANETS.get(key);
            return p == null || !p.isSpace() || !keptSystems.contains(p.solarSystem());
        };
        int before = PLANETS.size();
        PLANETS.keySet().removeIf(gone);
        DIMENSIONS_TO_PLANETS.entrySet().removeIf(e -> gone.test(e.getKey()) || !PLANETS.containsKey(e.getValue()));
        if (before != PLANETS.size()) {
            BONS_LOG.info("Bons Space Program [compat]: Ad Astra planet records {} -> {} (kept: {})", before, PLANETS.size(), PLANETS.keySet());
        }
    }

    private static boolean cosmic(ResourceKey<Level> key) {
        return "cosmos".equals(key.m_135782_().m_135827_());
    }
}
