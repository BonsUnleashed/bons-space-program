package bons.spaceprogram.compat;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.wonders.FarView;
import bons.spaceprogram.wonders.Wonders;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.core.api.internal.chunkUpdating.ChunkUpdateData;
import com.seibel.distanthorizons.core.api.internal.chunkUpdating.ChunkUpdateQueueManager;
import com.seibel.distanthorizons.core.api.internal.chunkUpdating.WorldChunkUpdateManager;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector;
import com.seibel.distanthorizons.core.file.fullDatafile.V2.FullDataUpdaterV2;
import com.seibel.distanthorizons.core.level.AbstractDhServerLevel;
import com.seibel.distanthorizons.core.level.IDhLevel;
import com.seibel.distanthorizons.core.multiplayer.fullData.FullDataPayload;
import com.seibel.distanthorizons.core.multiplayer.server.ServerPlayerState;
import com.seibel.distanthorizons.core.multiplayer.server.ServerPlayerStateManager;
import com.seibel.distanthorizons.core.network.messages.fullData.FullDataPartialUpdateMessage;
import com.seibel.distanthorizons.core.pos.DhChunkPos;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.sql.repo.FullDataSourceV2Repo;
import com.seibel.distanthorizons.core.util.threading.PositionalLockProvider;
import com.seibel.distanthorizons.core.wrapperInterfaces.IWrapperFactory;
import com.seibel.distanthorizons.core.wrapperInterfaces.chunk.IChunkWrapper;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 2.13.0: Distant Horizons as the {@link FarView} of the wonders. Its server levels keep the far terrain in sections of 64 x
 * 64 blocks; a loaded chunk is stored there by Distant Horizons itself. Asked here: is a chunk stored as a real chunk
 * (generation step LIGHT and, since 2.14.0, by the hash kept for it: the terrain Distant Horizons makes itself is marked LIGHT
 * too, and it has no wonders in it), and: send these sections to this player, in the message Distant Horizons uses for a chunk
 * that changed. That message is normally held back beyond the update distance;
 * the receiving side takes it for any place of the level it is in and stores it. Internal classes, checked with 3.3.2 and 3.5.0
 * (Upstream.ONLY_IN); filled by DhFarViewMixin.
 *
 * <p>2.14.1 (bug sweep T35): 3.3.2 has a hash for real chunks only, 3.5.0 also for the terrain it makes itself. So that there is one
 * is no answer any more: it has to be the hash of the chunk as it stands there, compared while the chunk is loaded and
 * remembered in {@link FarLand}.
 */
public final class DhFarView implements FarView {
    private static final DhFarView INSTANCE = new DhFarView();
    /** A section of 64 x 64 blocks, one column per block. */
    private static final byte SECTION = 6;
    /** So many times doubled the coarsest one that counts as land: 4096 blocks wide, columns of 64. */
    private static final int COARSEST = 6;

    private record Open(AbstractDhServerLevel level, ServerPlayerStateManager players) {
    }

    private static final Map<ResourceKey<Level>, Open> OPEN = new ConcurrentHashMap<>();
    /**
     * One thread for every look into the store: Distant Horizons keeps a connection to it open for every thread that ever read from it.
     * Named as its own are ("DH-"): 3.5.0 warns of stutters when a thread with another name works out the height maps of a chunk.
     */
    private static final ExecutorService READER = Executors.newSingleThreadExecutor(work -> {
        Thread t = new Thread(work, "DH-Bons Space Program far land");
        t.setDaemon(true);
        return t;
    });

    private DhFarView() {
    }

    public static void opened(Object dhLevel, Object players) {
        AbstractDhServerLevel level = (AbstractDhServerLevel) dhLevel;
        if (level.getServerLevelWrapper().getWrappedMcObject() instanceof ServerLevel mc) {
            OPEN.put(mc.m_46472_(), new Open(level, (ServerPlayerStateManager) players));
            Wonders.farView(INSTANCE);
        }
    }

    public static void closed(Object dhLevel) {
        OPEN.values().removeIf(o -> o.level() == dhLevel);
    }

