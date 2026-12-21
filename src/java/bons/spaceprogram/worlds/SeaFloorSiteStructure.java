package bons.spaceprogram.worlds;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * 2.6.18 (space sweep 7, lane sites2): a jigsaw site that stands on the SEA FLOOR under an ice shell (Europa's Vent Lab
 * and Probe Kestrel). Every heightmap stops at the shell, so the start height comes from the generator's own noise
 * column: the top of the solid run that has the sea directly above it, scanned down from {@code max_y} to {@code min_y}.
 * The start piece's lowest layer lies at that floor block + {@code floor_offset} (0 = the vanilla convention of a site
 * projected to a surface heightmap), and the terrain adaptation (beard_box) fills under it and clears around it.
 *
 * <p>{@code seek_radius} > 0: when the structure's biome test fails where the start chunk would put the site, positions
 * on a {@code seek_step} grid within that many blocks are tried, nearest first (ties: lower x, then lower z); the first
 * one whose stub biome passes at {@code probe_y} AND at the floor wins. EU4 narrowed Europa's vents to a band along the
 * sea-floor ridges' crests (weirdness +-0.35 -> +-0.1): a single-point test found the vents at 11 of 16 candidates on
 * 2.6.17 and at 5 of 16 on the new floor; the search finds the band where the old test found the old field.
 *
 * <p>{@code biome_at_floor} (default true): the biome must also pass at the floor; false = the stub handed to vanilla's
 * biome test carries {@code probe_y}, so a site whose old fixed start judged the deep sea's biome there keeps exactly
 * that decision (Probe Kestrel: probe_y -45, its old start).
 *
 * <p>What stays vanilla: the placement (set spacing, separation, salt: one candidate per region, as before), the
 * rotation and template (the context random is re-seeded to vanilla's state for the chunk before every placement), the
 * biome test itself (vanilla re-tests the stub this returns: the piece centre at the start y), Structurify's checks.
 * No floor in the band, or no biome hit, = no site in that region (as before when the test failed).
 */
public final class SeaFloorSiteStructure extends Structure {
    public static final Codec<SeaFloorSiteStructure> CODEC = RecordCodecBuilder.<SeaFloorSiteStructure>mapCodec(i -> i.group(
            Structure.m_226567_(i),
            StructureTemplatePool.f_210555_.fieldOf("start_pool").forGetter(s -> s.startPool),
            Codec.intRange(0, 20).fieldOf("size").forGetter(s -> s.size),
            Codec.intRange(1, 128).fieldOf("max_distance_from_center").forGetter(s -> s.maxDistanceFromCenter),
            Codec.INT.fieldOf("min_y").forGetter(s -> s.minY),
            Codec.INT.fieldOf("max_y").forGetter(s -> s.maxY),
            Codec.intRange(-16, 16).optionalFieldOf("floor_offset", 0).forGetter(s -> s.floorOffset),
            Codec.INT.optionalFieldOf("probe_y", -30).forGetter(s -> s.probeY),
            Codec.intRange(0, 96).optionalFieldOf("seek_radius", 0).forGetter(s -> s.seekRadius),
            Codec.intRange(1, 32).optionalFieldOf("seek_step", 8).forGetter(s -> s.seekStep),
            Codec.BOOL.optionalFieldOf("biome_at_floor", true).forGetter(s -> s.biomeAtFloor))
            .apply(i, SeaFloorSiteStructure::new)).codec();

    private static final Map<Long, int[][]> OFFSETS = new ConcurrentHashMap<>();

    private final Holder<StructureTemplatePool> startPool;
    private final int size;
    private final int maxDistanceFromCenter;
    private final int minY;
    private final int maxY;
    private final int floorOffset;
    private final int probeY;
    private final int seekRadius;
    private final int seekStep;
    private final boolean biomeAtFloor;

    public SeaFloorSiteStructure(Structure.StructureSettings settings, Holder<StructureTemplatePool> startPool, int size,
                                 int maxDistanceFromCenter, int minY, int maxY, int floorOffset, int probeY, int seekRadius,
                                 int seekStep, boolean biomeAtFloor) {
        super(settings);
        this.startPool = startPool;
        this.size = size;
        this.maxDistanceFromCenter = maxDistanceFromCenter;
        this.minY = minY;
        this.maxY = maxY;
        this.floorOffset = floorOffset;
        this.probeY = probeY;
        this.seekRadius = seekRadius;
        this.seekStep = seekStep;
        this.biomeAtFloor = biomeAtFloor;
    }

    @Override
    public Optional<Structure.GenerationStub> m_214086_(Structure.GenerationContext context) {
        ChunkPos chunk = context.f_226628_();
        int bx = chunk.m_45604_();
        int bz = chunk.m_45605_();
        for (int[] off : offsets(this.seekRadius, this.seekStep)) {
            Optional<Structure.GenerationStub> stub = this.trial(context, bx + off[0], bz + off[1]);
            if (stub.isPresent()) {
                return stub;
            }
        }
        return Optional.empty();
    }

    private Optional<Structure.GenerationStub> trial(Structure.GenerationContext context, int x, int z) {
        Optional<Structure.GenerationStub> probe = this.place(context, new BlockPos(x, this.probeY, z));
        if (probe.isEmpty()) {
            return Optional.empty();
        }
        BlockPos centre = probe.get().f_226669_();
        int cx = centre.m_123341_();
        int cz = centre.m_123343_();
        if (!biomeOk(context, cx, this.probeY, cz)) {
            return Optional.empty();
        }
        int floor = this.seaFloor(context, cx, cz);
        if (floor == Integer.MIN_VALUE) {
            return Optional.empty();
        }
        int y = floor + 1 + this.floorOffset;   // jigsaw without heightmap: the piece's lowest layer = start y - 1
        if (this.biomeAtFloor && !biomeOk(context, cx, y, cz)) {
            return Optional.empty();
        }
        Optional<Structure.GenerationStub> placed = this.place(context, new BlockPos(x, y, z));
        if (placed.isEmpty() || this.biomeAtFloor) {
            return placed;
        }
        // biome_at_floor false (Probe Kestrel): vanilla tests the returned stub's position, so the stub carries the probe
        // height and the deep-sea biome is judged where the fixed-height start judged it (a high floor in a chaos region
        // is europa_chaos at its own height); the pieces are the ones placed on the floor
        BlockPos at = placed.get().f_226669_();
        return Optional.of(new Structure.GenerationStub(new BlockPos(at.m_123341_(), this.probeY, at.m_123343_()),
                placed.get().f_226670_()));
    }

    /** Vanilla's start placement with the context random reset to vanilla's state for this chunk. */
    private Optional<Structure.GenerationStub> place(Structure.GenerationContext context, BlockPos pos) {
        ChunkPos chunk = context.f_226628_();
        context.f_226626_().m_190068_(context.f_226627_(), chunk.f_45578_, chunk.f_45579_);
        return JigsawPlacement.m_227238_(context, this.startPool, Optional.empty(), this.size, pos, false, Optional.empty(),
                this.maxDistanceFromCenter);
    }

    private static boolean biomeOk(Structure.GenerationContext context, int x, int y, int z) {
        Holder<Biome> biome = context.f_226623_().m_203407_(QuartPos.m_175400_(x), QuartPos.m_175400_(y), QuartPos.m_175400_(z),
                context.f_226624_().m_224579_());
        return context.f_226630_().test(biome);
    }

    /** Top of the solid run with fluid right above it, scanned down from max_y; Integer.MIN_VALUE when there is none. */
    private int seaFloor(Structure.GenerationContext context, int x, int z) {
        LevelHeightAccessor height = context.f_226629_();
        NoiseColumn column = context.f_226622_().m_214184_(x, z, height, context.f_226624_());
        int lo = Math.max(this.minY, height.m_141937_());
        int hi = Math.min(this.maxY, height.m_151558_() - 2);
        for (int y = hi; y >= lo; y--) {
            BlockState here = column.m_183556_(y);
            if (here.m_60795_() || !here.m_60819_().m_76178_()) {
                continue;
            }
            if (!column.m_183556_(y + 1).m_60819_().m_76178_()) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** (0, 0) first, then every grid offset within the radius by distance (ties: x, then z). */
    static int[][] offsets(int radius, int step) {
        long key = ((long) radius << 32) | step;
        return OFFSETS.computeIfAbsent(key, k -> {
            List<int[]> out = new ArrayList<>();
            for (int dx = -radius; dx <= radius; dx += step) {
                for (int dz = -radius; dz <= radius; dz += step) {
                    if (dx * dx + dz * dz <= radius * radius) {
                        out.add(new int[]{dx, dz});
                    }
                }
            }
            if (out.isEmpty()) {
                out.add(new int[]{0, 0});
            }
            out.sort(Comparator.<int[]>comparingInt(o -> o[0] * o[0] + o[1] * o[1]).thenComparingInt(o -> o[0])
                    .thenComparingInt(o -> o[1]));
            return out.toArray(new int[0][]);
        });
    }

    @Override
    public StructureType<?> m_213658_() {
        return SiteStructures.SEA_FLOOR_SITE.get();
    }
}
