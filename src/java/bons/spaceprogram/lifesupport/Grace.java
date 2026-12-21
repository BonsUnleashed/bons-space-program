package bons.spaceprogram.lifesupport;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * HULL (2.1.0), a buff: for respawn_grace_seconds after a player logs in or respawns in a Cosmic Horizons world (or any
 * world of the atmosphere table), Ad Astra deals that player no air and no temperature damage: its OxygenTickEvent and
 * TemperatureTickEvent (fired before its 20-tick entity checks; any false = skip that check) answer false. Suits keep
 * using oxygen as usual (that happens elsewhere). Time to put a suit on or reach a bubble after waking up on an airless
 * planet. Server thread only.
 */
public final class Grace {
    private static final Map<UUID, Long> UNTIL = new HashMap<>();

    private Grace() {
    }

    static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        start(event.getEntity());
    }

    static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        start(event.getEntity());
    }

    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UNTIL.remove(event.getEntity().m_20148_());
    }

    private static void start(Player player) {
        int seconds = LifeConfig.respawnGraceSeconds();
        if (!(player instanceof ServerPlayer sp) || seconds <= 0 || !applies(sp.m_9236_().m_46472_())) {
            UNTIL.remove(player.m_20148_());
            return;
        }
        UNTIL.put(sp.m_20148_(), sp.m_9236_().m_46467_() + seconds * 20L);
    }

    /** A Cosmic Horizons world, or one of the atmosphere table: where Ad Astra's air and temperature rules hurt. */
    static boolean applies(ResourceKey<Level> dimension) {
        return "cosmos".equals(dimension.m_135782_().m_135827_()) || LifeConfig.atmosphere(dimension) != null;
    }

    /** Ad Astra's OxygenTickEvent and TemperatureTickEvent: false = no check (no damage) for this player this time. */
    static boolean tick(ServerLevel level, LivingEntity entity) {
        if (UNTIL.isEmpty() || !(entity instanceof ServerPlayer player)) {
            return true;
        }
        Long until = UNTIL.get(player.m_20148_());
        if (until == null) {
            return true;
        }
        if (level.m_46467_() >= until) {
            UNTIL.remove(player.m_20148_());
            return true;
        }
        return false;
    }

    /** Ticks of grace left for a player (0 = none), for /spaceprogram air. */
    public static long ticksLeft(ServerPlayer player) {
        Long until = UNTIL.get(player.m_20148_());
        return until == null ? 0L : Math.max(0L, until - player.m_9236_().m_46467_());
    }

    static void clear() {
        UNTIL.clear();
    }
}