    @Override
    public boolean open(ServerLevel level) {
        return OPEN.containsKey(level.m_46472_());
    }

    private static boolean host(ServerPlayer player) {
        return player.f_8924_.m_7779_(player.m_36316_());
    }

    private static ServerPlayerState state(Open open, ServerPlayer player) {
        for (ServerPlayerState s : open.players().getReadyPlayers()) {
            if (s.getServerPlayer().getWrappedMcObject() == player) {
                return s;
            }
        }
        return null;
    }

    @Override
    public boolean sees(ServerLevel level, ServerPlayer player) {
        if (host(player)) {                                    // singleplayer: this game draws from the server's own store
            return true;
        }
        Open open = OPEN.get(level.m_46472_());
        ServerPlayerState state = open == null ? null : state(open, player);
        return state != null && state.sessionConfig.isRealTimeUpdatesEnabled();
    }

    private static Map<Long, List<ChunkPos>> sections(Collection<ChunkPos> chunks) {
        Map<Long, List<ChunkPos>> out = new HashMap<>();
        for (ChunkPos c : chunks) {
            out.computeIfAbsent(DhSectionPos.encode(SECTION, Math.floorDiv(c.f_45578_, 4), Math.floorDiv(c.f_45579_, 4)), k -> new ArrayList<>()).add(c);
        }
        return out;
    }

    @Override
    public CompletableFuture<List<ChunkPos>> missing(ServerLevel level, Collection<ChunkPos> chunks) {
        Open open = OPEN.get(level.m_46472_());
        if (open == null) {
            return CompletableFuture.completedFuture(List.copyOf(chunks));
        }
        Look look = new Look(level, open.level(), FarLand.get(level), new HashMap<>(), new ConcurrentHashMap<>());
        for (ChunkPos c : chunks) {
            LevelChunk chunk = level.m_7726_().m_7131_(c.f_45578_, c.f_45579_);
            if (chunk != null) {
                look.loaded().put(c, chunk);
            }
        }
        CompletableFuture<List<ChunkPos>> all = CompletableFuture.completedFuture(List.of());
        for (Map.Entry<Long, List<ChunkPos>> e : sections(chunks).entrySet()) {
            all = all.thenCombine(open.level().getFullDataProvider().getAsync(e.getKey()).thenApplyAsync(data -> unreal(look, data, e.getValue()), READER), (a, b) -> {
                List<ChunkPos> both = new ArrayList<>(a);
                both.addAll(b);
                return both;
            });
        }
        return all.whenComplete((missing, error) -> {
            if (!look.learned().isEmpty()) {
                level.m_7654_().execute(() -> look.known().learn(look.learned()));
            }
        });
    }

    /** One question: the chunks that are loaded, and what comes out of comparing them. */
    private record Look(ServerLevel level, AbstractDhServerLevel far, FarLand known, Map<ChunkPos, LevelChunk> loaded, Map<ChunkPos, Integer> learned) {
    }

    private static List<ChunkPos> unreal(Look look, FullDataSourceV2 data, List<ChunkPos> chunks) {
        if (data == null) {
            return chunks;
        }
        try (data) {
            return chunks.stream().filter(c -> !finished(data, c) || !real(look, c)).toList();
        }
    }

    /** T35: its hash is that of the chunk that stands there, by a look at the chunk or by what an earlier look has found. */
    private static boolean real(Look look, ChunkPos c) {
        if (Config.Common.LodBuilding.disableUnchangedChunkCheck.get()) {        // Distant Horizons keeps none then
            return true;
        }
        int stored = look.far().getChunkHash(new DhChunkPos(c.f_45578_, c.f_45579_));
        if (stored == 0) {
            return false;
        }
        if (look.known().is(c, stored)) {                       // also when it has changed a moment ago (a lamp that blinks): it was the real one
            return true;
        }
        LevelChunk chunk = look.loaded().get(c);
        if (chunk == null) {
            return false;
        }
        IChunkWrapper wrapper = SingletonInjector.INSTANCE.get(IWrapperFactory.class).createChunkWrapper(new Object[] {chunk, look.level()});
        wrapper.createDhHeightMaps();
        if (wrapper.getBlockBiomeHashCode() != stored) {
            return false;
        }
        look.learned().put(c, stored);
        return true;
    }

