package bons.spaceprogram.compat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.ModInfo;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

/**
 * UPSTREAM / COMPAT-03 (2.1.0): the compat, life support, planets and fauna mixins hook private code of a few mods, and
 * every hook was checked with javap against the versions in {@link #MODS} (tools/compat_javap_proofs.py; run it with
 * --against on a newer jar before widening a range). The four mixin plugins ask {@link #allow} for every hook: outside
 * its mod's checked range a hook is not applied (one INFO line per mod), so a renamed or rewritten target switches that
 * fix off instead of doing something it was not written for. {@link #ONLY_IN} holds hooks that upstream made unnecessary
 * from some version on (COMPAT-05). At server start {@link #logSummary} writes one line per installed upstream mod: the
 * checked range, the running version and how many hooks are in.
 *
 * <p>Called from the mixin plugins while Mixin prepares its configs, so this class touches no Minecraft class.
 */
public final class Upstream {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");

    /** A mod whose private code is hooked: id, display name, the versions the hooks were checked against, its package. */
    record Mod(String id, String name, String checked, String pkg) {
    }

    static final List<Mod> MODS = List.of(
            new Mod("cosmos", "Cosmic Horizons", "[0.0.7.3,0.0.8)", "net.lointain.cosmos."),
            new Mod("ad_astra", "Ad Astra", "[1.15.20,1.15.22)", "earth.terrarium.adastra."),
            new Mod("distanthorizons", "Distant Horizons", "[2.4.5-b,3.3.3],[3.5.0]", "com.seibel.distanthorizons."),
            new Mod("born_in_chaos_v1", "Born in Chaos", "[1.7.5]", "net.mcreator.borninchaosv."),
            new Mod("alexsmobs", "Alex's Mobs", "[1.22.9]", "com.github.alexthe666.alexsmobs."),
            // 2.6.7 (space sweep 5): the shader patch cache fix (OculusPatchCacheMixin) was checked against Oculus 1.8.0 only
            new Mod("oculus", "Oculus", "[1.8.0]", "net.irisshaders."));

    /**
     * Hooks that are applied only in part of their mod's range: mixin simple name -> {mod id, range, why not elsewhere}, and where that
     * has another reason in some versions: {..., those versions, their reason}.
     */
    static final Map<String, String[]> ONLY_IN = Map.of(
            "AdAstraDistributorOxygenMixin", new String[] {"ad_astra", "[1.15.20,1.15.21)",
                    "fixed in Ad Astra 1.15.21 (its distributor uses the oxygen its screen shows)"},
            // 2.13.0: the far view goes through Distant Horizons' server levels and its network messages (internal classes)
            // 2.14.1 (T35): 3.5.0 too, once DhFarView no longer took a chunk hash for the sign of a real chunk
            "DhFarViewMixin", new String[] {"distanthorizons", "[3.3.2],[3.5.0]",
                    "checked against Distant Horizons 3.3.2 and 3.5.0 only (its server levels and messages are internal and change between versions)"},
            // 2.14.0: how its land maker's results are stored was found in and checked with 3.3.2
            "DhRealLandMixin", new String[] {"distanthorizons", "[3.3.2],[3.5.0]",
                    "checked against Distant Horizons 3.3.2 and 3.5.0 only (how it stores the land it makes is internal and changes between versions)"},
            // 2.14.0: the land its client never asks for was found in and checked with 3.3.2
            "DhLateLandMixin", new String[] {"distanthorizons", "[3.3.2]",
                    "checked against Distant Horizons 3.3.2 only (how its client looks for missing land is internal and changes between versions)",
                    "[3.5.0,)", "fixed in Distant Horizons 3.5.0 (its client looks for missing land again as soon as it can ask for no more)"},
            // 2.6.14: Distant Horizons' Forge block wrapper (BlockStateWrapper_forge) was checked with javap in 3.3.2, for 2.14.1 in 3.5.0
            "DhGasHideMixin", new String[] {"distanthorizons", "[3.3.2],[3.5.0]",
                    "checked against Distant Horizons 3.3.2 and 3.5.0 only (its block wrapper is internal and changes between versions)"});

    private static final int REGISTERED = 0;
    private static final int APPLIED = 1;
    private static final int MISSING = 2;
    private static final int SKIPPED = 3;
    /** Per mod, per kind, the hooks counted as "mixin>target": sets, so a question asked twice counts once. */
    private static final Map<String, List<Set<String>>> HOOKS = new ConcurrentHashMap<>();
    private static final Map<String, Set<String>> FIXED_UPSTREAM = new ConcurrentHashMap<>();
    /** 2.14.0 (bug sweep O2-4): hooks left out because this version was not checked; the summary called them "fixed upstream" too. */
    private static final Map<String, Set<String>> NOT_CHECKED = new ConcurrentHashMap<>();
    private static final Set<String> SAID = ConcurrentHashMap.newKeySet();
    private static final Map<String, Optional<VersionRange>> RANGES = new ConcurrentHashMap<>();

    private Upstream() {
    }

