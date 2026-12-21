package bons.spaceprogram.ships.space;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.QuartPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.11 (space sweep 6 F1): Cosmic Horizons' 13 planets are as tall as this pack's overworld (build top y 736, Mars from
 * y -192; data/cosmos/dimension_type), so ships built on Earth keep every block there (VsHeight, ShipFit). Their terrain
 * is unchanged: their noise settings keep their own heights. A chunk saved before has no sections above its old top
 * (y 320), and vanilla gives a section it did not find in the save the plains biome (LevelChunkSection(Registry)): the
 * sky over every old chunk would have plains' colours, fog, music and rain. mixin.PlanetChunkBiomeMixin hands each chunk
 * ChunkSerializer has read in a Cosmic Horizons world to fillAbove(): every section above the highest one saved with
 * biomes takes, column by column, the biome of that section's top layer, as if the old top went on upward. Nothing
 * else: blocks, light and heightmaps are vanilla's (it re-primes heightmaps of the wrong size; Tectonic silences that
 * warning pack-wide), and the chunk is saved at the new height the next time it is saved.
 */
public final class PlanetTops {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();
    private static final AtomicLong CHUNKS = new AtomicLong();

    private PlanetTops() {
    }

    /** ChunkSerializer.read's result in {@code level}, read from {@code tag} (any thread: the chunk is not published yet). */
    public static void fillAbove(ServerLevel level, CompoundTag tag, ProtoChunk returned) {
        if (returned == null || tag == null || !"cosmos".equals(level.m_46472_().m_135782_().m_135827_())) {
            return;
        }
        ChunkAccess chunk = returned instanceof ImposterProtoChunk imposter ? imposter.m_62768_() : returned;
        if (!chunk.m_6415_().m_62427_(ChunkStatus.f_62317_)) {
            return;   // before BIOMES: the biome step fills every section anyway
        }
        ListTag sections = tag.m_128437_("sections", 10);
        int top = Integer.MIN_VALUE;
        for (int i = 0; i < sections.size(); i++) {
            CompoundTag section = sections.m_128728_(i);
            if (section.m_128425_("biomes", 10)) {
                top = Math.max(top, section.m_128445_("Y"));
            }
        }
        int end = level.m_151561_();   // one past the top section
        if (top == Integer.MIN_VALUE || top >= end - 1) {
            return;   // nothing saved, or saved at this height already
        }
        LevelChunkSection[] array = chunk.m_7103_();
        int topIndex = level.m_151566_(top);
        if (topIndex < 0 || topIndex >= array.length) {
            return;
        }
        LevelChunkSection source = array[topIndex];
        BiomeResolver above = (x, y, z, sampler) -> source.m_204433_(x & 3, 3, z & 3);
        ChunkPos pos = chunk.m_7697_();
        int qx = QuartPos.m_175400_(pos.m_45604_());
        int qz = QuartPos.m_175400_(pos.m_45605_());
        int filled = 0;
        for (int y = top + 1; y < end; y++) {
            int index = level.m_151566_(y);
            if (index >= 0 && index < array.length) {
                array[index].m_280631_(above, null, qx, QuartPos.m_175404_(y), qz);
                filled++;
            }
        }
        if (filled == 0) {
            return;
        }
        chunk.m_8092_(true);
        long n = CHUNKS.incrementAndGet();
        String dim = level.m_46472_().m_135782_().toString();
        if (TOLD.add(dim)) {
            LOG.info("Bons Space Program [ships]: {} chunk {} {} was saved up to y {}; the {} sections above take the biomes of its top layer"
                    + " (once for each chunk saved before 2.6.11; {} so far this run, the first of this world)", dim, pos.f_45578_, pos.f_45579_,
                    (top + 1) * 16 - 1, filled, n);
        }
    }

    /** Old chunks given biomes above their old top since the game started. */
    public static long filledChunks() {
        return CHUNKS.get();
    }
}