    private static boolean finished(FullDataSourceV2 data, ChunkPos c) {
        int x = Math.floorMod(c.f_45578_, 4) * 16;
        int z = Math.floorMod(c.f_45579_, 4) * 16;
        for (int i = 0; i < 256; i += 85) {                     // its four corners' worth: a chunk is stored whole
            if (data.columnGenerationSteps.getByte(FullDataSourceV2.relativePosToIndex(x + (i & 15), z + (i >> 4))) < EDhApiWorldGenerationStep.LIGHT.value) {
                return false;
            }
        }
        return true;
    }

    /**
     * 2.14.0: Distant Horizons drops a chunk that loads while its own land maker works there or up to 8 chunks beside it, and for
     * 5 s after that (its ignore list): it was never stored, and the wonder waited for it in vain. So the chunk is put into the
     * second of its two queues, behind that list and behind the check for unchanged chunks; lighting, storage and hash follow as
     * for every chunk. The neighbours go where it looks for them to light the edges.
     */
    @Override
    public void offer(ServerLevel level, Collection<ChunkPos> chunks) {
        Open open = OPEN.get(level.m_46472_());
        ChunkUpdateQueueManager queue = open == null ? null : WorldChunkUpdateManager.INSTANCE.getByLevelWrapper(open.level().getServerLevelWrapper());
        if (queue == null) {
            return;
        }
        Map<ChunkPos, LevelChunk> near = new HashMap<>();
        for (ChunkPos c : chunks) {
            for (int i = 0; i < 9; i++) {
                near.computeIfAbsent(new ChunkPos(c.f_45578_ + i % 3 - 1, c.f_45579_ + i / 3 - 1), p -> level.m_7726_().m_7131_(p.f_45578_, p.f_45579_));
            }
        }
        List<ChunkPos> wanted = List.copyOf(chunks);
        READER.execute(() -> {
            try {
                IWrapperFactory factory = SingletonInjector.INSTANCE.get(IWrapperFactory.class);
                Map<ChunkPos, IChunkWrapper> made = new HashMap<>();
                near.forEach((pos, chunk) -> {
                    IChunkWrapper wrapper = factory.createChunkWrapper(new Object[] {chunk, level});
                    wrapper.createDhHeightMaps();
                    queue.queuedChunkWrapperByChunkPos.put(wrapper.getChunkPos(), wrapper);
                    made.put(pos, wrapper);
                });
                for (ChunkPos c : wanted) {
                    IChunkWrapper wrapper = made.get(c);
                    if (wrapper != null) {
                        queue.addItemToUpdateQueue(wrapper.getChunkPos(), new ChunkUpdateData(wrapper, open.level()));
                    }
                }
            } catch (RuntimeException e) {                      // asked again in a few seconds
                BonsSpaceProgram.LOG.debug("Bons Space Program [wonders]: {} chunks not handed to Distant Horizons", wanted.size(), e);
            }
        });
    }

    /**
     * 2.14.0 (land first): Distant Horizons makes the land far away in coarse sections first and in finer ones later, so any
     * size counts, up to columns of 64 blocks. A finer section put together from a coarse one is marked below EMPTY; the coarse one
     * itself then answers. Only the generation steps are read, 4 KB a section.
     */
    @Override
    public CompletableFuture<Boolean> land(ServerLevel level, List<ChunkPos> chunks) {
        Open open = OPEN.get(level.m_46472_());
        if (open == null) {
            return CompletableFuture.completedFuture(false);
        }
        FullDataSourceV2Repo store = open.level().getFullDataProvider().repo;
        return CompletableFuture.supplyAsync(() -> {
            Map<Long, ByteArrayList> read = new HashMap<>();
            for (ChunkPos c : chunks) {
                if (!land(store, read, c.f_45578_ * 16 + 8, c.f_45579_ * 16 + 8)) {
                    return false;
                }
            }
            return true;
        }, READER);
    }

