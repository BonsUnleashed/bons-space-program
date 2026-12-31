package bons.spaceprogram.havens.mixin;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
 * 2.6.12 (space sweep 6 L3-07): the havens' hooks warn instead of stopping the game. 2.6.0-2.6.11 shipped this config as
 * required with defaultRequire 1 and no plugin (every other module of the mod warns): Ad Astra 1.15.21 renaming
 * OxygenDistributorBlockEntity.updateSlots, or another mod's hook colliding with one of ours, stopped both sides at load.
 * Now the config is optional with require 0, the Ad Astra hook goes in only for the Ad Astra versions it was checked
 * against (compat Upstream), and this logs per hooked class how many call sites each handler got; a WARN names a hook
 * that found nothing (that part of the havens is off). MixinExtras weaves the place wrapper (HavenPieceMixin) after
 * postApply, so a class whose count is short there is counted again at server start ({@link #verifyLate}).
 */
public final class Plugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");

    record Hook(List<String> handlers, String what) {
    }

    private static final Map<String, Hook> HOOKS = Map.of(
            "SteepHavenMixin", new Hook(List.of("havenFlatSite"), "haven sites are tested for flat ground before they generate"),
            "HavenBucketMixin", new Hook(List.of("havenBucket"), "haven oxygen distributors take their finite bucket feed"),
            "HavenFootingMixin", new Hook(List.of("havenFooting"), "haven stations are queued and placed whole once their chunks are there"),
            "HavenPieceMixin", new Hook(List.of("havenRead", "havenWrite", "havenPlace"),
                    "haven pieces keep their footing verdict and hand themselves to the placement"));
    /** Classes whose hooks were not all visible in postApply (MixinExtras weaves later), counted again at server start. */
    private static final Map<String, Object[]> LATE = new ConcurrentHashMap<>();

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    private static String simple(String mixinClassName) {
        return mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // 2.21.0: Ad Astra may be missing, and its machine with it (the havens then get ours, filled from the start)
        LoadingModList mods = LoadingModList.get();
        if (targetClassName.startsWith("earth.terrarium.") && (mods == null || mods.getModFileById("ad_astra") == null)) {
            return false;
        }
        // only into the Ad Astra versions these hooks were checked against (vanilla targets always)
        return bons.spaceprogram.compat.Upstream.allow("havens", simple(mixinClassName), targetClassName);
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
        String mixin = simple(mixinClassName);
        Hook hook = HOOKS.get(mixin);
        if (hook == null) {
            return;
        }
        if (!report(targetClassName, targetClass, mixin, hook, false)) {
            LATE.put(targetClassName + ">" + mixin, new Object[] {targetClassName, targetClass, mixin, hook});
        }
    }

    /** Count the hooks of classes that were waiting for MixinExtras (DeferredHavens calls this at server start). */
    public static void verifyLate() {
        for (String key : List.copyOf(LATE.keySet())) {
            Object[] e = LATE.remove(key);
            if (e != null) {
                report((String) e[0], (ClassNode) e[1], (String) e[2], (Hook) e[3], true);
            }
        }
    }

    /** Log the hook counts; false (and nothing logged) when some are missing and this is not the final check. */
    private static boolean report(String targetClassName, ClassNode targetClass, String mixin, Hook hook, boolean last) {
        StringBuilder found = new StringBuilder();
        boolean ok = true;
        for (String h : hook.handlers()) {
            int calls = 0;
            for (MethodNode method : targetClass.methods) {
                for (AbstractInsnNode insn : method.instructions) {
                    if (insn instanceof MethodInsnNode call && call.owner.equals(targetClass.name) && call.name.endsWith("$" + h)) {
                        calls++;
                    }
                }
            }
            ok &= calls > 0;
            found.append(found.length() == 0 ? "" : ", ").append(h).append(' ').append(calls);
        }
        if (ok || last) {
            bons.spaceprogram.compat.Upstream.applied(mixin, targetClassName, ok);
        }
        if (ok) {
            LOG.info("Bons Space Program [havens]: {} ({}: {})", hook.what(), targetClassName, found);
        } else if (last) {
            LOG.warn("Bons Space Program [havens]: hooks missing in {} ({}); a mod or Minecraft changed that code? That part of the havens is off",
                    targetClassName, found);
        }
        return ok;
    }
}
