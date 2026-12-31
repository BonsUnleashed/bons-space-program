package bons.spaceprogram.compat.mixin;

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

/**
 * Applies each fix only when the mods it touches are installed and run a version its hooks were checked against
 * (bons.spaceprogram.compat.Upstream, 2.1.0), and logs per patched class how many call sites are hooked.
 */
public final class Plugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String PREFIX = "bsp_compat$";
    private static final Map<String, List<String>> NEEDS = Map.ofEntries(
            Map.entry("CosmicDebugLogMixin", List.of("cosmos")),
            Map.entry("DepthFarScopeMixin", List.of("cosmos")),
            Map.entry("CosmicProjectorScanMixin", List.of("cosmos")),
            Map.entry("CosmicRayScanMixin", List.of("cosmos")),
            Map.entry("CosmicTransmissionScanMixin", List.of("cosmos")),
            Map.entry("WorldDimensionsMixin", List.of("ad_astra")),
            Map.entry("AdAstraPlanetsMixin", List.of("ad_astra")),
            Map.entry("CosmicAcidMixin", List.of("cosmos")),
            Map.entry("CosmicTravelCoordMixin", List.of("cosmos")),
            Map.entry("CosmicRocketDropMixin", List.of("cosmos")),
            Map.entry("CosmicRenderCopyMixin", List.of("cosmos")),
            Map.entry("DhSpaceWorldGenMixin", List.of("cosmos", "distanthorizons")),
            Map.entry("DhFarViewMixin", List.of("distanthorizons")),
            Map.entry("DhRealLandMixin", List.of("distanthorizons")),
            Map.entry("CosmicSpaceSizeMixin", List.of("cosmos")),
            Map.entry("CosmicEntitySaveMixin", List.of("cosmos")),
            Map.entry("AdAstraDryLandingMixin", List.of("ad_astra", "cosmos")),
            Map.entry("AdAstraLanderMixin", List.of("ad_astra")),
            Map.entry("AdAstraSulfurDrainMixin", List.of("ad_astra")),
            Map.entry("AdAstraMobDespawnMixin", List.of("ad_astra")),
            Map.entry("AdAstraDistributorRebuildMixin", List.of("ad_astra")),
            Map.entry("AdAstraDistributorOxygenMixin", List.of("ad_astra")),
            Map.entry("AdAstraGravityFastMixin", List.of("ad_astra")),
            Map.entry("AdAstraPlanetHandlerAccessor", List.of("ad_astra")),
            Map.entry("AdAstraSyncMixin", List.of("ad_astra")),
            Map.entry("AdAstraSolarMixin", List.of("ad_astra")),
            Map.entry("AdAstraClientDataMixin", List.of("ad_astra")),
            Map.entry("CosmicFlyerGravityMixin", List.of("cosmos")),
            Map.entry("CosmicGravityGateMixin", List.of("cosmos")),
            Map.entry("CosmicArrowGroundMixin", List.of("cosmos")),
            Map.entry("AbstractArrowGroundAccessor", List.of("cosmos")),
            Map.entry("CosmicTickproviderSyncMixin", List.of("cosmos")),
            Map.entry("CosmicTicktimerSyncMixin", List.of("cosmos")),
            Map.entry("ServerWeatherMixin", List.of("cosmos")),
            Map.entry("AdAstraGravityCoverageMixin", List.of("ad_astra")),
            Map.entry("CosmicWeatherRenderMixin", List.of("cosmos")),
            Map.entry("CosmicDeadWeatherMixin", List.of("cosmos")),
            Map.entry("CosmicWeatherEffectsMixin", List.of("cosmos")),
            Map.entry("PiglinSuitGoldMixin", List.of()),
            Map.entry("AdAstraLaunchPadTraderMixin", List.of("ad_astra")),
            Map.entry("AdAstraLaunchPadTurnMixin", List.of("ad_astra")),
            Map.entry("OculusPatchCacheMixin", List.of("oculus")),
            Map.entry("OculusSpaceSizeMixin", List.of("cosmos", "oculus")),
            Map.entry("DhGasHideMixin", List.of("cosmos", "distanthorizons")),
            Map.entry("DhLateLandMixin", List.of("distanthorizons")),
            Map.entry("DustFogMixin", List.of("cosmos")),
            Map.entry("SpaceMusicMixin", List.of("cosmos")),
            Map.entry("GoneDimensionsMixin", List.of()),
            Map.entry("OldChunkMixin", List.of()),
            Map.entry("SavedStateMixin", List.of()),
            Map.entry("PackOrderMixin", List.of("ad_astra")),
            Map.entry("VioletBoltMixin", List.of("cosmos")));
    /** 2.21.0: hooks that are only there while this mod is not. */
    private static final Map<String, String> ONLY_WITHOUT = Map.of("GoneDimensionsMixin", "ad_astra");
    private static final Map<String, List<String>> HANDLERS = Map.ofEntries(
            Map.entry("CosmicDebugLogMixin", List.of("quiet")),
            Map.entry("DepthFarScopeMixin", List.of("far")),
            Map.entry("CosmicProjectorScanMixin", List.of("gate")),
            Map.entry("CosmicRayScanMixin", List.of("gate")),
            Map.entry("CosmicTransmissionScanMixin", List.of("gate")),
            Map.entry("WorldDimensionsMixin", List.of("drop", "known")),
            Map.entry("AdAstraPlanetsMixin", List.of("planets")),
            Map.entry("CosmicAcidMixin", List.of("venusOnly")),
            Map.entry("CosmicTravelCoordMixin", List.of("guard")),
            Map.entry("CosmicRocketDropMixin", List.of("drop")),
            Map.entry("CosmicRenderCopyMixin", List.of("list", "compound")),
            Map.entry("DhSpaceWorldGenMixin", List.of("space")),
            Map.entry("DhFarViewMixin", List.of("opened", "closed")),
            Map.entry("DhRealLandMixin", List.of("keepReal")),
            Map.entry("CosmicSpaceSizeMixin", List.of("spread", "projector")),
            Map.entry("CosmicEntitySaveMixin", List.of("noSave")),
            Map.entry("AdAstraDryLandingMixin", List.of("dry")),
            Map.entry("AdAstraLanderMixin", List.of("brake", "soft", "wreck")),
            Map.entry("AdAstraSulfurDrainMixin", List.of("target", "drain")),
            Map.entry("AdAstraMobDespawnMixin", List.of("despawn")),
            Map.entry("AdAstraDistributorRebuildMixin", List.of("rebuild")),
            Map.entry("AdAstraDistributorOxygenMixin", List.of("backlog", "wholeMb", "noDivide")),
            Map.entry("AdAstraGravityFastMixin", List.of("fast")),
            Map.entry("AdAstraSyncMixin", List.of("sync")),
            Map.entry("AdAstraSolarMixin", List.of("solar")),
            Map.entry("AdAstraClientDataMixin", List.of("seed")),
            Map.entry("CosmicFlyerGravityMixin", List.of("spareFlyers")),
            Map.entry("CosmicGravityGateMixin", List.of("gate")),
            Map.entry("CosmicArrowGroundMixin", List.of("inGroundFlag")),
            Map.entry("CosmicTickproviderSyncMixin", List.of("skipIdleSync")),
            Map.entry("CosmicTicktimerSyncMixin", List.of("skipIdleSync")),
            Map.entry("ServerWeatherMixin", List.of("planetWeather", "weatherCommand", "sleepEndsStorm")),
            Map.entry("AdAstraGravityCoverageMixin", List.of("coverOne", "coverMany", "removeStart", "removeEnd")),
            Map.entry("CosmicWeatherRenderMixin", List.of("draw")),
            Map.entry("CosmicDeadWeatherMixin", List.of("skipDeadScan")),
            Map.entry("CosmicWeatherEffectsMixin", List.of("effects")),
            Map.entry("PiglinSuitGoldMixin", List.of("suitIsGold")),
            Map.entry("AdAstraLaunchPadTraderMixin", List.of("player", "padRoll", "padAnchor")),
            Map.entry("AdAstraLaunchPadTurnMixin", List.of("turned")),
            Map.entry("OculusPatchCacheMixin", List.of("storeKey", "foundKey")),
            Map.entry("OculusSpaceSizeMixin", List.of("spaceSize")),
            Map.entry("DhGasHideMixin", List.of("hide")),
            Map.entry("DhLateLandMixin", List.of("passOn", "lookUp")),
            Map.entry("DustFogMixin", List.of("dustFog")),
            Map.entry("SpaceMusicMixin", List.of("spaceMusic")),
            Map.entry("GoneDimensionsMixin", List.of("gone")),
            Map.entry("OldChunkMixin", List.of("old")),
            Map.entry("SavedStateMixin", List.of("known")),
            Map.entry("PackOrderMixin", List.of("under")),
            Map.entry("VioletBoltMixin", List.of("violetRed", "violetGreen", "violetBlue")));
    /** Accessor mixins: no call sites to count, so their generated methods (name suffixes) are checked instead. */
    private static final Map<String, List<String>> ACCESSORS = Map.of(
            "AdAstraPlanetHandlerAccessor", List.of("planetData"),
            "AbstractArrowGroundAccessor", List.of("inGround"));
    private static final Map<String, String> WHAT = Map.ofEntries(
            Map.entry("CosmicDebugLogMixin", "Cosmic Horizons' titanium-sword debug line silenced"),
            Map.entry("DepthFarScopeMixin", "Cosmic Horizons' infinite far plane kept to its own dimensions"),
            Map.entry("CosmicProjectorScanMixin", "Cosmic Horizons' projector renderer scans the world only while a projector table is loaded"),
            Map.entry("CosmicRayScanMixin", "Cosmic Horizons' detonator ray renderer scans the world only while a lit detonator target is loaded"),
            Map.entry("CosmicTransmissionScanMixin", "Cosmic Horizons' power-line spark renderer scans the world only while a transmission block is loaded"),
            Map.entry("WorldDimensionsMixin", "dimensions of removed_dimension_namespaces are not loaded; the loaded list is kept for the planet records"),
            Map.entry("AdAstraPlanetsMixin", "Ad Astra planet records of missing dimensions dropped (its rockets fly to Cosmic Horizons' planets while ad_astra_rockets_to_cosmic_planets is on)"),
            Map.entry("CosmicAcidMixin", "Cosmic Horizons' acid eats blocks only on Venus"),
            Map.entry("CosmicTravelCoordMixin", "Cosmic Horizons' coordinate warp refuses empty coordinates (no warp to 0,0,0 on servers)"),
            Map.entry("CosmicRocketDropMixin", "a dying Cosmic Horizons rocket drops its rocket item"),
            Map.entry("CosmicRenderCopyMixin", "Cosmic Horizons' planet renderer reads its planet data without copying it every frame"),
            Map.entry("DhSpaceWorldGenMixin", "no Distant Horizons distant generation in dh_no_distant_generation_in (no slab under players in space)"),
            Map.entry("DhFarViewMixin", "Distant Horizons shows wonders nobody has visited yet (wonder_far_view_space, wonder_far_view_planets)"),
            Map.entry("DhRealLandMixin", "the land Distant Horizons makes itself no longer replaces what it stored of real chunks (parts of a wonder turned to bare ground from afar)"),
            Map.entry("CosmicSpaceSizeMixin", "the star systems' bodies stand as far apart as this world's space size says"),
            Map.entry("CosmicEntitySaveMixin", "Cosmic Horizons' item/minecart/TNT gravity hook no longer saves the whole entity every tick"),
            Map.entry("AdAstraDryLandingMixin", "Ad Astra landers come down on dry ground on Cosmic Horizons' planets (no acid, lava, water or powder-snow seas)"),
            Map.entry("AdAstraLanderMixin", "Ad Astra landers brake by themselves near the ground, and a crash leaves the rocket and cargo in a chest"),
            Map.entry("AdAstraSulfurDrainMixin", "Ad Astra's sulfur creeper drains suit oxygen by the distance to its blast, none through walls"),
            Map.entry("AdAstraMobDespawnMixin", "Ad Astra's moglers, zombified moglers, pygros and pygro brutes despawn unless persistent or placed by a structure"),
            Map.entry("AdAstraDistributorRebuildMixin", "a running Ad Astra oxygen distributor rebuilds its bubble on its first tick after a load or a ship jump"),
            Map.entry("AdAstraDistributorOxygenMixin", "Ad Astra's oxygen distributor uses the oxygen its screen shows (max(1, blocks / 1500) mB per tick)"),
            Map.entry("AdAstraGravityFastMixin", "Ad Astra's entity gravity skips the per-block lookup where a level has no per-block entries"),
            Map.entry("AdAstraPlanetHandlerAccessor", "read access to Ad Astra's per-block planet data (fast paths)"),
            Map.entry("AdAstraSyncMixin", "Ad Astra's planet-data packet goes out only when it changed (same checks, same moments)"),
            Map.entry("AdAstraSolarMixin", "Ad Astra solar power follows solar_power_overrides (Cosmic Horizons' star systems: 32)"),
            Map.entry("AdAstraClientDataMixin", "Ad Astra's client planet data reads 1 g, not 9.807 g, before its first packet"),
            Map.entry("CosmicFlyerGravityMixin", "Cosmic Horizons' living-entity gravity runs only in its gravity dimensions and leaves flying mobs alone there (no endless rise on low-gravity planets); it steps aside inside Ad Astra gravity normalizer bubbles and for Giselle's gravity gear (the setting is absolute)"),
            Map.entry("CosmicGravityGateMixin", "Cosmic Horizons' item/minecart/TNT/arrow/boat/projectile gravity runs only in its gravity dimensions; it steps aside inside Ad Astra gravity normalizer bubbles"),
            Map.entry("CosmicArrowGroundMixin", "Cosmic Horizons' arrow gravity reads the arrow's inGround flag instead of saving the arrow every tick"),
            Map.entry("AbstractArrowGroundAccessor", "read access to AbstractArrow.inGround (arrow gravity)"),
            Map.entry("CosmicTickproviderSyncMixin", "Cosmic Horizons' planet-menu tick counter resends the player's variables only when it changes"),
            Map.entry("CosmicTicktimerSyncMixin", "Cosmic Horizons' planet-menu timer resends the player's variables only when it changes"),
            Map.entry("ServerWeatherMixin", "Cosmic Horizons' worlds have their own weather (planet_weather_cycles; no shared overworld rain), /weather in such a world sets its storm"),
            Map.entry("AdAstraGravityCoverageMixin", "Ad Astra gravity normalizer coverage is recorded for absolute bubbles (T3) and ship bubbles (T4)"),
            Map.entry("CosmicWeatherRenderMixin", "Cosmic Horizons' rain and snow are drawn in one batch per texture instead of one draw call per column"),
            Map.entry("CosmicDeadWeatherMixin", "Cosmic Horizons' textured-weather scan, which could never draw, no longer runs every frame (storms are drawn from its weather_data)"),
            Map.entry("CosmicWeatherEffectsMixin", "Cosmic Horizons' weather-effects scan, which could never play in worlds with weather_data, is skipped there (their sounds play from Bons Space Compat)"),
            Map.entry("PiglinSuitGoldMixin", "armor in #bons_space_program:piglin_neutral_armor (the netherite space suit) counts as gold for piglins and pygros"),
            Map.entry("AdAstraLaunchPadTraderMixin", "Ad Astra's Lunarian wandering trader comes to a launch pad within 48 blocks of the chosen player (no extra 1-in-10 roll there)"),
            Map.entry("AdAstraLaunchPadTurnMixin", "Ad Astra's launch pads turn with the building they stand in (breaking a turned one left unseen parts of it behind)"),
            Map.entry("OculusPatchCacheMixin", "Oculus' shader patch cache finds the programs it patched before (its entries were stored under a key the patch had just changed, so every world change patched the whole shader pack again)"),
            Map.entry("OculusSpaceSizeMixin", "shader packs can ask how far apart this world's planets stand (uniform float bonsSpaceSize)"),
            Map.entry("DhGasHideMixin", "Distant Horizons leaves dh_lod_hidden_blocks (the gas giants' gas, cloud and core blocks) out of its far terrain instead of drawing them as walls and towers"),
            Map.entry("DhLateLandMixin", "Distant Horizons asks for all the far land around the player (it looked for missing land once per whole circle and left square holes)"),
            Map.entry("DustFogMixin", "a Mars dust storm's fog is put back after Distant Horizons' fog hook (with its vanilla fog off it moved the storm's fog away)"),
            Map.entry("SpaceMusicMixin", "music in space and on the worlds without air (client config space_music)"),
            Map.entry("GoneDimensionsMixin", "a world made with Ad Astra opens without it (Ad Astra's own worlds are left out of it)"),
            Map.entry("OldChunkMixin", "doors, pads, flags and machines keep their place in a world that Ad Astra is taken out of or added to"),
            Map.entry("SavedStateMixin", "blocks aboard contraptions, in templates and in the hands of endermen do not turn to air when Ad Astra is taken out or added"),
            Map.entry("PackOrderMixin", "Ad Astra's data goes in under this mod's when it comes to a world that was played without it, as in a new world"),
            Map.entry("VioletBoltMixin", "lightning bolts on Venus are drawn violet (venus_violet_lightning); elsewhere in Minecraft's colour"));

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
                LOG.info("Bons Space Program [compat]: {} not needed ({} not installed)", mixin, id);
                return false;
            }
        }
        String without = ONLY_WITHOUT.get(mixin);
        if (without != null && mods != null && mods.getModFileById(without) != null) {
            return false;
        }
        return bons.spaceprogram.compat.Upstream.allow("compat", mixin, targetClassName);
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
        List<String> accessors = ACCESSORS.get(mixin);
        if (handlers == null && accessors == null) {
            return;
        }
        StringBuilder found = new StringBuilder();
        boolean ok = true;
        for (String h : handlers == null ? List.<String>of() : handlers) {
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
        for (String a : accessors == null ? List.<String>of() : accessors) {
            int methods = 0;
            for (MethodNode method : targetClass.methods) {
                if (method.name.endsWith(PREFIX + a)) {
                    methods++;
                }
            }
            ok &= methods > 0;
            found.append(found.length() == 0 ? "" : ", ").append(a).append(" accessor ").append(methods);
        }
        bons.spaceprogram.compat.Upstream.applied(mixin, targetClassName, ok);
        if (ok) {
            LOG.info("Bons Space Program [compat]: {} ({}: {})", WHAT.get(mixin), targetClassName, found);
        } else {
            LOG.warn("Bons Space Program [compat]: hooks missing in {} ({}); Ad Astra or Cosmic Horizons changed? That fix is off",
                    targetClassName, found);
        }
    }
}
