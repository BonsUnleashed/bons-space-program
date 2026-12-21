package bons.spaceprogram.fauna;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * A jigsaw structure whose start stands on the LOWEST cave floor of a y band in the chunk centre's noise column: the
 * first position from {@code min_y} upward with a solid, fluid-free block below and {@code clearance} blocks of air.
 * Jigsaw heightmap projection can only reach the surface, so this is how a boss arena gets onto the floor of an
 * underground chamber (Rakoth in the Martian aeronos cathedrals, y -150..-40). No floor in the band = no structure here.
 * The biome check then runs at that floor position, so a cave biome can gate it.
 */
public final class CaveFloorAnchorStructure extends Structure {
    public static final Codec<CaveFloorAnchorStructure> CODEC = RecordCodecBuilder.<CaveFloorAnchorStructure>mapCodec(i -> i.group(
            Structure.m_226567_(i),
            StructureTemplatePool.f_210555_.fieldOf("start_pool").forGetter(s -> s.startPool),
            Codec.intRange(0, 20).fieldOf("size").forGetter(s -> s.size),
            Codec.INT.fieldOf("min_y").forGetter(s -> s.minY),
            Codec.INT.fieldOf("max_y").forGetter(s -> s.maxY),
            Codec.intRange(1, 64).optionalFieldOf("clearance", 4).forGetter(s -> s.clearance),
            Codec.intRange(1, 128).fieldOf("max_distance_from_center").forGetter(s -> s.maxDistanceFromCenter))
            .apply(i, CaveFloorAnchorStructure::new)).codec();

    private final Holder<StructureTemplatePool> startPool;
    private final int size;
    private final int minY;
    private final int maxY;
    private final int clearance;
    private final int maxDistanceFromCenter;

    public CaveFloorAnchorStructure(Structure.StructureSettings settings, Holder<StructureTemplatePool> startPool, int size,
                                    int minY, int maxY, int clearance, int maxDistanceFromCenter) {
        super(settings);
        this.startPool = startPool;
        this.size = size;
        this.minY = minY;
        this.maxY = maxY;
        this.clearance = clearance;
        this.maxDistanceFromCenter = maxDistanceFromCenter;
    }

    @Override
    public Optional<Structure.GenerationStub> m_214086_(Structure.GenerationContext context) {
        ChunkPos chunk = context.f_226628_();
        int x = chunk.m_151390_();
        int z = chunk.m_151393_();
        LevelHeightAccessor height = context.f_226629_();
        int lo = Math.max(this.minY, height.m_141937_() + 1);
        int hi = Math.min(this.maxY, height.m_151558_() - this.clearance - 1);
        NoiseColumn column = context.f_226622_().m_214184_(x, z, height, context.f_226624_());
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (int y = lo; y <= hi; y++) {
            BlockState floor = column.m_183556_(y - 1);
            if (floor.m_60795_() || !floor.m_60819_().m_76178_()
                    || !floor.m_60783_(EmptyBlockGetter.INSTANCE, probe.m_122178_(x, y - 1, z), Direction.UP)) {
                continue;
            }
            boolean open = true;
            for (int k = 0; k < this.clearance && open; k++) {
                open = column.m_183556_(y + k).m_60795_();
            }
            if (open) {
                return JigsawPlacement.m_227238_(context, this.startPool, Optional.empty(), this.size, new BlockPos(x, y, z),
                        false, Optional.empty(), this.maxDistanceFromCenter);
            }
        }
        return Optional.empty();
    }

    @Override
    public StructureType<?> m_213658_() {
        return BonsPlanetFauna.CAVE_FLOOR_ANCHOR.get();
    }
}
