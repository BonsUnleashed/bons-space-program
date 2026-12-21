package bons.spaceprogram.logistics.cargo;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.mixin.ChunkSaveInvoker;
import bons.spaceprogram.logistics.mixin.EntitySectionsInvoker;
import bons.spaceprogram.logistics.mixin.ServerLevelEntitiesAccessor;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;

/**
 * 2.6.12 (space sweep 6 LG1): one cargo step (a delivery, a docking, a hand-off to a lander, a recovery chest, items
 * dropped) written to disk together: the chunks whose blocks took cargo (pad, chest), the chunks of the carriers that left
 * or took it (rocket, lander) and the ledger.
 *
 * <p>2.6.8 held a delivered shipment's chunk tickets until the level's next save, assuming the autosave writes the chunks
 * with the ledger and the entities. On this pack it does not: smoothchunk cancels the autosave's chunk pass and writes a
 * changed chunk about 300 s later or at its unload, while the ledger and the entity files are written at every autosave.
 * A hard crash in between lost a delivery (the ledger said delivered and the lander was gone, the pad was still empty on
 * disk) or doubled it (the pad was written, the launch site's entity file still held the rocket with its load). Each
 * piece is now written through the game's own calls (ChunkMap.save, the entity manager's per-chunk store, the ledger's
 * SavedData file), so the window shrinks to the save threads' queue.
 *
 * <p>All or nothing: a step is written only when every carrier chunk it names has its entities loaded. A lander that
 * just appeared usually stands in a chunk whose entities are still loading; that step waits (a tick at a time, at most
 * PENDING_TICKS) and is then written whole, because writing the rocket's chunk without the lander's would put "rocket
 * gone, no lander" on disk. A step that cannot be written (a hook missing, the wait over) is left to the regular saves,
 * as before 2.6.12.
 */
final class CargoCommit {
    private record Place(ServerLevel level, ChunkPos chunk) {
    }

    private record Pending(CargoCommit commit, long until) {
    }

    private static final int PENDING_TICKS = 600;
    private static final List<Pending> PENDING = new ArrayList<>();
    private static boolean warned;
    private final List<Place> blocks = new ArrayList<>();
    private final List<Place> entities = new ArrayList<>();

    /** The chunk of a block that took or gave cargo (a pad, a chest). */
    CargoCommit block(ServerLevel level, BlockPos pos) {
        add(blocks, level, new ChunkPos(pos));
        return this;
    }

    /** The chunk an entity is in now (a rocket just discarded, a lander just added or emptied, dropped items). */
    CargoCommit entity(Entity entity) {
        if (entity.m_9236_() instanceof ServerLevel level) {
            add(entities, level, entity.m_146902_());
        }
        return this;
    }

    /** An entity chunk by position (a carrier that is gone, found by its chunk ticket: CargoTickets.note). */
    CargoCommit entities(ServerLevel level, ChunkPos chunk) {
        add(entities, level, chunk);
        return this;
    }

    boolean isEmpty() {
        return blocks.isEmpty() && entities.isEmpty();
    }

    private static void add(List<Place> list, ServerLevel level, ChunkPos chunk) {
        for (Place p : list) {
            if (p.level() == level && p.chunk().equals(chunk)) {
                return;
            }
        }
        list.add(new Place(level, chunk));
    }

    /**
     * Server thread, after the carriers were discarded or added. True = written now. False = it waits for its carriers'
     * chunks (CargoCommit.tick writes it then) or a hook was missing; the caller then keeps the 2.6.8 ticket hold.
     */
    boolean write(MinecraftServer server) {
        if (isEmpty()) {
            return true;
        }
        if (!ready()) {
            PENDING.add(new Pending(this, server.m_129921_() + PENDING_TICKS));
            return false;
        }
        return flush(server);
    }

    /** Every noted carrier chunk has its entities loaded (its entity file can be written whole). */
    private boolean ready() {
        for (Place p : entities) {
            if (!p.level().m_143319_(p.chunk().m_45588_())) {
                return false;
            }
        }
        return true;
    }

    private boolean flush(MinecraftServer server) {
        boolean all = true;
        for (Place p : blocks) {
            LevelChunk chunk = p.level().m_7726_().m_7131_(p.chunk().f_45578_, p.chunk().f_45579_);
            if (chunk == null) {
                continue;   // not loaded any more: it was written as it unloaded
            }
            if (p.level().m_7726_().f_8325_ instanceof ChunkSaveInvoker saver) {
                saver.bsp_logistics$save(chunk);
            } else {
                warn("chunk");
                all = false;
            }
        }
        for (Place p : entities) {
            PersistentEntitySectionManager<Entity> manager = p.level() instanceof ServerLevelEntitiesAccessor a ? a.bsp_logistics$entityManager() : null;
            if (manager instanceof EntitySectionsInvoker store) {
                store.bsp_logistics$store(p.chunk().m_45588_(), e -> {
                });
            } else {
                warn("entity");
                all = false;
            }
        }
        return CargoLedger.get(server).writeNow(server) && all;
    }

    /** Each server tick (CargoTickets.tick): waiting steps whose carrier chunks have loaded are written. */
    static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        long now = server.m_129921_();
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.commit().ready()) {
                it.remove();
                p.commit().flush(server);
            } else if (now >= p.until()) {
                it.remove();
                Logistics.LOG.warn("Bons Space Program [logistics]: a cargo step was not written at once (its lander's chunk did not load "
                        + "within {} ticks); the regular saves write it", PENDING_TICKS);
            }
        }
    }

    static void clear() {
        PENDING.clear();
    }

    static void warn(String what) {
        if (!warned) {
            warned = true;
            Logistics.LOG.warn("Bons Space Program [logistics]: the cargo save hook ({}) is missing; cargo steps are written with the next save as before 2.6.12", what);
        }
    }
}
