package bons.spaceprogram.wonders;

import bons.spaceprogram.BonsSpaceProgram;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * One 16 x 16 tile of a wonder (2.11.0). The tile grid lies on the chunk grid, so a piece is placed once, by its own chunk.
 * On a planet the terrain is first brought to the wonder: under the footprint it is levelled at the wonder's ground layer,
 * around it a slope of about one block per block meets the land, in the land's own top block and rock.
 */
public final class WonderPiece extends StructurePiece {
    private static final int FLAGS = 2 | 16;          // like structure templates, without neighbour shape updates
    private static final int SKIRT = 12;

    private final String wonder;
    private final Rotation rotation;
    /** The wonder's lowest corner in the world, after rotation. */
    private final int ox;
    private final int oy;
    private final int oz;
    private final int tileX;
    private final int tileZ;

    WonderPiece(String wonder, Rotation rotation, int ox, int oy, int oz, int tileX, int tileZ, BoundingBox box) {
        super(Wonders.PIECE.get(), 0, box);
        this.wonder = wonder;
        this.rotation = rotation;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.tileX = tileX;
        this.tileZ = tileZ;
    }

    /** Loaded from a saved structure start. */
    public WonderPiece(CompoundTag tag) {
        super(Wonders.PIECE.get(), tag);
        this.wonder = tag.m_128461_("Wonder");
        this.rotation = Rotation.values()[tag.m_128451_("Turn") & 3];
        this.ox = tag.m_128451_("OX");
        this.oy = tag.m_128451_("OY");
        this.oz = tag.m_128451_("OZ");
        this.tileX = tag.m_128451_("TX");
        this.tileZ = tag.m_128451_("TZ");
    }

    String wonder() {
        return wonder;
    }

    Rotation turn() {
        return rotation;
    }

    BlockPos origin() {
        return new BlockPos(ox, oy, oz);
    }

    /** Which cells of this tile the model fills, unpacked once a neighbour's feature reaches for the tile (see WonderGuard). */
    private volatile java.util.BitSet filled;

    /** Whether the wonder has a block or cleared air of its own at this world position (inside this piece's box). */
    boolean owns(int x, int y, int z) {
        java.util.BitSet set = filled;
        WonderModel model = WonderModel.cached(wonder);
        if (model == null || model.missing()) {
            return false;
        }
        WonderModel.Tile tile = model.tile(tileX, tileZ);
        if (tile == null) {
            return false;
        }
        if (set == null) {
            short[] cells = WonderModel.unpack(tile);
            set = new java.util.BitSet(cells.length);
            for (int i = 0; i < cells.length; i++) {
                if (cells[i] != 0) {
                    set.set(i);
                }
            }
            filled = set;
        }
        int my = y - oy - tile.y0();
        if (my < 0 || y - oy > tile.y1()) {
            return false;
        }
        int mx = Turn.backX(rotation, x - ox, z - oz, model.width, model.depth) - tileX * 16;
        int mz = Turn.backZ(rotation, x - ox, z - oz, model.width, model.depth) - tileZ * 16;
        return mx >= 0 && mx < 16 && mz >= 0 && mz < 16 && set.get(my * 256 + mz * 16 + mx);
    }

    @Override
    protected void m_183620_(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.m_128359_("Wonder", wonder);
        tag.m_128405_("Turn", rotation.ordinal());
        tag.m_128405_("OX", ox);
        tag.m_128405_("OY", oy);
        tag.m_128405_("OZ", oz);
        tag.m_128405_("TX", tileX);
        tag.m_128405_("TZ", tileZ);
    }

