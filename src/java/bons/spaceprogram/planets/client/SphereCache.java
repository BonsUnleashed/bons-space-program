package bons.spaceprogram.planets.client;

import bons.spaceprogram.planets.RoundConfig;
import com.mojang.blaze3d.vertex.VertexBuffer;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Finished sphere buffers by content key, least recently used first. Render thread only.
 *
 * <p>Cosmic Horizons rebuilds every planet layer every frame and closes the previous buffer before building the next;
 * CubeBatchMixin keeps it from closing ours ({@link #owns}). Eviction skips buffers used during the last two seconds,
 * so a buffer handed to Cosmic Horizons this frame is never closed under it; the budget may be exceeded meanwhile.
 */
final class SphereCache {
    private static final long RECENT_NANOS = 2_000_000_000L;
    private static final Map<Long, Entry> BY_KEY = new LinkedHashMap<>(64, 0.75f, true);
    private static final Set<VertexBuffer> OWNED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static long vertices;
    private static long builds;
    private static long hits;

    private record Entry(VertexBuffer buffer, int vertices, long[] lastUse) {
    }

    private SphereCache() {
    }

    static VertexBuffer get(long key) {
        Entry e = BY_KEY.get(key);
        if (e == null) {
            return null;
        }
        if (e.buffer.m_231230_()) {
            // closed by someone else: forget it and rebuild
            BY_KEY.remove(key);
            OWNED.remove(e.buffer);
            vertices -= e.vertices;
            return null;
        }
        e.lastUse[0] = System.nanoTime();
        hits++;
        return e.buffer;
    }

    static void put(long key, VertexBuffer buffer, int count) {
        Entry old = BY_KEY.put(key, new Entry(buffer, count, new long[] {System.nanoTime()}));
        if (old != null) {
            release(old);
        }
        OWNED.add(buffer);
        vertices += count;
        builds++;
        trim();
    }

    static boolean owns(VertexBuffer buffer) {
        return buffer != null && OWNED.contains(buffer);
    }

    static void clear() {
        for (Entry e : BY_KEY.values()) {
            release(e);
        }
        BY_KEY.clear();
        OWNED.clear();
        vertices = 0;
    }

    static String stats() {
        return BY_KEY.size() + " spheres, " + vertices + " vertices, " + builds + " built, " + hits + " reused";
    }

    private static void trim() {
        long budget = RoundConfig.cacheVertices();
        if (vertices <= budget) {
            return;
        }
        long now = System.nanoTime();
        Iterator<Map.Entry<Long, Entry>> it = BY_KEY.entrySet().iterator();
        while (vertices > budget && it.hasNext()) {
            Entry e = it.next().getValue();
            if (now - e.lastUse[0] < RECENT_NANOS) {
                continue;
            }
            it.remove();
            release(e);
        }
    }

    private static void release(Entry e) {
        OWNED.remove(e.buffer);
        vertices -= e.vertices;
        e.buffer.close();
    }
}