    /**
     * Mixin plugins, shouldApplyMixin: may this hook of {@code part} ("compat", "life support", ...) go into
     * {@code target}? Hooks into Minecraft, Forge or a mod without a checked range always may.
     */
    public static boolean allow(String part, String mixin, String target) {
        Mod mod = modOf(target);
        ArtifactVersion running = mod == null ? null : version(mod.id());
        if (running == null) {
            return true;   // vanilla target, or the mod is absent (the plugin's own "not installed" check decides)
        }
        String hook = mixin + '>' + target;
        String[] only = ONLY_IN.get(mixin);
        if (only != null && only[0].equals(mod.id()) && !contains(only[1], running)) {
            hooks(mod.id()).get(SKIPPED).add(hook);
            String why = only.length > 4 && contains(only[3], running) ? only[4] : only[2];
            (why.startsWith("fixed in ") ? FIXED_UPSTREAM : NOT_CHECKED).computeIfAbsent(mod.id(), k -> ConcurrentHashMap.newKeySet()).add(mixin);
            if (SAID.add(part + ':' + mixin)) {
                LOG.info("Bons Space Program [{}]: {} not applied: {} (running {})", part, mixin, why, running);
            }
            return false;
        }
        if (!contains(mod.checked(), running)) {
            hooks(mod.id()).get(SKIPPED).add(hook);
            if (SAID.add(mod.id())) {
                LOG.info("Bons Space Program: {} {} is outside the versions its hooks were checked against ({}); those hooks are not "
                        + "applied and their fixes are off", mod.name(), running, mod.checked());
            }
            return false;
        }
        hooks(mod.id()).get(REGISTERED).add(hook);
        return true;
    }

    /** Mixin plugins, postApply: a registered hook was woven into its target (ok = every handler found a call site). */
    public static void applied(String mixin, String target, boolean ok) {
        Mod mod = modOf(target);
        if (mod != null && version(mod.id()) != null) {
            String hook = mixin + '>' + target;
            List<Set<String>> h = hooks(mod.id());
            h.get(ok ? APPLIED : MISSING).add(hook);
            h.get(ok ? MISSING : APPLIED).remove(hook);
        }
    }

    /** One line per installed upstream mod (server start): checked range, running version, hooks applied so far. */
    public static void logSummary() {
        for (Mod mod : MODS) {
            ArtifactVersion running = version(mod.id());
            if (running == null) {
                continue;
            }
            List<Set<String>> h = hooks(mod.id());
            int registered = h.get(REGISTERED).size();
            int applied = h.get(APPLIED).size();
            int missing = h.get(MISSING).size();
            int skipped = h.get(SKIPPED).size();
            int pending = Math.max(0, registered - applied - missing);
            Set<String> fixed = FIXED_UPSTREAM.getOrDefault(mod.id(), Set.of());
            Set<String> open = NOT_CHECKED.getOrDefault(mod.id(), Set.of());
            String why = (fixed.isEmpty() ? "" : "fixed upstream: " + String.join(", ", fixed)) + (fixed.isEmpty() || open.isEmpty() ? "" : "; ")
                    + (open.isEmpty() ? "" : "off, not checked against this version: " + String.join(", ", open));
            String rest = (pending > 0 ? ", " + pending + " not loaded yet (they report when their class loads)" : "")
                    + (skipped > 0 ? ", " + skipped + " not applied (" + (why.isEmpty() ? "version outside the checked range" : why) + ")" : "");
            if (missing > 0 || !contains(mod.checked(), running)) {
                LOG.warn("Bons Space Program: {} {} (hooks checked against {}): {} of {} hooks applied, {} missing{}", mod.name(), running,
                        mod.checked(), applied, registered, missing, rest);
            } else {
                LOG.info("Bons Space Program: {} {} (hooks checked against {}): {} of {} hooks applied, {} missing{}", mod.name(), running,
                        mod.checked(), applied, registered, missing, rest);
            }
        }
    }

    static Mod modOf(String target) {
        if (target == null) {
            return null;
        }
        for (Mod mod : MODS) {
            if (target.startsWith(mod.pkg())) {
                return mod;
            }
        }
        return null;
    }

    /** The running version of a mod (null when it is not installed or the mod list is not built yet). */
    static ArtifactVersion version(String modId) {
        LoadingModList mods = LoadingModList.get();
        if (mods == null) {
            return null;
        }
        for (ModInfo info : mods.getMods()) {
            if (info.getModId().equals(modId)) {
                return info.getVersion();
            }
        }
        return null;
    }

    static boolean contains(String spec, ArtifactVersion version) {
        Optional<VersionRange> range = RANGES.computeIfAbsent(spec, s -> {
            try {
                return Optional.of(VersionRange.createFromVersionSpec(s));
            } catch (InvalidVersionSpecificationException e) {
                LOG.warn("Bons Space Program: bad version range {} ({}); hooks are not held back by it", s, e.toString());
                return Optional.empty();
            }
        });
        return range.isEmpty() || range.get().containsVersion(version);
    }

    private static List<Set<String>> hooks(String modId) {
        return HOOKS.computeIfAbsent(modId, k -> List.of(ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet(),
                ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet()));
    }
}
