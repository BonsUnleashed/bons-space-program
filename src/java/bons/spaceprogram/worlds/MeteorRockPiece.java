package bons.spaceprogram.worlds;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * One rock of a meteor field (2.6.0, C3). Places the part of its rock that lies in the chunk being generated, into air
 * only, with flag 2 like every structure piece; its shape and blocks come from MeteorRocks (seed + position), never from
 * the per-chunk random, so the rock is whole however its chunks are generated.
 */
public final class MeteorRockPiece extends StructurePiece {
    private final MeteorRocks.Rock rock;

    MeteorRockPiece(MeteorRocks.Rock rock) {
        super(MeteorFields.ROCK.get(), 0, box(rock));
        this.rock = rock;
    }

    /** Loaded from a saved structure start. */
    public MeteorRockPiece(CompoundTag tag) {
        super(MeteorFields.ROCK.get(), tag);
        int kind = tag.m_128451_("Kind");
        MeteorRocks.Kind[] kinds = MeteorRocks.Kind.values();
        this.rock = new MeteorRocks.Rock(tag.m_128451_("CX"), tag.m_128451_("CY"), tag.m_128451_("CZ"), tag.m_128457_("R"),
                kinds[kind >= 0 && kind < kinds.length ? kind : MeteorRocks.Kind.IRON.ordinal()], tag.m_128454_("Seed"));
    }

    static BoundingBox box(MeteorRocks.Rock rock) {
        MeteorRocks.Shape s = new MeteorRocks.Shape(rock);
        return new BoundingBox(rock.x() - s.halfX(), rock.y() - s.halfY(), rock.z() - s.halfZ(),
                rock.x() + s.halfX(), rock.y() + s.halfY(), rock.z() + s.halfZ());
    }

    MeteorRocks.Rock rock() {
        return rock;
    }

    @Override
    protected void m_183620_(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.m_128405_("CX", rock.x());
        tag.m_128405_("CY", rock.y());
        tag.m_128405_("CZ", rock.z());
        tag.m_128350_("R", rock.radius());
        tag.m_128405_("Kind", rock.kind().ordinal());
        tag.m_128356_("Seed", rock.seed());
    }

    @Override
    public void m_213694_(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                          BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        long start = System.nanoTime();
        BoundingBox b = this.f_73383_;
        int x0 = Math.max(b.m_162395_(), chunkBox.m_162395_());
        int x1 = Math.min(b.m_162399_(), chunkBox.m_162399_());
        int y0 = Math.max(b.m_162396_(), chunkBox.m_162396_());
        int y1 = Math.min(b.m_162400_(), chunkBox.m_162400_());
        int z0 = Math.max(b.m_162398_(), chunkBox.m_162398_());
        int z1 = Math.min(b.m_162401_(), chunkBox.m_162401_());
        int placed = 0;
        if (x0 <= x1 && y0 <= y1 && z0 <= z1) {
            MeteorRocks.Shape shape = new MeteorRocks.Shape(rock);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    for (int y = y0; y <= y1; y++) {
                        double depth = shape.depth(x, y, z);
                        if (depth <= 0.0) {
                            continue;
                        }
                        pos.m_122178_(x, y, z);
                        if (!level.m_8055_(pos).m_60795_()) {
                            continue;
                        }
                        BlockState state = rock.kind().block(depth, shape.blockHash(x, y, z));
                        level.m_7731_(pos, state, 2);
                        placed++;
                    }
                }
            }
        }
        MeteorFields.counted(placed, System.nanoTime() - start);
    }
}
