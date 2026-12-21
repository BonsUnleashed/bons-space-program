package bons.spaceprogram.ships.space;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * 2.6.11 (space sweep 6 F1): a group of ships jumps only to a world that holds every member's blocks. Valkyrien Skies
 * moves a ship to another world by copying its shipyard chunks with vanilla's ChunkSerializer, which drops every section
 * the target world does not have, so blocks at shipyard heights outside the target's build height are lost for good
 * (2.6.10 and before: a ship assembled in this pack's -64..735 overworld kept only its blocks below y 320 on any planet;
 * the rig: 19 of 70, a 27-block ship none). 2.6.11 makes the planets as tall as the overworld, so no ship built in this
 * pack meets this check; it guards against anything else (another overworld height, a datapack that shortens a world, a
 * ship built taller than a world). A refused group stays where it is; its crew is told (at most once a minute per ship).
 */
final class ShipFit {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** Ticks between two refusals told for the same ship. */
    private static final long TELL_EVERY = 20L * 60L;
    /** Ship id -> server tick of the last refusal told. */
    private static final Map<Long, Long> TOLD = new ConcurrentHashMap<>();

    private ShipFit() {
    }

    /** A member that does not fit: its shipyard blocks span y bottom..top, the target world holds y lo..hi. */
    record Misfit(LoadedServerShip ship, int bottom, int top, int lo, int hi) {
    }

    /** The first member whose shipyard blocks lie outside {@code to}'s build height, or null when all fit. */
    static Misfit misfit(List<LoadedServerShip> group, ServerLevel to) {
        int lo = to.m_141937_();
        int hi = to.m_151558_() - 1;
        for (LoadedServerShip ship : group) {
            AABBic yard = ship.getShipAABB();
            if (yard == null) {
                continue;   // no blocks: nothing to lose
            }
            // the shipyard box's max corner is exclusive (ShipsCommands prints maxY - 1 as the top block)
            int bottom = yard.minY();
            int top = yard.maxY() - 1;
            if (bottom < lo || top > hi) {
                return new Misfit(ship, bottom, top, lo, hi);
            }
        }
        return null;
    }

    /** Log the refusal and tell the players aboard {@code lead} in {@code from}, at most once a minute per ship. */
    static void refuse(ServerLevel from, ServerLevel to, LoadedServerShip lead, Misfit m) {
        long now = from.m_7654_().m_129921_();
        Long last = TOLD.get(lead.getId());
        if (last != null && now - last < TELL_EVERY) {
            return;
        }
        TOLD.put(lead.getId(), now);
        String member = m.ship().getId() == lead.getId() ? "" : " (its group's " + m.ship().getSlug() + " (" + m.ship().getId() + "))";
        LOG.warn("Bons Space Program [ships]: {} ({}) stays in {}: its blocks{} sit at shipyard y {}..{}, {} holds only y {}..{} and would cut them off",
                lead.getSlug(), lead.getId(), from.m_46472_().m_135782_(), member, m.bottom(), m.top(), to.m_46472_().m_135782_(), m.lo(), m.hi());
        Component text = Component.m_237110_("bons_space_program.message.ship_does_not_fit",
                new Object[] {String.valueOf(lead.getSlug()), bons.spaceprogram.logistics.StarSystems.planetName(to.m_46472_()), m.lo(), m.hi(),
                        m.bottom(), m.top()}).m_130940_(ChatFormatting.GOLD);
        for (ServerPlayer p : ShipTravel.playersAboard(lead, from)) {
            p.m_213846_(text);
        }
    }

    /** Server stop. */
    static void clear() {
        TOLD.clear();
    }
}
