package bons.spaceprogram.worlds;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * 2.6.18 (space sweep 7, lane sites2): Pluto's mega fossils on A5's uplifted highlands. Nether Expansion's own type
 * (netherexp:mega_fossil, read from its 2.3.5 bytecode) draws a column in the chunk (corner + nextInt(16), + nextInt(16)),
 * scans the generator's noise column down from start_height to the first sturdy block under air (nothing at or below sea
 * level) and puts the template's origin corner there: the bones' base sits one block below the ground OF THAT CORNER.
 * On 2.6.17's gentle ground that was the ground of the whole fossil (relief under a fossil p95 7 blocks); on the new
 * highlands the template reaches over scarps (relief p95 50): bones hang over drops or run into the slope.
 *
 * <p>This type keeps every draw and rule of Nether Expansion's (same column, same rotation and template, same scan, same
 * sea-level rejection) and changes one thing: when the drawn spot is a slope - the ground at the box's four corners and
 * centre differs by more than {@code keep_relief} - the fossil takes the most level of 16 columns of its own chunk
 * (a 4 x 4 grid, ties: nearest the drawn column) and its bones' base goes one block below the MEDIAN ground of those
 * five points (Nether Expansion's own depth, measured where the bones are, not at one corner); the terrain adaptation
 * (beard_thin) fills what still hangs. On level ground (every plains fossil) it is identical to Nether Expansion's
 * placement. The candidate chunk, the set and the template are unchanged.
 */
public final class LevelFossilStructure extends Structure {
    public static final Codec<LevelFossilStructure> CODEC = RecordCodecBuilder.<LevelFossilStructure>mapCodec(i -> i.group(
            Structure.m_226567_(i),
            StructureTemplatePool.f_210555_.fieldOf("start_pool").forGetter(s -> s.startPool),
            ResourceLocation.f_135803_.optionalFieldOf("start_jigsaw_name").forGetter(s -> s.startJigsawName),
            Codec.intRange(0, 30).fieldOf("size").forGetter(s -> s.size),
            HeightProvider.f_161970_.fieldOf("start_height").forGetter(s -> s.startHeight),
            Heightmap.Types.f_64274_.optionalFieldOf("project_start_to_heightmap").forGetter(s -> s.projectStartToHeightmap),
            Codec.intRange(1, 128).fieldOf("max_distance_from_center").forGetter(s -> s.maxDistanceFromCenter),
            Codec.intRange(0, 64).optionalFieldOf("keep_relief", 3).forGetter(s -> s.keepRelief))
            .apply(i, LevelFossilStructure::new)).codec();

    private final Holder<StructureTemplatePool> startPool;
    private final Optional<ResourceLocation> startJigsawName;
    private final int size;
    private final HeightProvider startHeight;
    private final Optional<Heightmap.Types> projectStartToHeightmap;
    private final int maxDistanceFromCenter;
    private final int keepRelief;

    public LevelFossilStructure(Structure.StructureSettings settings, Holder<StructureTemplatePool> startPool,
                                Optional<ResourceLocation> startJigsawName, int size, HeightProvider startHeight,
                                Optional<Heightmap.Types> projectStartToHeightmap, int maxDistanceFromCenter, int keepRelief) {
        super(settings);
        this.startPool = startPool;
        this.startJigsawName = startJigsawName;
        this.size = size;
        this.startHeight = startHeight;
        this.projectStartToHeightmap = projectStartToHeightmap;
        this.maxDistanceFromCenter = maxDistanceFromCenter;
        this.keepRelief = keepRelief;
    }

    @Override
    public Optional<Structure.GenerationStub> m_214086_(Structure.GenerationContext context) {
        ChunkPos chunk = context.f_226628_();
        ChunkGenerator generator = context.f_226622_();
        WorldGenerationContext wgc = new WorldGenerationContext(generator, context.f_226629_());
        WorldgenRandom random = context.f_226626_();
        int dx = chunk.m_45604_() + random.m_188503_(16);
        int dz = chunk.m_45605_() + random.m_188503_(16);
        int sea = generator.m_6337_();
        int top = this.startHeight.m_213859_(random, wgc);
        int y = scan(context, dx, dz, top, sea);
        if (y <= sea) {
            return Optional.empty();
        }
        // the template's box shape for this chunk's rotation and template: a probe placement, then the random is reset
        Optional<Structure.GenerationStub> probe = this.place(context, new BlockPos(dx, y, dz));
        if (probe.isEmpty()) {
            return probe;
        }
        BlockPos centre = probe.get().f_226669_();
        int ex = 2 * (centre.m_123341_() - dx);
        int ez = 2 * (centre.m_123343_() - dz);
        int x = dx;
        int z = dz;
        int best = relief(grounds(context, dx, dz, ex, ez));
        if (best > this.keepRelief) {
            long bestDistance = 0;
            for (int i = 0; i < 4; i++) {
                for (int j = 0; j < 4; j++) {
                    int gx = chunk.m_45604_() + 2 + 4 * i;
                    int gz = chunk.m_45605_() + 2 + 4 * j;
                    int r = relief(grounds(context, gx, gz, ex, ez));
                    long d = (long) (gx - dx) * (gx - dx) + (long) (gz - dz) * (gz - dz);
                    if (r < best || (r == best && (x != dx || z != dz) && d < bestDistance)) {
                        best = r;
                        bestDistance = d;
                        x = gx;
                        z = gz;
                    }
                }
            }
            // a slope: seat the bones on the MEDIAN ground of the five points, so as much of the box is in the ground as
            // over it (the beard fills what still hangs); twin, 95 moved fossils: base vs centre ground p5..p95 -3..3
            int[] g = grounds(context, x, z, ex, ez);
            java.util.Arrays.sort(g);
            int median = g[2] - 1;                      // getBaseHeight = first free y: the ground block is one lower
            if (median > sea) {
                y = median;
            } else {
                x = dx;
                z = dz;
            }
        }
        random.m_190068_(context.f_226627_(), chunk.f_45578_, chunk.f_45579_);   // Nether Expansion's draws, again
        random.m_188503_(16);
        random.m_188503_(16);
        this.startHeight.m_213859_(random, wgc);
        return this.place(context, new BlockPos(x, y, z));
    }

    private Optional<Structure.GenerationStub> place(Structure.GenerationContext context, BlockPos pos) {
        return JigsawPlacement.m_227238_(context, this.startPool, this.startJigsawName, this.size, pos, false,
                this.projectStartToHeightmap, this.maxDistanceFromCenter);
    }

    /** Ground (the noise's OCEAN_FLOOR_WG first free y) at the box's corners and centre for the origin (x, z). */
    private static int[] grounds(Structure.GenerationContext context, int x, int z, int ex, int ez) {
        ChunkGenerator generator = context.f_226622_();
        LevelHeightAccessor height = context.f_226629_();
        int[][] points = {{x, z}, {x + ex, z}, {x, z + ez}, {x + ex, z + ez}, {x + ex / 2, z + ez / 2}};
        int[] out = new int[points.length];
        for (int k = 0; k < points.length; k++) {
            out[k] = generator.m_214096_(points[k][0], points[k][1], Heightmap.Types.OCEAN_FLOOR_WG, height, context.f_226624_());
        }
        return out;
    }

    private static int relief(int[] grounds) {
        int lo = Integer.MAX_VALUE;
        int hi = Integer.MIN_VALUE;
        for (int h : grounds) {
            lo = Math.min(lo, h);
            hi = Math.max(hi, h);
        }
        return hi - lo;
    }

    /** Nether Expansion's scan, unchanged: the first sturdy (or soul sand) block under air, from top down to sea level. */
    private static int scan(Structure.GenerationContext context, int x, int z, int top, int sea) {
        NoiseColumn column = context.f_226622_().m_214184_(x, z, context.f_226629_(), context.f_226624_());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
        int y = top;
        while (y > sea) {
            BlockState above = column.m_183556_(y);
            y--;
            BlockState below = column.m_183556_(y);
            if (above.m_60795_() && (below.m_60713_(Blocks.f_50135_)
                    || below.m_60783_(EmptyBlockGetter.INSTANCE, pos.m_142448_(y), Direction.UP))) {
                break;
            }
        }
        return y;
    }

    @Override
    public StructureType<?> m_213658_() {
        return SiteStructures.LEVEL_FOSSIL.get();
    }
}