    @Override
    public void m_213694_(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                          BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        BoundingBox b = this.f_73383_;
        if (chunkBox.m_162395_() > b.m_162395_() || chunkBox.m_162399_() < b.m_162399_()
                || chunkBox.m_162398_() > b.m_162398_() || chunkBox.m_162401_() < b.m_162401_()) {
            return;                                   // not this piece's chunk
        }
        long start = System.nanoTime();
        WonderModel model = WonderModel.of(level.m_6018_().m_7654_().m_177941_(), wonder);
        if (model.missing()) {
            return;
        }
        WonderModel.Tile tile = model.tile(tileX, tileZ);
        short[] cells = tile == null ? new short[0] : WonderModel.unpack(tile);
        int y0 = tile == null ? 0 : tile.y0();
        int y1 = tile == null ? -1 : tile.y1();
        // world column of every model column of this tile
        int[] wx = new int[256];
        int[] wz = new int[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int mx = tileX * 16 + x;
                int mz = tileZ * 16 + z;
                wx[z * 16 + x] = ox + Turn.x(rotation, mx, mz, model.width, model.depth);
                wz[z * 16 + x] = oz + Turn.z(rotation, mx, mz, model.width, model.depth);
            }
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        if (model.skirt != null) {
            shape(level, model, cells, y0, y1, wx, wz, pos);
        }
        int placed = 0;
        int lowest = level.m_141937_();
        int highest = level.m_151558_() - 1;
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == 0) {
                continue;
            }
            int y = oy + y0 + (i >> 8);
            if (y < lowest || y > highest) {
                continue;
            }
            pos.m_122178_(wx[i & 255], y, wz[i & 255]);
            BlockState state = model.state(rotation, cells[i]);
            if (state.m_60795_() && level.m_8055_(pos).m_60795_()) {
                continue;
            }
            level.m_7731_(pos, state, FLAGS);
            placed++;
        }
        if (tile != null) {
            for (CompoundTag t : tile.blockEntities()) {
                blockEntity(level, model, t, random);
            }
            for (CompoundTag t : tile.entities()) {
                entity(level, model, t);
            }
        }
        Wonders.counted(placed, System.nanoTime() - start);
    }

    private void blockEntity(WorldGenLevel level, WonderModel model, CompoundTag t, RandomSource random) {
        int x = t.m_128451_("x");
        int z = t.m_128451_("z");
        BlockPos at = new BlockPos(ox + Turn.x(rotation, x, z, model.width, model.depth), oy + t.m_128451_("y"),
                oz + Turn.z(rotation, x, z, model.width, model.depth));
        BlockEntity entity = level.m_7702_(at);
        if (entity == null) {
            return;
        }
        CompoundTag nbt = t.m_128469_("nbt").m_6426_();
        nbt.m_128405_("x", at.m_123341_());
        nbt.m_128405_("y", at.m_123342_());
        nbt.m_128405_("z", at.m_123343_());
        if (nbt.m_128441_("LootTable")) {
            nbt.m_128356_("LootTableSeed", random.m_188505_());
        }
        entity.m_142466_(nbt);
    }

    private void entity(WorldGenLevel level, WonderModel model, CompoundTag t) {
        double x = t.m_128459_("x");
        double z = t.m_128459_("z");
        double px = ox + Turn.px(rotation, x, z, model.width, model.depth);
        double py = oy + t.m_128459_("y");
        double pz = oz + Turn.pz(rotation, x, z, model.width, model.depth);
        try {
            Optional<Entity> made = EntityType.m_20642_(t.m_128469_("nbt").m_6426_(), level.m_6018_());
            made.ifPresent(e -> {
                e.m_7678_(px, py, pz, e.m_7890_(rotation), e.m_146909_());
                level.m_47205_(e);
            });
        } catch (RuntimeException e) {
            BonsSpaceProgram.LOG.warn("Bons Space Program [wonders]: an entity of {} could not be placed: {}", wonder, e.toString());
        }
    }

    // ---------------------------------------------------------------- terrain

    private void shape(WorldGenLevel level, WonderModel model, short[] cells, int y0, int y1, int[] wx, int[] wz, BlockPos.MutableBlockPos pos) {
        int ground = oy + model.ground;
        int bottom = level.m_141937_() + 1;
        for (int i = 0; i < 256; i++) {
            int s = model.skirt[(tileZ * 16 + (i >> 4) + 16) * (model.width + 32) + tileX * 16 + (i & 15) + 16];
            if (s > SKIRT) {
                continue;
            }
            int x = wx[i];
            int z = wz[i];
            // the slope wanders a little so it does not read as a stamp
            double wander = (Math.sin(x * 0.23 + z * 0.11) + Math.sin(z * 0.29 - x * 0.13)) * s * 0.12;
            int high = ground + (s == 0 ? 0 : (int) Math.round(s * 0.9 + wander));
            int low = ground - (s == 0 ? 0 : (int) Math.round(s * 0.9 - wander));
            int top = level.m_6924_(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            int land = top;
            while (land > bottom && !solid(level, pos.m_122178_(x, land, z))) {
                land--;
            }
            BlockState soil = natural(level, pos.m_122178_(x, land, z), Blocks.f_50069_.m_49966_());
            BlockState rock = natural(level, pos.m_122178_(x, Math.max(bottom, land - 6), z), soil);
            if (land > high) {
                for (int y = high + 1; y <= top; y++) {
                    if (cell(cells, y - oy, y0, y1, i) == 0 && !level.m_8055_(pos.m_122178_(x, y, z)).m_60795_()) {
                        level.m_7731_(pos, Blocks.f_50016_.m_49966_(), FLAGS);
                    }
                }
                if (cell(cells, high - oy, y0, y1, i) == 0 && solid(level, pos.m_122178_(x, high, z))) {
                    level.m_7731_(pos, soil, FLAGS);
                }
            } else {
                if (s == 0) {                         // plants, snow and boulders' overhangs standing in the wonder
                    for (int y = Math.max(land, ground) + 1; y <= top; y++) {
                        if (cell(cells, y - oy, y0, y1, i) == 0 && !level.m_8055_(pos.m_122178_(x, y, z)).m_60795_()) {
                            level.m_7731_(pos, Blocks.f_50016_.m_49966_(), FLAGS);
                        }
                    }
                }
                if (land < low) {
                    int from = Math.max(land + 1, Math.max(bottom, low - model.footing - SKIRT));
                    for (int y = low; y >= from; y--) {
                        if (cell(cells, y - oy, y0, y1, i) == 0) {
                            level.m_7731_(pos.m_122178_(x, y, z), low - y < 3 ? soil : rock, FLAGS);
                        }
                    }
                }
            }
        }
    }

    private static int cell(short[] cells, int y, int y0, int y1, int column) {
        return y < y0 || y > y1 || cells.length == 0 ? 0 : cells[(y - y0) * 256 + column];
    }

    private static boolean solid(WorldGenLevel level, BlockPos pos) {
        BlockState s = level.m_8055_(pos);
        return s.m_280555_() && s.m_60815_();
    }

    /** The land's own block there when it is plain ground, else {@code or}: no ore, no block entity, nothing that is not a full block. */
    private static BlockState natural(WorldGenLevel level, BlockPos pos, BlockState or) {
        BlockState s = level.m_8055_(pos);
        if (!s.m_280555_() || !s.m_60815_() || s.m_155947_() || !s.m_60838_(level, pos)) {
            return or;
        }
        String path = BuiltInRegistries.f_256975_.m_7981_(s.m_60734_()).m_135815_();
        return path.contains("_ore") || path.contains("log") || path.contains("bedrock") ? or : s;
    }
}
