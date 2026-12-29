package bons.spaceprogram.wonders;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Keeps a finished wonder whole (2.11.0). A chunk's features may write into the eight chunks around it, so a lava pool or a
 * crystal spire of a chunk decorated later ended up inside a wonder next door (measured on Venus: lava between the planks
 * of the Brass Choir). While a chunk is decorated, the blocks its neighbours' wonders hold are refused to its features.
 * Its own chunk is left alone: there the wonder is placed after everything that could disturb it, and snow may still fall
 * on it. One guard per generation region, found at its first block; without a wonder near it is a field read per block.
 */
public final class WonderGuard {
    private static final WonderGuard NONE = new WonderGuard(List.of());

    private record Tile(BoundingBox box, WonderPiece piece) {
    }

    private final List<Tile> tiles;

    private WonderGuard(List<Tile> tiles) {
        this.tiles = tiles;
    }

    public boolean idle() {
        return tiles.isEmpty();
    }

    /** True when a wonder in a chunk round the region's centre has a block (or cleared air) of its own at this position. */
    public boolean holds(BlockPos pos) {
        for (Tile t : tiles) {
            if (t.box.m_71051_(pos)) {
                return t.piece.owns(pos.m_123341_(), pos.m_123342_(), pos.m_123343_());
            }
        }
        return false;
    }

    public static WonderGuard of(WorldGenRegion region) {
        try {
            return find(region);
        } catch (RuntimeException e) {                // Distant Horizons' own regions hold fewer chunks
            return NONE;
        }
    }

    private static WonderGuard find(WorldGenRegion region) {
        ChunkPos centre = region.m_143488_();
        List<Tile> out = null;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                int cx = centre.f_45578_ + dx;
                int cz = centre.f_45579_ + dz;
                ChunkAccess chunk = region.m_6522_(cx, cz, ChunkStatus.f_62316_, false);
                if (chunk == null) {
                    continue;
                }
                for (Map.Entry<Structure, LongSet> e : chunk.m_62769_().entrySet()) {
                    if (!(e.getKey() instanceof WonderStructure)) {
                        continue;
                    }
                    for (LongIterator it = e.getValue().iterator(); it.hasNext(); ) {
                        long at = it.nextLong();
                        int sx = ChunkPos.m_45592_(at);
                        int sz = ChunkPos.m_45602_(at);
                        if (Math.abs(sx - centre.f_45578_) > 8 || Math.abs(sz - centre.f_45579_) > 8) {
                            continue;
                        }
                        ChunkAccess home = region.m_6522_(sx, sz, ChunkStatus.f_62315_, false);
                        StructureStart start = home == null ? null : home.m_213652_(e.getKey());
                        if (start == null || !start.m_73603_()) {
                            continue;
                        }
                        for (StructurePiece p : start.m_73602_()) {
                            BoundingBox b = p.m_73547_();
                            if (p instanceof WonderPiece w && b.m_162395_() >> 4 == cx && b.m_162398_() >> 4 == cz) {
                                if (out == null) {
                                    out = new ArrayList<>();
                                }
                                WonderModel.of(region.m_6018_().m_7654_().m_177941_(), w.wonder());
                                out.add(new Tile(b, w));
                            }
                        }
                    }
                }
            }
        }
        return out == null ? NONE : new WonderGuard(out);
    }
}