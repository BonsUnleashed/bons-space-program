package bons.spaceprogram.planets.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies the Cosmic Horizons hooks only with Cosmic Horizons, and logs per patched class how many of its call sites
 * reach our handlers (zero = that version of the target changed: the hook is skipped with a warning instead of stopping
 * the game, and that part stays cubic). 1.1.0: the Starlance hook is gone; Bons Space Ships, which replaces Starlance,
 * captures ships at the round surface itself (its sphere_planet_collision).
 *
 * <p>2.6.11 (client start): the three local stores RenderMintContextMixin used to capture by name are hooked here, in
 * one pass over the method ({@link #mintLocals}); they are logged under the same names (pos, rot, scale) as before.
 */
public final class Plugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String PREFIX = "bsp_planets$";
    private static final Map<String, List<String>> HANDLERS = Map.of(
            "CubeBatchMixin", List.of("begin", "add", "cube", "end", "close"),   // cube: 2.1.0, was never counted
            "RenderMintContextMixin", List.of("pass"),                           // + pos, rot, scale: MINT_LOCALS below
            "CollisionSphereMixin", List.of("offset", "sphere"),
            "BrineSeaMixin", List.of("brineSea"));                               // 2.6.18 (space sweep 7 HO6)
    private static final Map<String, String> WHAT = Map.of(
            "CubeBatchMixin", "planet cubes are drawn as spheres",
            "RenderMintContextMixin", "spheres in space get their level of detail and sunlight from the planet being drawn",
            "CollisionSphereMixin", "players and rockets enter a planet at its round surface",
            "BrineSeaMixin", "Mars' Brine Sea holds water below y " + bons.spaceprogram.planets.BrineSea.WATERLINE
                    + " in the brine province of the Martian Hollows (worlds whose noise router names bons_space_program:s7/ho6_sea;"
                    + " everywhere else the game's own fluids)");

    /** 2.6.11: the mixin whose target gets the three local stores hooked by {@link #mintLocals}. */
    private static final String MINT_MIXIN = "RenderMintContextMixin";
    private static final String MINT_METHOD = "execute";
    private static final String MINT_DESC =
            "(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;DD)V";
    private static final String VEC3 = "Lnet/minecraft/world/phys/Vec3;";
    private static final String CONTEXT = "bons/spaceprogram/planets/client/PlanetContext";
    /** Cosmic Horizons' local variable -> the PlanetContext method that takes each value stored into it. */
    private static final String[][] MINT_LOCALS = {{"objPos", "pos"}, {"objRot", "rot"}, {"objScale", "scale"}};

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        LoadingModList mods = LoadingModList.get();
        String needed = "cosmos";
        boolean present = mods != null && mods.getModFileById(needed) != null;
        if (!present) {
            LOG.info("Bons Space Program [planets]: nothing to patch in {} ({} not installed)", targetClassName, needed);
            return false;
        }
        // 2.1.0 (UPSTREAM): only into the Cosmic Horizons versions these hooks were checked against
        return bons.spaceprogram.compat.Upstream.allow("planets", mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1),
                targetClassName);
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
        if (MINT_MIXIN.equals(mixin)) {
            int[] stores = mintLocals(targetClass);
            for (int i = 0; i < MINT_LOCALS.length; i++) {
                ok &= stores[i] > 0;
                found.append(", ").append(MINT_LOCALS[i][1]).append(' ').append(stores[i]);
            }
        }
        bons.spaceprogram.compat.Upstream.applied(mixin, targetClassName, ok);
        if (ok) {
            LOG.info("Bons Space Program [planets]: {} ({}: {})", WHAT.get(mixin), targetClassName, found);
        } else {
            LOG.warn("Bons Space Program [planets]: hooks missing in {} ({}); Cosmic Horizons changed? That part stays cubic",
                    targetClassName, found);
        }
    }

    /**
     * 2.6.11: after every store into Cosmic Horizons' locals objPos, objRot and objScale of RenderMINTProcedure.execute,
     * the stored value goes to PlanetContext.pos / rot / scale. Until 2.6.10 three name-matched {@code @ModifyVariable}
     * handlers did this; Mixin 0.8.5 rebuilds the method's local variable frame for each of its 565 object stores per
     * handler, which cost 9 to 19 seconds of every client start. Those handlers returned the value unchanged, so a
     * plain call after the store does the same.
     *
     * <p>The rule is stricter than Mixin's so that it can only pick the stores Mixin picked: each name must be exactly
     * one entry of the method's local variable table, of type Vec3, in a slot no other entry uses, and every store
     * into that slot must lie inside the entry's range (the declaration's store directly in front of it included).
     * Anything else hooks nothing at all and reports all three as missing: the planets are then drawn round with fixed
     * detail, as with any other missing hook.
     *
     * @return per MINT_LOCALS row the number of stores that now report to PlanetContext (all zero = nothing hooked)
     */
    private static int[] mintLocals(ClassNode target) {
        int[] none = new int[MINT_LOCALS.length];
        try {
            MethodNode execute = null;
            for (MethodNode method : target.methods) {
                if (MINT_METHOD.equals(method.name) && MINT_DESC.equals(method.desc)) {
                    execute = method;
                }
            }
            if (execute == null || execute.localVariables == null) {
                return none;
            }
            List<List<VarInsnNode>> stores = new ArrayList<>();
            for (String[] row : MINT_LOCALS) {
                LocalVariableNode local = null;
                for (LocalVariableNode v : execute.localVariables) {
                    if (row[0].equals(v.name)) {
                        if (local != null) {
                            return none;                        // the name twice
                        }
                        local = v;
                    }
                }
                if (local == null || !VEC3.equals(local.desc)) {
                    return none;
                }
                for (LocalVariableNode v : execute.localVariables) {
                    if (v != local && v.index == local.index) {
                        return none;                            // the slot holds a second variable
                    }
                }
                int from = execute.instructions.indexOf(local.start);
                int to = execute.instructions.indexOf(local.end);
                List<VarInsnNode> list = new ArrayList<>();
                for (AbstractInsnNode insn : execute.instructions) {
                    if (insn.getOpcode() == Opcodes.ASTORE && ((VarInsnNode) insn).var == local.index) {
                        AbstractInsnNode next = insn.getNext();
                        int at = next == null ? -1 : execute.instructions.indexOf(next);
                        if (at < from || at >= to) {
                            return none;                        // a store outside the variable's range
                        }
                        list.add((VarInsnNode) insn);
                    }
                }
                if (list.isEmpty()) {
                    return none;
                }
                stores.add(list);
            }
            int[] counts = new int[MINT_LOCALS.length];
            boolean added = false;
            for (int i = 0; i < MINT_LOCALS.length; i++) {
                for (VarInsnNode store : stores.get(i)) {
                    AbstractInsnNode load = store.getNext();
                    AbstractInsnNode call = load == null ? null : load.getNext();
                    boolean there = load != null && load.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) load).var == store.var
                            && call instanceof MethodInsnNode m && m.owner.equals(CONTEXT) && m.name.equals(MINT_LOCALS[i][1]);
                    if (!there) {
                        InsnList hook = new InsnList();
                        hook.add(new VarInsnNode(Opcodes.ALOAD, store.var));
                        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CONTEXT, MINT_LOCALS[i][1], "(" + VEC3 + ")V", false));
                        execute.instructions.insert(store, hook);
                        added = true;
                    }
                    counts[i]++;
                }
            }
            if (added) {
                execute.maxStack++;                             // one value more on the stack at a hook
            }
            return counts;
        } catch (RuntimeException e) {
            LOG.warn("Bons Space Program [planets]: could not read the locals of {}.{}: {}", target.name, MINT_METHOD, e.toString());
            return none;
        }
    }
}
