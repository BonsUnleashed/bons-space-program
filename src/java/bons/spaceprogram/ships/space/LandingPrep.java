package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import java.util.Comparator;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * 2.4.0 (JOURNEY): a descending ship waits at the edge of the atmosphere until its landing site is loaded.
 *
 * <p>A ship used to descend in the tick its landing was decided; the crew then arrived over chunks that did not exist
 * yet, the server generated them on its own thread as the players were placed (the journey rig's Moon landing: "Can't
 * keep up! 63 ticks behind"), the ship fell on during the stall and the crew came out through the cabin roof. Now the
 * decided descent is kept (LandingRecord.pending), a chunk ticket loads or generates the 7 x 7 chunks around the arrival
 * point in the background, and the ship, frozen with its motion kept, descends once the 5 x 5 chunks in the middle are
 * loaded, or after landing_site_prep_seconds. Players aboard see what the ship is waiting for.
 */
final class LandingPrep {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** Ticket distance 3: every chunk within 3 of the centre is loaded to FULL (ticket level 30). */
    private static final int TICKET_RADIUS = 3;
    /** These must be loaded before the descent (the crew's own column and its neighbours). */
    private static final int READY_RADIUS = 2;
    /** The ticket lapses this long after it was last renewed (renewed every second while the ship waits). */
    private static final TicketType<Long> TICKET = TicketType.m_9465_("bons_space_program_landing", Comparator.<Long>naturalOrder(), 300);

    private LandingPrep() {
    }

    static boolean enabled() {
        return ShipsConfig.get(ShipsConfig.LANDING_PREP_SECONDS) > 0;
    }

    private static ChunkPos centre(Vector3dc pos) {
        return new ChunkPos(SectionPos.m_235865_(pos.x()), SectionPos.m_235865_(pos.z()));
    }

    /** Ask for the site around {@code pos} in {@code level} (renews the ticket when asked again). */
    static void request(ServerLevel level, Vector3dc pos, long shipId) {
        request(level, centre(pos), shipId);
    }

    /** 2.6.8 (T1): the same around a chunk; {@code key} tells the tickets of different ships or players apart. */
    static void request(ServerLevel level, ChunkPos centre, long key) {
        level.m_7726_().m_8387_(TICKET, centre, TICKET_RADIUS, key);
    }

    /** The site's middle is loaded: the descent will not make the server generate terrain under the crew. */
    static boolean ready(ServerLevel level, Vector3dc pos) {
        return ready(level, centre(pos));
    }

    static boolean ready(ServerLevel level, ChunkPos c) {
        ServerChunkCache chunks = level.m_7726_();
        for (int dx = -READY_RADIUS; dx <= READY_RADIUS; dx++) {
            for (int dz = -READY_RADIUS; dz <= READY_RADIUS; dz++) {
                if (chunks.m_7131_(c.f_45578_ + dx, c.f_45579_ + dz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * True while the decided descent of {@code ship} should still wait (site not loaded, time left); renews the ticket and
     * tells the players aboard every 2 seconds.
     */
    static boolean waiting(ServerLevel from, ServerLevel target, LoadedServerShip ship, LandingRecord.Pending pending, long now) {
        if (ready(target, pending.pos())) {
            return false;
        }
        long waited = now - pending.since();
        if (waited >= ShipsConfig.get(ShipsConfig.LANDING_PREP_SECONDS) * 20L) {
            LOG.warn("Bons Space Program [ships]: {} ({}): the landing site at {} {} in {} is still loading after {} s; descending anyway",
                    ship.getSlug(), ship.getId(), (int) Math.floor(pending.pos().x), (int) Math.floor(pending.pos().z),
                    pending.dimension().m_135782_(), waited / 20);
            return false;
        }
        if (waited % 20 == 0) {
            request(target, pending.pos(), ship.getId());
        }
        if (waited % 40 == 0) {
            Component text = Component.m_237110_("bons_space_program.message.landing.preparing",
                    new Object[] {bons.spaceprogram.logistics.StarSystems.planetName(pending.dimension())});
            for (ServerPlayer player : ShipTravel.playersAboard(ship, from)) {
                player.m_5661_(text, true);
            }
        }
        return true;
    }
}
