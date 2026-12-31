package bons.spaceprogram.ships.mixin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies each hook only when the mods it touches are installed, and logs per hooked class how many call sites of each
 * handler were woven in (a WARN names any hook that found nothing: the target mod changed). Hooks are listed in
 * {@link #HOOKS}: mixin simple name -> required mod ids, handler name suffixes, what it does.
 */
public final class Plugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final String PREFIX = "bsp_ships$";

    record Hook(List<String> needs, List<String> handlers, String what) {
    }

    static final Map<String, Hook> HOOKS = new HashMap<>();

    static {
        hook("CosmicSuitMixin", List.of("cosmos"), List.of("suit"),
                "Cosmic Horizons' suit thrust: space worlds only, full Cosmic Horizons suit (magnetic boots count), not in a rocket seat or at a helm");
        hook("CosmicPlatformMixin", List.of("cosmos"), List.of("platform"),
                "Cosmic Horizons' platform key places the held block as a one-block ship (enable_place_ship_platform), not at a helm");
        hook("CosmicCollisionMixin", List.of("cosmos"), List.of("shipyard"),
                "Cosmic Horizons' planet entry skips riders in a ship's shipyard (the ship carries them)");
        // 2.6.12 (space sweep 6 F6): dimensionalData counted too, now that it no longer stops the game when it misses
        hook("CosmicShipSpawnMixin", List.of("cosmos"), List.of("guard", "dimensionalData"),
                "Cosmic Horizons' rocket spawn cannot break a right-click (on ships logged once, elsewhere reported as an ERROR) and deploys in systems whose sky entries carry no dimensional_data");
        hook("CosmicHintsMixin", List.of("cosmos"), List.of("pressY"), "Cosmic Horizons' \"Press Y\" hint follows supressess_press_y_hint");
        hook("CosmicUnlockHintMixin", List.of("cosmos"), List.of("unlockHint"), "Cosmic Horizons' \"/unlock\" hint follows supressess_unlock_hint");
        hook("VsYRangeMixin", List.of(), List.of("cosmos"),
                "Valkyrien Skies registers Cosmic Horizons' worlds with their real build height (planets and Mars whole) and the star systems with the part centred on the overworld's middle (vs_real_height_range)");
        hook("PlanetChunkBiomeMixin", List.of("cosmos"), List.of("biomesAbove"),
                "chunks of Cosmic Horizons' worlds saved before their build top was raised (2.6.11) take the biomes of their old top layer above it, not plains");
        hook("VsAssemblyConnectivityMixin", List.of(), List.of("shipChunksOnly"),
                "after our rocket assembler's assemblies Valkyrien Skies rebuilds connectivity for ship chunks only, not the terrain the blocks came from");
        hook("VsUnloadedShipHoldMixin", List.of(), List.of("nearHullOnly"),
                "Valkyrien Skies holds entities beside a ship that is not loaded only near its hull, not its whole shipyard chunks (vs_hold_near_hull_only)");
        hook("CosmicTravelMixin", List.of("cosmos"), List.of("lightspeed"),
                "Cosmic Horizons' planet selector Travel button also sends the pilot's ship, not only a rocket seat");
        hook("CosmicOriginMixin", List.of("cosmos"), List.of("lightspeed"),
                "Cosmic Horizons' planet selector Origin button also sends the pilot's ship, not only a rocket seat");
        hook("client.CosmicRenderSwitchMixin", List.of("cosmos"), List.of("projector"),
                "Cosmic Horizons' projector holograms follow disable_projector_render");
        hook("client.CosmicRaySwitchMixin", List.of("cosmos"), List.of("detonator"), "Cosmic Horizons' detonator beam follows disable_detonator_render");
        // 2.1.0 (COMPAT-06): the power-line spark renderer is no longer switched off here; compat's scan gate owns it
        hook("EmptySpaceChunksMixin", List.of("cosmos"), List.of("emptyChunk", "noSave"),
                "chunks of Cosmic Horizons' space worlds are empty and never saved while enable_empty_space_chunk is on");
        // 2.10.0 (the helm)
        hook("AdAstraJetSuitMixin", List.of("ad_astra"), List.of("atHelm"), "Ad Astra's jet suit rests while its wearer sits at a helm");
        hook("CrewReachMixin", List.of(), List.of("reach"), "whoever walks on a fast ship can use its blocks: the reach is measured aboard");
        hook("CrewDigMixin", List.of(), List.of("dig"), "whoever walks on a fast ship can mine its blocks: the reach is measured aboard");
        hook("CrewMenuMixin", List.of(), List.of("menu"), "an open chest or machine stays open for whoever walks on a fast ship");
        hook("client.CrewAimMixin", List.of(), List.of("aim"), "whoever walks on a ship clicks on what the crosshair showed, also at full speed");
        // 2.21.0
        hook("client.DrawnShipAimMixin", List.of(), List.of("drawnShips", "drawnBox"),
                "the crosshair finds a ship where the picture shows it, also the last blocks of a fast one");
        hook("client.KeyLookupMixin", List.of(), List.of("helmKeys"), "at a helm a key the helm uses reaches no other mod");
        hook("client.KeyHeldMixin", List.of(), List.of("heldKeys"), "at a helm a key the helm uses reaches no other mod when a screen closes");
        // 2.17.0 (EN8)
        hook("ClockworkPropellerMixin", List.of("vs_clockwork"), List.of("brass", "blades"),
                "a helm flies Clockwork's propellers: they push with the share it lets through (helm_flies_clockwork)");
        hook("ClockworkGasThrusterMixin", List.of("vs_clockwork"), List.of("gas"),
                "a helm flies Clockwork's gas thrusters: they push with the share it lets through (helm_flies_clockwork)");
        // 2.19.0 (DS7)
        hook("TrackworkWheelMixin", List.of("trackwork"), List.of("drive"), "a helm drives and steers Trackwork's wheels");
        hook("TrackworkTrackMixin", List.of("trackwork"), List.of("drive"), "a helm drives Trackwork's tracks");
        hook("TrackworkWheelSpringsMixin", List.of("trackwork"), List.of("springs"),
                "the springs of Trackwork's wheels are as soft as the world's gravity asks, on ships with a helm (soft_springs)");
        hook("TrackworkTrackSpringsMixin", List.of("trackwork"), List.of("springs"),
                "the springs of Trackwork's tracks are as soft as the world's gravity asks, on ships with a helm (soft_springs)");
        hook("TrackworkFloorMixin", List.of("trackwork"), List.of("floor", "nearest"),
                "Trackwork's wheels and tracks know how fast the deck moves they stand on: on a flying ship they are not dragged along (helm_drives_wheels)");
        hook("TrackworkOwnDeckMixin", List.of("trackwork"), List.of("ownDeck"),
                "Trackwork's wheels and tracks do not push the ship in whose hold they are docked (helm_drives_wheels)");
        hook("client.TrackworkWheelLookMixin", List.of("trackwork"), List.of("rolls"), "Trackwork's wheels are seen rolling as fast as the ship drives");
        hook("client.TrackworkTrackLookMixin", List.of("trackwork"), List.of("rolls"), "Trackwork's tracks run as fast as the ship drives");
        hook("client.TrackworkAngleMixin", List.of("trackwork"), List.of("angle"), "Trackwork's track wheels keep their place when the speed changes");
        hook("client.TrackworkScrollMixin", List.of("trackwork"), List.of("scroll"), "Trackwork's belts keep their place when the speed changes");
        // 2.14.0 (bug sweep T19)
        hook("VsPacketThreadMixin", List.of(), List.of("serverThread", "clientThread"),
                "what Valkyrien Skies' packets do to whoever is aboard a ship happens on the game's own thread, not on the network's");
        // 2.14.0 (bug sweep T28)
        hook("VsDragListMixin", List.of(), List.of("dragList"),
                "Valkyrien Skies carries along whoever is aboard its ships from a copy of the world's entity list: a chunk that loads meanwhile cannot make it go round for ever");
        // 2.21.0
        hook("VsOpenSpaceMixin", List.of("cosmos"), List.of("openSpace"),
                "in space ships are not held back where nothing is loaded: the ground of the star systems counts as loaded everywhere");
        hook("ArrivalPacketMixin", List.of(), List.of("clientTicking"),
                "a ship held after a jump waits for each crew member's client to move again in the new world (2.4.0); an arriving player's shield ends then (2.6.4)");
        hook("CosmicLandingMixin", List.of("cosmos"), List.of("menuOpening", "holdLanding", "stepDone", "landingHeight"),
                "Cosmic Horizons' landings wait in the landing menu until the landing spot is loaded, the origin and landing pads load while the player chooses, a landed player is not moved back to their space coordinates (2.6.8, player_landing_prep_seconds), the landing starts above high ground (2.6.9, player_landing_clearance)");
    }

    private static final String CH_COLLISION = "net/lointain/cosmos/procedures/CollisionDetectorProcedure";
    private static final String CH_EXECUTE = "(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V";
    private static final String OPEN_SCREEN = "(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/MenuProvider;Lnet/minecraft/core/BlockPos;)V";

    /**
     * 2.6.8: CosmicLandingMixin reads Cosmic Horizons' local slot 9 at its landing step and at its menu opening. Null when
     * this Cosmic Horizons has exactly one of each and slot 9 is the planet object (a CompoundTag) at both; else why not
     * (a mismatched local would stop the game when Cosmic Horizons' class loads, so the hook stays off instead). 2.6.9:
     * also exactly one landing height constant (sipush 550) and it comes after the landing step, where hold() has set the
     * raised value (a missing constant would likewise stop the game at class load).
     */
    static String cosmicLandingMismatch() {
        try (java.io.InputStream in = Plugin.class.getClassLoader().getResourceAsStream(CH_COLLISION + ".class")) {
            if (in == null) {
                return "class file not found";
            }
            ClassNode node = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(node, ClassReader.SKIP_FRAMES);
            for (MethodNode method : node.methods) {
                if (!method.name.equals("execute") || !method.desc.equals(CH_EXECUTE)) {
                    continue;
                }
                AbstractInsnNode step = null;
                AbstractInsnNode menu = null;
                AbstractInsnNode height = null;
                int steps = 0;
                int menus = 0;
                int heights = 0;
                for (AbstractInsnNode insn : method.instructions) {
                    if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW && type.desc.equals(CH_COLLISION + "$2")) {
                        step = insn;
                        steps++;
                    } else if (insn instanceof MethodInsnNode call && call.owner.equals("net/minecraftforge/network/NetworkHooks")
                            && call.name.equals("openScreen") && call.desc.equals(OPEN_SCREEN)) {
                        menu = insn;
                        menus++;
                    } else if (insn instanceof IntInsnNode number && number.getOpcode() == Opcodes.SIPUSH && number.operand == 550) {
                        height = insn;
                        heights++;
                    }
                }
                if (steps != 1 || menus != 1 || heights != 1 || method.localVariables == null) {
                    return "landing steps " + steps + ", menu openings " + menus + ", landing heights " + heights
                            + (method.localVariables == null ? ", no local variable table" : "");
                }
                if (method.instructions.indexOf(height) < method.instructions.indexOf(step)) {
                    return "the landing height comes before the landing step";
                }
                int first = Math.min(method.instructions.indexOf(step), method.instructions.indexOf(menu));
                int last = Math.max(method.instructions.indexOf(step), method.instructions.indexOf(menu));
                for (LocalVariableNode local : method.localVariables) {
                    if (local.index == 9 && local.desc.equals("Lnet/minecraft/nbt/CompoundTag;")
                            && method.instructions.indexOf(local.start) <= first && method.instructions.indexOf(local.end) > last) {
                        return null;
                    }
                }
                return "local 9 is not a CompoundTag at both places";
            }
            return "execute" + CH_EXECUTE + " not found";
        } catch (Exception | LinkageError e) {
            return e.toString();
        }
    }

    private static void hook(String mixin, List<String> needs, List<String> handlers, String what) {
        HOOKS.put(mixin, new Hook(needs, handlers, what));
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    private static String simple(String mixinClassName) {
        String tail = mixinClassName.substring("bons.spaceprogram.ships.mixin.".length());
        return tail;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        Hook hook = HOOKS.get(simple(mixinClassName));
        if (hook == null) {
            return true;
        }
        LoadingModList mods = LoadingModList.get();
        for (String id : hook.needs()) {
            if (mods == null || mods.getModFileById(id) == null) {
                LOG.info("Bons Space Program [ships]: {} not needed ({} not installed)", simple(mixinClassName), id);
                return false;
            }
        }
        if (simple(mixinClassName).equals("CosmicLandingMixin")) {
            String why = cosmicLandingMismatch();
            if (why != null) {
                LOG.warn("Bons Space Program [ships]: CosmicLandingMixin left off: Cosmic Horizons' landing code is not the one it was written for ({});"
                        + " its landings are not held", why);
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

    /**
     * Classes whose hooks were not visible yet in postApply: MixinExtras applies @WrapOperation / @WrapMethod in a later
     * step of the same transformation, on the same class tree, so they are counted again from {@link #verifyLate}.
     */
    private static final Map<String, Object[]> LATE = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        Hook hook = HOOKS.get(simple(mixinClassName));
        if (hook == null || hook.handlers().isEmpty()) {
            return;
        }
        if (!report(targetClassName, targetClass, hook, false)) {
            LATE.put(targetClassName, new Object[] {targetClass, hook});
        }
    }

    /** Count the hooks of classes that were waiting for MixinExtras (common setup and server start call this). */
    public static void verifyLate() {
        for (String target : List.copyOf(LATE.keySet())) {
            Object[] entry = LATE.remove(target);
            if (entry != null) {
                report(target, (ClassNode) entry[0], (Hook) entry[1], true);
            }
        }
    }

    /** Log the hook counts; false (and nothing logged) when some are missing and this is not the final check. */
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
            LOG.info("Bons Space Program [ships]: {} ({}: {})", hook.what(), targetClassName, found);
        } else if (last) {
            LOG.warn("Bons Space Program [ships]: hooks missing in {} ({}); that part is off", targetClassName, found);
        }
        return ok;
    }
}
