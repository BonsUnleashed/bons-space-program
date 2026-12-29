package bons.spaceprogram.compat;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 2.14.1 (bug sweep T35): the chunks of wonders that {@link DhFarView} found stored in Distant Horizons exactly as they stand
 * there, each with the hash Distant Horizons had for it. As long as it has the same one, its far view is of the real chunk: land
 * it made itself, a store that was deleted and filled again, and a chunk somebody has changed since all have another. Saved with the
 * world (data/bons_space_program_far_land.dat in the dimension's folder), 12 bytes a chunk; only the server thread writes to it.
 */
final class FarLand extends SavedData {
    private static final String NAME = "bons_space_program_far_land";
    private final Map<Long, Integer> hashes = new ConcurrentHashMap<>();

    static FarLand get(ServerLevel level) {
        return level.m_8895_().m_164861_(FarLand::load, FarLand::new, NAME);   // getDataStorage().computeIfAbsent
    }

    private static FarLand load(CompoundTag tag) {
        FarLand land = new FarLand();
        long[] chunks = tag.m_128467_("chunks");                                // getLongArray
        int[] hashes = tag.m_128465_("hashes");                                 // getIntArray
        for (int i = 0; i < Math.min(chunks.length, hashes.length); i++) {
            land.hashes.put(chunks[i], hashes[i]);
        }
        return land;
    }

    @Override
    public CompoundTag m_7176_(CompoundTag tag) {                               // save
        long[] chunks = new long[this.hashes.size()];
        int[] values = new int[chunks.length];
        int n = 0;
        for (Map.Entry<Long, Integer> e : this.hashes.entrySet()) {
            chunks[n] = e.getKey();
            values[n++] = e.getValue();
        }
        tag.m_128388_("chunks", chunks);                                        // putLongArray
        tag.m_128385_("hashes", values);                                        // putIntArray
        return tag;
    }

    boolean is(ChunkPos chunk, int hash) {
        Integer known = this.hashes.get(chunk.m_45588_());
        return known != null && known == hash;
    }

    void learn(Map<ChunkPos, Integer> seen) {
        Map<Long, Integer> now = new HashMap<>();
        seen.forEach((chunk, hash) -> now.put(chunk.m_45588_(), hash));
        this.hashes.putAll(now);
        this.m_77762_();                                                        // setDirty
    }
}
