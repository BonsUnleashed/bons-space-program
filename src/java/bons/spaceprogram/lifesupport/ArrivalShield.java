package bons.spaceprogram.lifesupport;

import bons.spaceprogram.ships.space.ArrivalListener;
import bons.spaceprogram.ships.space.InPlay;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * 2.6.4 (the owner 2026-10-30, knocked out 8 s into his first Moon landing): a player who arrives in a world cannot be hurt and
 * is no mob's target until their game is back in play there, then for 3 s more; at most arrival_shield_seconds.
 *
 * <p>What happened: Oculus builds a shader pack's programs for every world the game enters, on the render thread, and a cold
 * build of a Cosmic Horizons world took 23-30 s (client log 2026-10-29/30). The server went on with the player meanwhile: at
 * 00:01:35 one lethal hit knocked him out on the Moon (Hardcore Revival) while his screen was still frozen; he saw it when
 * the build ended at 00:01:50. Minecraft 1.21.4 added the same rule to vanilla (a player stays invulnerable until the client
 * reports that it has loaded the world).
 *
 * <p>Arrival = another dimension (PlayerChangedDimensionEvent, or any level change seen at a tick end), a login, a respawn.
 * Back in play = the client has accepted the move (ArrivalListener: no teleport pending, not changing dimension) and has sent
 * movement packets without a break since (ArrivalPacketMixin): a client sends those only once the chunk under its player is
 * loaded. ArrivalHold waits for the same signal before it lets a ship go. 2.14.0 (T21): one packet was enough until then, but
 * the game sends it before it draws its first picture, so before the shader build: whoever's game stood still for longer than 3 s
 * after it was without the shield. Now the game has to run (InPlay), and the 3 s begin again when it stands still in them.
 * While shielded, every hit on the player or on what they ride is cancelled (Forge's attack, hurt and damage events at
 * HIGHEST, so Hardcore Revival never sees a lethal one), mobs cannot pick them as their target, and the fall distance stays
 * 0. Damage tagged bypasses_invulnerability (the void, /kill) still applies. The first blocked hit of each damage type in
 * an arrival is logged with its attacker and the mod code that dealt it, and the shield's end line counts every blocked
 * hit per type, so a hazard at a landing site shows in the log.
 * Server thread only (packet handlers included: ArrivalPacketMixin runs at RETURN, only reached on the server thread).
 */
public final class ArrivalShield {
    /** After the client is back in play: time to look around before anything can hurt (ticks). */
    private static final int SETTLE_TICKS = 60;
    private static final StackWalker WALKER = StackWalker.getInstance();

    private static final class Shield {
        final long since;
        final String why;
        final ResourceKey<Level> level;
        long accepted = -1;
        final InPlay game = new InPlay();
        long ready = -1;
        int blocked;
        /** Blocked hits per damage type, in the order first seen: the first of each type is logged with its caller (a
         *  suitless arrival in vacuum takes oxygen, freeze and drown hits several times a second; one rare hit among them
         *  must still be named: the shield rig's first B run logged only its first five of 40). */
        final Map<String, Integer> byType = new java.util.LinkedHashMap<>();

        Shield(long since, String why, ResourceKey<Level> level) {
            this.since = since;
            this.why = why;
            this.level = level;
        }
    }

    private static final Map<UUID, Shield> SHIELDS = new HashMap<>();
    /** Each online player's world at the last tick end: a level change without PlayerChangedDimensionEvent starts a shield too. */
    private static final Map<UUID, ResourceKey<Level>> LEVELS = new HashMap<>();

    private ArrivalShield() {
    }

