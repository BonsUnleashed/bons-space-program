package bons.spaceprogram.logistics.cargo;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.world.ForgeChunkManager;

/**
 * Forge chunk tickets for cargo flights: the landing chunk while a cargo lander comes down, and an unmanned rocket's
 * chunk from countdown to delivery. Forge-forced chunks also keep a level without players ticking its entities
 * (Forge patches ServerLevel.tick to ask ForgeChunkManager.hasForcedChunks), which a plain region ticket would not.
 * Every ticket ends on delivery or after cargo.forced_chunk_ticks. Forge saves the tickets with the world: after a
 * restart those of shipments still under way (the ledger names their rocket or lander as the current carrier) are kept
 * with a fresh forced_chunk_ticks window, so a nightly restart does not freeze cargo in the sky (2.1.0); any other old
 * ticket is dropped.
 */
public final class CargoTickets {
    private record Ticket(ResourceKey<Level> level, ChunkPos chunk, long until) {
    }

    private static final Map<UUID, Ticket> ACTIVE = new ConcurrentHashMap<>();
    /** 2.6.8 (space sweep 5 review W3): delivered shipments' tickets, held until their level's next save (releaseAfterSave). */
    private static final Map<UUID, Ticket> AFTER_SAVE = new ConcurrentHashMap<>();

    private CargoTickets() {
    }

    public static void force(ServerLevel level, UUID owner, ChunkPos chunk, int ticks) {
        Ticket old = ACTIVE.remove(owner);
        if (old != null) {
            ServerLevel l = level.m_7654_().m_129880_(old.level());
            if (l != null) {
                ForgeChunkManager.forceChunk(l, Logistics.MOD_ID, owner, old.chunk().f_45578_, old.chunk().f_45579_, false, true);
            }
        }
        // false = this owner already held that chunk: it is still ours to release
        ForgeChunkManager.forceChunk(level, Logistics.MOD_ID, owner, chunk.f_45578_, chunk.f_45579_, true, true);
        ACTIVE.put(owner, new Ticket(level.m_46472_(), chunk, level.m_7654_().m_129921_() + (long) ticks));
    }

    public static void release(MinecraftServer server, UUID owner) {
        Ticket t = ACTIVE.remove(owner);
        if (t != null) {
            ServerLevel l = server.m_129880_(t.level());
            if (l != null) {
                ForgeChunkManager.forceChunk(l, Logistics.MOD_ID, owner, t.chunk().f_45578_, t.chunk().f_45579_, false, true);
            }
        }
    }

    /**
     * 2.6.8 (W3): a delivered shipment's ticket ends at its level's next save (LevelEvent.Save: the level data, the ledger
     * of the overworld's earlier pass, and the chunks are written by then), so the carrier's chunk, the destination and the
     * ledger reach the disk in the same save. Out of the time-out (a delivered shipment is not "paused").
     */
    public static void releaseAfterSave(MinecraftServer server, UUID owner) {
        Ticket t = ACTIVE.remove(owner);
        if (t != null) {
            AFTER_SAVE.put(owner, t);
        }
    }

    /** LevelEvent.Save of {@code level}: the delivered tickets of that level end now. */
    public static void saved(ServerLevel level) {
        if (AFTER_SAVE.isEmpty()) {
            return;
        }
        for (Iterator<Map.Entry<UUID, Ticket>> it = AFTER_SAVE.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Ticket> e = it.next();
            if (e.getValue().level() == level.m_46472_()) {
                it.remove();
                ForgeChunkManager.forceChunk(level, Logistics.MOD_ID, e.getKey(), e.getValue().chunk().f_45578_,
                        e.getValue().chunk().f_45579_, false, true);
            }
        }
    }

    public static void tick(MinecraftServer server) {
        CargoCommit.tick(server);   // 2.6.12 (space sweep 6 LG1): cargo steps waiting for a lander's chunk
        if (ACTIVE.isEmpty() || server.m_129921_() % 100 != 0) {
            return;
        }
        long now = server.m_129921_();
        List<UUID> expired = new ArrayList<>();
        for (Iterator<Map.Entry<UUID, Ticket>> it = ACTIVE.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Ticket> e = it.next();
            if (e.getValue().until() <= now) {
                expired.add(e.getKey());
            }
        }
        for (UUID id : expired) {
            Logistics.LOG.info("Bons Space Program [logistics]: cargo chunk ticket {} timed out", id);
            CargoLedger.get(server).paused(server, id, "chunk ticket expired; resumes when loaded");
            release(server, id);
        }
    }

    public static void clear() {
        ACTIVE.clear();
        AFTER_SAVE.clear();
        CargoCommit.clear();
    }

    /** 2.6.12 (space sweep 6 LG1): the chunk owner's ticket holds, added to commit as a carrier chunk (a rocket after its hand-off). */
    static void note(CargoCommit commit, MinecraftServer server, UUID owner) {
        Ticket t = ACTIVE.get(owner);
        if (t == null) {
            t = AFTER_SAVE.get(owner);
        }
        ServerLevel l = t == null ? null : server.m_129880_(t.level());
        if (l != null) {
            commit.entities(l, t.chunk());
        }
    }

    public static int count() {
        return ACTIVE.size();
    }

    /** True while this rocket or lander holds a cargo chunk ticket (diagnostics, test fixtures). */
    public static boolean holds(UUID owner) {
        return ACTIVE.containsKey(owner);
    }

    /**
     * ForgeChunkManager load callback, once per level at server start: the saved ticket of a shipment still under way is
     * kept (one ticking chunk per owner, as force() holds it) and counted again from now; every other one is stale.
     */
    public static void validate(ServerLevel level, ForgeChunkManager.TicketHelper helper) {
        MinecraftServer server = level.m_7654_();
        CargoLedger ledger = CargoLedger.get(server);
        int kept = 0;
        int dropped = 0;
        for (Map.Entry<UUID, Pair<LongSet, LongSet>> e : new ArrayList<>(helper.getEntityTickets().entrySet())) {
            UUID id = e.getKey();
            LongSet ticking = e.getValue().getSecond();
            if (SpaceConfig.cargo() && !ticking.isEmpty() && ledger.inFlight(id)) {
                long chunk = ticking.iterator().nextLong();
                for (long c : new LongArrayList(e.getValue().getFirst())) {
                    helper.removeTicket(id, c, false);
                }
                for (long c : new LongArrayList(ticking)) {
                    if (c != chunk) {
                        helper.removeTicket(id, c, true);
                    }
                }
                ACTIVE.put(id, new Ticket(level.m_46472_(), new ChunkPos(chunk), server.m_129921_() + (long) SpaceConfig.cargoForcedTicks()));
                kept++;
            } else {
                helper.removeAllTickets(id);
                ledger.paused(server, id, "restart; resumes when loaded");
                dropped++;
            }
        }
        if (kept > 0 || dropped > 0) {
            Logistics.LOG.info("Bons Space Program [logistics]: {} cargo chunk ticket(s) kept for shipments under way, {} stale one(s) dropped in {}",
                    kept, dropped, level.m_46472_().m_135782_());
        }
    }
}
