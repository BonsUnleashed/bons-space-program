package bons.spaceprogram.lifesupport.mixin;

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

/** Applies each part only when the mods it touches are installed; logs per patched class how many call sites are hooked. */
public final class Plugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String PREFIX = "bsp_life$";
    private static final Map<String, List<String>> NEEDS = Map.of(
            "OxygenAtmosphereMixin", List.of("ad_astra"),
            "TemperatureAtmosphereMixin", List.of("ad_astra"),
            "SuitOxygenMixin", List.of("ad_astra", "cosmos"),
            "ShipBubbleMixin", List.of("ad_astra", "valkyrienskies"),
            "ShipAirContextMixin", List.of("ad_astra", "valkyrienskies"),
            "ShipWarmthContextMixin", List.of("ad_astra", "valkyrienskies"),
            "CosmicSuitThrustMixin", List.of("ad_astra", "cosmos"),
            "PlanetUndergroundMixin", List.of("ad_astra"),
            "DistributorGardenMixin", List.of("ad_astra"),
            "BubbleCellsAccessor", List.of("ad_astra"));
    /** 2.4.0: accessor mixins and the members each must have added to its targets (checked in postApply). */
    private static final Map<String, List<String>> ACCESSORS = Map.of(
            "BubbleCellsAccessor", List.of("cells"));
    private static final Map<String, List<String>> HANDLERS = Map.of(
            "OxygenAtmosphereMixin", List.of("air"),
            "TemperatureAtmosphereMixin", List.of("temperature"),
            "SuitOxygenMixin", List.of("cosmicSuit"),
            "ShipBubbleMixin", List.of("shipAir", "shipWarmth"),
            "ShipAirContextMixin", List.of("entityAir", "entityAirDone"),
            "ShipWarmthContextMixin", List.of("entityWarmth", "entityWarmthDone", "entityTemperature", "entityTemperatureDone"),
            "CosmicSuitThrustMixin", List.of("adAstraSuits"),
            "DistributorGardenMixin", List.of("plants"),
            "PlanetUndergroundMixin", List.of("depthWarmth", "breathableBiome", "wonderAir", "wonderWarmth"));
    /** Handlers that must be the first hook in their method (another mod cancels the same method at HEAD). */
    private static final Set<String> FIRST = Set.of("adAstraSuits");
    private static final Map<String, String> WHAT = Map.of(
            "OxygenAtmosphereMixin", "Ad Astra's oxygen follows the atmosphere table",
            "TemperatureAtmosphereMixin", "Ad Astra's temperature follows the atmosphere table",
            "SuitOxygenMixin", "Cosmic Horizons' suit chestplates supply oxygen from their tanks",
            "ShipBubbleMixin", "oxygen distributor bubbles reach the people on Valkyrien Skies ships",
            "ShipAirContextMixin", "ship bubbles are looked up for entities' air only",
            "ShipWarmthContextMixin", "ship bubbles are looked up for entities' temperature only",
            "CosmicSuitThrustMixin", "Ad Astra's space suits fly in Cosmic Horizons' space",
            "PlanetUndergroundMixin", "Mars underground: temperature follows depth, Aeronos cathedral caves are breathable; so are the rooms of the wonders",
            "DistributorGardenMixin", "plants and algae in a cabin give back oxygen that its distributor uses (garden_deck)",
            "BubbleCellsAccessor", "a jumping ship's cabin air goes with it (distributor and normalizer bubble lists)");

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
                LOG.info("Bons Space Program [life support]: {} not needed ({} not installed)", mixin, id);
                return false;
            }
        }
        // 2.1.0 (UPSTREAM): only into the Ad Astra / Cosmic Horizons versions these hooks were checked against
        return bons.spaceprogram.compat.Upstream.allow("life support", mixin, targetClassName);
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
        List<String> members = ACCESSORS.get(mixin);
        if (members != null) {
            boolean ok = true;
            for (String m : members) {
                ok &= targetClass.methods.stream().anyMatch(method -> method.name.equals(PREFIX + m));
            }
            bons.spaceprogram.compat.Upstream.applied(mixin, targetClassName, ok);
            if (ok) {
                LOG.info("Bons Space Program [life support]: {} ({}: {})", WHAT.get(mixin), targetClassName, String.join(", ", members));
            } else {
                LOG.warn("Bons Space Program [life support]: accessor {} missing in {}; Ad Astra changed? That part is off", members,
                        targetClassName);
            }
            return;
        }
        List<String> handlers = HANDLERS.get(mixin);
        if (handlers == null) {
            return;
        }
        StringBuilder found = new StringBuilder();
        boolean ok = true;
        String late = null;
        for (String h : handlers) {
            int calls = 0;
            String before = null;
            for (MethodNode method : targetClass.methods) {
                String earlier = null;
                for (AbstractInsnNode insn : method.instructions) {
                    if (!(insn instanceof MethodInsnNode call) || !call.owner.equals(targetClass.name)) {
                        continue;
                    }
                    if (call.name.endsWith(PREFIX + h)) {
                        calls++;
                        if (earlier != null && before == null) {
                            before = earlier;
                        }
                    } else if (earlier == null && call.name.startsWith("handler$")) {
                        earlier = call.name;
                    }
                }
            }
            ok &= calls > 0;
            found.append(found.length() == 0 ? "" : ", ").append(h).append(' ').append(calls);
            if (FIRST.contains(h) && before != null) {
                late = h + " runs after " + before;
            }
        }
        bons.spaceprogram.compat.Upstream.applied(mixin, targetClassName, ok);
        if (ok && late != null) {
            LOG.warn("Bons Space Program [life support]: another mod's hook runs first in {} ({}); \"{}\" may not happen", targetClassName, late,
                    WHAT.get(mixin));
        } else if (ok) {
            LOG.info("Bons Space Program [life support]: {} ({}: {})", WHAT.get(mixin), targetClassName, found);
        } else {
            LOG.warn("Bons Space Program [life support]: hooks missing in {} ({}); Ad Astra, Cosmic Horizons or Valkyrien Skies changed? That part is off",
                    targetClassName, found);
        }
    }
}