    static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            start(p, "login");
        }
    }

    static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            start(p, event.isEndConquered() ? "return from the End" : "respawn");
        }
    }

    static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            start(p, "arrival from " + event.getFrom().m_135782_());
        }
    }

    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().m_20148_();
        SHIELDS.remove(id);
        LEVELS.remove(id);
    }

    private static void start(ServerPlayer p, String why) {
        ResourceKey<Level> dim = p.m_9236_().m_46472_();
        LEVELS.put(p.m_20148_(), dim);
        if (LifeConfig.arrivalShieldSeconds() <= 0) {
            return;
        }
        SHIELDS.put(p.m_20148_(), new Shield(p.f_8924_.m_129921_(), why, dim));
    }

    /** ArrivalPacketMixin: a movement packet of {@code player} was handled with no teleport pending. */
    public static void clientMoved(ServerPlayer player) {
        if (player != null && !SHIELDS.isEmpty()) {
            Shield s = SHIELDS.get(player.m_20148_());
            if (s != null) {
                s.game.moved(player.f_8924_.m_129921_());
            }
        }
    }

    /** True while {@code player} is shielded (for /spaceprogram air and the rigs). */
    public static boolean shielded(ServerPlayer player) {
        return SHIELDS.containsKey(player.m_20148_());
    }

    static void attack(LivingAttackEvent event) {
        if (block(event.getEntity(), event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    static void hurt(LivingHurtEvent event) {
        if (block(event.getEntity(), event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    static void damage(LivingDamageEvent event) {
        if (block(event.getEntity(), event.getSource(), event.getAmount())) {
            event.setCanceled(true);
        }
    }

    static void target(LivingChangeTargetEvent event) {
        if (!SHIELDS.isEmpty() && event.getNewTarget() instanceof ServerPlayer p && SHIELDS.containsKey(p.m_20148_())) {
            event.setCanceled(true);
        }
    }

    /** The shielded player who is {@code e} or rides it, or null. */
    private static ServerPlayer shieldedPlayer(Entity e) {
        if (e instanceof ServerPlayer p) {
            return SHIELDS.containsKey(p.m_20148_()) ? p : null;
        }
        for (Entity rider : e.m_20197_()) {
            if (rider instanceof ServerPlayer p && SHIELDS.containsKey(p.m_20148_())) {
                return p;
            }
        }
        return null;
    }

    private static boolean block(LivingEntity target, DamageSource source, float amount) {
        if (SHIELDS.isEmpty() || target.m_9236_().m_5776_() || source.m_269533_(DamageTypeTags.f_268738_)) {
            return false;
        }
        ServerPlayer p = shieldedPlayer(target);
        if (p == null) {
            return false;
        }
        Shield s = SHIELDS.get(p.m_20148_());
        s.blocked++;
        if (s.byType.merge(source.m_19385_(), 1, Integer::sum) == 1) {
            long now = p.f_8924_.m_129921_();
            BonsLifeSupport.LOG.info(
                    "Bons Space Program [life support]: arrival shield blocked {} {} damage to {}{} in {}, {} s after the {} (client {}); attacker {}, direct {}; dealt by {}",
                    String.format(Locale.ROOT, "%.1f", amount), source.m_19385_(), p.m_6302_(),
                    target == p ? "" : " (to the " + name(target) + " they ride)", s.level.m_135782_(),
                    String.format(Locale.ROOT, "%.1f", (now - s.since) / 20.0), s.why, state(p, s),
                    name(source.m_7639_()), name(source.m_7640_()), callers());
        }
        return true;
    }

    private static String name(Entity e) {
        return e == null ? "none" : e instanceof ServerPlayer p ? p.m_6302_() : String.valueOf(EntityType.m_20613_(e.m_6095_()));
    }

    private static String state(ServerPlayer p, Shield s) {
        if (s.ready >= 0) {
            return "back in play";
        }
        return s.accepted < 0 && awaiting(p) ? "still loading" : "loaded, not moving yet";
    }

    /** The first frames outside Minecraft, Forge and this class: the mod code that dealt the hit. */
    private static String callers() {
        String found = WALKER.walk(frames -> frames
                .map(f -> f.getClassName() + "." + f.getMethodName())
                .filter(n -> !n.startsWith("bons.spaceprogram.lifesupport.ArrivalShield") && !n.startsWith("net.minecraft.")
                        && !n.startsWith("net.minecraftforge.") && !n.startsWith("java.") && !n.startsWith("jdk.")
                        && !n.startsWith("com.mojang.") && !n.startsWith("cpw.") && !n.startsWith("org.spongepowered."))
                .distinct().limit(6).collect(Collectors.joining(" < ")));
        return found.isEmpty() ? "Minecraft itself" : found;
    }

    /** The client has not accepted a move yet (as ArrivalHold.awaiting). */
    private static boolean awaiting(ServerPlayer p) {
        return p.m_8958_() || p.f_8906_ instanceof ArrivalListener l && l.bsp_ships$awaitingTeleport();
    }

    /** Server tick end. */
    static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        long now = server.m_129921_();
        for (ServerPlayer p : server.m_6846_().m_11314_()) {
            ResourceKey<Level> dim = p.m_9236_().m_46472_();
            ResourceKey<Level> was = LEVELS.put(p.m_20148_(), dim);
            if (was != null && was != dim && !SHIELDS.containsKey(p.m_20148_())) {
                start(p, "arrival from " + was.m_135782_());   // moved by something that fired no PlayerChangedDimensionEvent
            }
        }
        if (SHIELDS.isEmpty()) {
            return;
        }
        long limit = LifeConfig.arrivalShieldSeconds() * 20L;
        Iterator<Map.Entry<UUID, Shield>> it = SHIELDS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Shield> e = it.next();
            Shield s = e.getValue();
            ServerPlayer p = server.m_6846_().m_11259_(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            if (s.accepted < 0 && !awaiting(p)) {
                s.accepted = now;   // the first tick end after the client accepted the move
            }
            if (s.accepted < 0 || !s.game.runs(s.accepted, now)) {
                s.ready = -1;       // not in play yet, or it stands still again
            } else if (s.ready < 0) {
                s.ready = now;
            }
            p.m_183634_();
            boolean settled = s.ready >= 0 && now - s.ready >= SETTLE_TICKS;
            if (settled || now - s.since >= limit || limit <= 0) {
                it.remove();
                BonsLifeSupport.LOG.info("Bons Space Program [life support]: arrival shield for {} in {} ({}) off after {} s: {}{}",
                        p.m_6302_(), s.level.m_135782_(), s.why, String.format(Locale.ROOT, "%.1f", (now - s.since) / 20.0),
                        s.ready >= 0 ? "client back in play after " + String.format(Locale.ROOT, "%.1f", (s.ready - s.since) / 20.0) + " s"
                                : "time limit, client " + state(p, s),
                        s.blocked > 0 ? "; " + s.blocked + " hit(s) blocked " + s.byType : "");
            }
        }
    }

    static void clear() {
        SHIELDS.clear();
        LEVELS.clear();
    }
}