    private static boolean land(FullDataSourceV2Repo store, Map<Long, ByteArrayList> read, int x, int z) {
        for (int d = 0; d <= COARSEST; d++) {
            int width = 64 << d;
            ByteArrayList steps = read.computeIfAbsent(DhSectionPos.encode((byte) (SECTION + d), Math.floorDiv(x, width), Math.floorDiv(z, width)), pos -> {
                ByteArrayList out = new ByteArrayList();
                store.getColumnGenerationStepForPos(pos, out);     // stays empty where nothing is stored
                return out;
            });
            if (!steps.isEmpty() && steps.getByte(FullDataSourceV2.relativePosToIndex(Math.floorMod(x, width) >> d, Math.floorMod(z, width) >> d))
                    > EDhApiWorldGenerationStep.EMPTY.value) {
                return true;
            }
        }
        return false;
    }

    /** Distant Horizons writes a section under a lock of its own; null: not found, the look and the write below are two steps then. */
    private static final Field LOCKS = locks();

    private static Field locks() {
        try {
            Field f = FullDataUpdaterV2.class.getDeclaredField("updateLockProvider");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            BonsSpaceProgram.LOG.debug("Bons Space Program [compat]: Distant Horizons' section locks not found", e);
            return null;
        }
    }

    /**
     * 2.14.0 (bug sweep T22), DhRealLandMixin: land that Distant Horizons has made itself goes into the store of a server level. A
     * column that is there as finished (step LIGHT) keeps what it has: a real chunk, or the same land. Its land maker is only sent
     * for a section when something in it is missing, and that is what it fills. A client's far land comes from its server and is
     * taken over whole.
     */
    public static void land(IDhLevel level, FullDataSourceV2Repo store, FullDataUpdaterV2 updater, FullDataSourceV2 land) {
        ReentrantLock lock = null;
        try {
            if (level instanceof AbstractDhServerLevel) {
                lock = LOCKS == null ? null : ((PositionalLockProvider) LOCKS.get(updater)).getLock(land.getPos());
                if (lock != null) {
                    lock.lock();
                }
                ByteArrayList there = new ByteArrayList();
                store.getColumnGenerationStepForPos(land.getPos(), there);   // stays empty where nothing is stored
                for (int i = 0; i < there.size(); i++) {
                    if (there.getByte(i) >= EDhApiWorldGenerationStep.LIGHT.value) {
                        land.columnGenerationSteps.set(i, EDhApiWorldGenerationStep.EMPTY.value);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {        // stored as before
            BonsSpaceProgram.LOG.debug("Bons Space Program [compat]: stored land not looked at", e);
        }
        try {
            updater.updateDataSource(land);
        } finally {
            if (lock != null) {
                lock.unlock();
            }
        }
    }

    @Override
    public void send(ServerLevel level, ServerPlayer player, Collection<ChunkPos> chunks) {
        Open open = OPEN.get(level.m_46472_());
        if (open == null || host(player)) {
            return;
        }
        ServerPlayerState state = state(open, player);
        if (state == null) {
            return;
        }
        AbstractDhServerLevel dh = open.level();
        for (long pos : sections(chunks).keySet()) {
            dh.getFullDataProvider().getAsync(pos).thenAccept(data -> {
                if (data == null) {
                    return;
                }
                try (data) {
                    // 2.14.0 (bug sweep T8): "still to be added to the coarser sections". The server has done that for its own
                    // store by now, so the mark is off in what was read; sent like that, the client put the section away and
                    // never added it to the coarse ones it draws from a distance: in space nothing came up at all.
                    data.applyToParent = true;
                    FullDataPayload payload =new FullDataPayload(data, dh.beaconBeamRepo.getAllBeamsForPos(pos));
                    state.fullDataPayloadSender.sendInChunks(payload,
                            () -> state.networkSession.sendMessage(new FullDataPartialUpdateMessage(dh.getServerLevelWrapper(), payload)));
                }
            });
        }
    }
}
