package bons.spaceprogram.extras.mixin;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * 2.6.12 (space sweep 6 L3-07): the template extras' hooks warn instead of stopping the game. 2.0.0-2.6.11 shipped this
 * config as required with defaultRequire 1 and require = 1 on each hook, and no plugin: another mod's hook colliding
 * with ours on SinglePoolElement.place or WorldGenRegion.addFreshEntity stopped both sides at load. Now the config is
 * optional with require 0 and this logs per hooked class how many call sites each handler got; a WARN names a hook that
 * found nothing (template extras are then off: the templates generate as their own mods made them). A class whose count
 * is short in postApply is counted again at server start ({@link #verifyLate}).
 */
public final class Plugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String PREFIX = "bsp_extras$";

    record Hook(List<String> handlers, String what) {
    }

    private static final Map<String, Hook> HOOKS = Map.of(
            // 2.6.17: also counts 2.6.16's getSettings hook (templates marked ignore_waterlogging are placed with liquids off)
            "SinglePoolElementMixin", new Hook(List.of("begin", "end", "liquids"),
                    "template extras are applied where their templates are placed, ignore_waterlogging templates keep liquids out"),
            "WorldGenRegionMixin", new Hook(List.of("templateEntity", "wonderStays"),
                    "template extras' rules see the entities their templates add, a wonder keeps its blocks while the chunks round it are decorated"));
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
        String mixin = simple(mixinClassName);
        Hook hook = HOOKS.get(mixin);
        if (hook != null && !report(targetClassName, targetClass, hook, false)) {
            LATE.put(targetClassName + ">" + mixin, new Object[] {targetClassName, targetClass, hook});
        }
    }

    /** Count the hooks of classes whose count was short in postApply (Extras calls this at server start). */
    public static void verifyLate() {
        for (String key : List.copyOf(LATE.keySet())) {
            Object[] e = LATE.remove(key);
            if (e != null) {
                report((String) e[0], (ClassNode) e[1], (Hook) e[2], true);
            }
        }
    }

    private static boolean report(String targetClassName, ClassNode targetClass, Hook hook, boolean last) {
        StringBuilder found = new StringBuilder();
        boolean ok = true;
        for (String h : hook.handlers()) {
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
            LOG.info("Bons Space Program [extras]: {} ({}: {})", hook.what(), targetClassName, found);
        } else if (last) {
            // 2.6.17: names what is off (a missing "liquids" hook only stops ignore_waterlogging, not the other extras)
            LOG.warn("Bons Space Program [extras]: hooks missing in {} ({}); a mod or Minecraft changed that code? The extras those hooks"
                    + " carry are off there", targetClassName, found);
        }
        return ok;
    }
}
