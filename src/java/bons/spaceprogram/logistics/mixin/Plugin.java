package bons.spaceprogram.logistics.mixin;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Applies each hook only when the mods it touches are installed, and logs per patched class how many call sites are hooked. */
public final class Plugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String PREFIX = "bsp_logistics$";
    private static final Map<String, List<String>> NEEDS = Map.ofEntries(
            Map.entry("StationConstructMixin", List.of("ad_astra", "cosmos")),
            Map.entry("PlanetRecordsMixin", List.of("ad_astra")),
            Map.entry("PlanetApiStarSystemMixin", List.of("ad_astra", "cosmos")),
            Map.entry("PlanetOrbitPlanetMixin", List.of("ad_astra", "cosmos")),
            Map.entry("PlanetsMenuStationMixin", List.of("ad_astra", "cosmos")),
            Map.entry("CrewLandingMixin", List.of("ad_astra", "cosmos")),
            Map.entry("CrewDockingMixin", List.of("ad_astra", "cosmos")),
            Map.entry("CrewMenuListMixin", List.of("ad_astra", "cosmos")),
            Map.entry("CrewMenuTierMixin", List.of("ad_astra", "cosmos")),
            Map.entry("PlanetsScreenCrewMixin", List.of("ad_astra", "cosmos")),
            Map.entry("StationLandingHeightMixin", List.of("ad_astra", "cosmos")),
            Map.entry("RocketCargoMixin", List.of("ad_astra")),
            Map.entry("LanderCargoMixin", List.of("ad_astra")),
            Map.entry("CosmicWarpMixin", List.of("cosmos")),
            Map.entry("PlanetsScreenStationButtonMixin", List.of("ad_astra")));
    private static final Map<String, List<String>> HANDLERS = Map.ofEntries(
            Map.entry("StationConstructMixin", List.of("construct")),
            Map.entry("PlanetRecordsMixin", List.of("orbits")),
            Map.entry("PlanetApiStarSystemMixin", List.of("notPlanet", "notExtraterrestrial", "noMuffler")),
            Map.entry("PlanetOrbitPlanetMixin", List.of("noFallOut")),
            Map.entry("PlanetsMenuStationMixin", List.of("ringStations")),
            Map.entry("CrewLandingMixin", List.of("crewLanding")),
            Map.entry("CrewDockingMixin", List.of("crewDocking")),
            Map.entry("CrewMenuListMixin", List.of("crewPlanets", "crewStations")),
            Map.entry("CrewMenuTierMixin", List.of("crewTier")),
            Map.entry("PlanetsScreenCrewMixin", List.of("onlySystem")),
            Map.entry("StationLandingHeightMixin", List.of("lowDrop")),
            Map.entry("RocketCargoMixin", List.of("deliver", "launch")),
            Map.entry("LanderCargoMixin", List.of("cargo", "noCrash")),
            Map.entry("CosmicWarpMixin", List.of("warp")),
            Map.entry("PlanetsScreenStationButtonMixin", List.of("initButton", "renderButton")),
            Map.entry("SurfaceBiomesMixin", List.of("enter", "leave")),
            Map.entry("WonderGroundMixin", List.of("stepAside")));
    private static final Map<String, String> WHAT = Map.ofEntries(
            Map.entry("StationConstructMixin", "Ad Astra space stations in Cosmic Horizons' star systems are built on a ring around the chosen planet"),
            Map.entry("PlanetRecordsMixin", "Earth's Ad Astra orbit points at Sol's star system (orbit_rewrites)"),
            Map.entry("PlanetApiStarSystemMixin", "star systems with station records stay no Ad Astra planet (no trader spawner, mob rule, night skip; no muffler on clients)"),
            Map.entry("PlanetOrbitPlanetMixin", "nothing falls out of a Cosmic Horizons star system onto an Ad Astra planet"),
            Map.entry("PlanetsMenuStationMixin", "the station button ignores the launch-world chunk test in star systems"),
            Map.entry("CrewLandingMixin", "Ad Astra rockets with crew land only on the world they left and its moon or planet (ad_astra_crews_to_other_planets)"),
            Map.entry("CrewDockingMixin", "Ad Astra rockets with crew land only on stations of the world they left and its moon or planet"),
            Map.entry("CrewMenuListMixin", "the planet menu lists only what a rocket with crew can reach"),
            Map.entry("CrewMenuTierMixin", "the planet menu always offers the way back down, whatever the rocket's tier"),
            Map.entry("PlanetsScreenCrewMixin", "the planet menu opens the one star system it has to show"),
            Map.entry("StationLandingHeightMixin", "landers sent to a station start 14 blocks above it"),
            Map.entry("RocketCargoMixin", "unmanned Ad Astra rockets deliver their cargo by lander; launch trigger"),
            Map.entry("LanderCargoMixin", "cargo landers brake by themselves, never explode and unload on the ground"),
            Map.entry("CosmicWarpMixin", "Cosmic Horizons warp presses count for the Space Program tab"),
            Map.entry("PlanetsScreenStationButtonMixin", "the planet menu hides the station button where no station can be built"),
            Map.entry("SurfaceBiomesMixin", "surface condition column_biome reads the chunk's noise biomes through the surface pass's own biome manager"),
            Map.entry("WonderGroundMixin", "other structures keep off the ground where a wonder stands"));

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String mixin = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        LoadingModList mods = LoadingModList.get();
        for (String id : NEEDS.getOrDefault(mixin, List.of())) {
            if (mods == null || mods.getModFileById(id) == null) {
                LOG.info("Bons Space Program [logistics]: {} not needed ({} not installed)", mixin, id);
                return false;
            }
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        String mixin = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        List<String> handlers = HANDLERS.get(mixin);
        if (handlers == null) {
            return;
        }
        StringBuilder found = new StringBuilder();
        boolean ok = true;
        for (String h : handlers) {
            int calls = 0;
            for (MethodNode method : targetClass.methods) {
                for (AbstractInsnNode insn : method.instructions) {
                    if (insn instanceof MethodInsnNode call && call.owner.equals(targetClass.name) && call.name.endsWith(PREFIX + h)) {
                        calls++;
                    }
                }
            }
            ok &= calls > 0;
            found.append(found.length() == 0 ? "" : ", ").append(h).append(' ').append(calls);
        }
        if (ok) {
            LOG.info("Bons Space Program [logistics]: {} ({}: {})", WHAT.get(mixin), targetClassName, found);
        } else {
            LOG.warn("Bons Space Program [logistics]: hooks missing in {} ({}); Ad Astra or Cosmic Horizons changed? That part is off", targetClassName, found);
        }
    }
}
