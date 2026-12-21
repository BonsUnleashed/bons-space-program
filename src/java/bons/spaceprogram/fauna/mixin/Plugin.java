package bons.spaceprogram.fauna.mixin;

import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Born in Chaos, Monster Expansion and Brainrot Protocol are optional for Bons Space Program: the Born in Chaos hooks
 * (Bic*) apply only when Born in Chaos is installed (mods.toml pins it to 1.7.5 when present, so a changed version stops
 * the game instead of silently leaving its Earth spawns on), the cosmic cod hooks only with Alex's Mobs.
 */
public final class Plugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");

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
        if (mixin.startsWith("Bic") && !installed("born_in_chaos_v1", mixin)) {
            return false;
        }
        if (mixin.startsWith("CosmicCod") && !installed("alexsmobs", mixin)) {
            return false;
        }
        // 2.1.0 (UPSTREAM): only into the Born in Chaos / Alex's Mobs versions these hooks were checked against
        return bons.spaceprogram.compat.Upstream.allow("fauna", mixin, targetClassName);
    }

    private static boolean installed(String modId, String mixin) {
        LoadingModList mods = LoadingModList.get();
        if (mods != null && mods.getModFileById(modId) != null) {
            return true;
        }
        LOG.info("Bons Space Program [fauna]: {} not needed ({} not installed)", mixin, modId);
        return false;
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
        // the hook counts are checked at load complete (BonsPlanetFauna.onLoadComplete); here only "woven in"
        bons.spaceprogram.compat.Upstream.applied(mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1), targetClassName, true);
    }
}
