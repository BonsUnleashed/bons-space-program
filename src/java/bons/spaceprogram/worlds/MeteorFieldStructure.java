package bons.spaceprogram.worlds;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * A meteor field (2.6.0, space sweep 4 C3): a cluster of floating rocks in one of Cosmic Horizons' star systems, laid out
 * by MeteorFields.plan from the world seed and the start chunk alone (the in-game hint finds the same fields without
 * generating anything). A start is refused where the system's keep-out zones are (planets, stars, rings, arrival points;
 * MeteorFields), when the world has no Cosmic Horizons data for the dimension, or with [worlds] meteor_fields off.
 * Parameters are data (worldgen/structure/meteor_field.json); field radius is at most 96 so every rock stays within the
 * 8 chunks around the start chunk that structure references reach.
 */
public final class MeteorFieldStructure extends Structure {
    /** y band of field centres, field radius range (blocks) and rock count range. */
    public record Params(int yMin, int yMax, int radiusMin, int radiusMax, int rocksMin, int rocksMax) {
    }

    public static final Codec<MeteorFieldStructure> CODEC = RecordCodecBuilder.<MeteorFieldStructure>mapCodec(i -> i.group(
            Structure.m_226567_(i),
            Codec.intRange(-400, 700).optionalFieldOf("y_min", 150).forGetter(s -> s.params.yMin()),
            Codec.intRange(-400, 700).optionalFieldOf("y_max", 560).forGetter(s -> s.params.yMax()),
            Codec.intRange(16, MeteorFields.MAX_RADIUS).optionalFieldOf("radius_min", 48).forGetter(s -> s.params.radiusMin()),
            Codec.intRange(16, MeteorFields.MAX_RADIUS).optionalFieldOf("radius_max", 96).forGetter(s -> s.params.radiusMax()),
            Codec.intRange(1, 40).optionalFieldOf("rocks_min", 7).forGetter(s -> s.params.rocksMin()),
            Codec.intRange(1, 40).optionalFieldOf("rocks_max", 16).forGetter(s -> s.params.rocksMax()))
            .apply(i, (settings, yMin, yMax, rMin, rMax, nMin, nMax) -> new MeteorFieldStructure(settings,
                    new Params(Math.min(yMin, yMax), Math.max(yMin, yMax), Math.min(rMin, rMax), Math.max(rMin, rMax),
                            Math.min(nMin, nMax), Math.max(nMin, nMax))))).codec();

    private final Params params;

    public MeteorFieldStructure(Structure.StructureSettings settings, Params params) {
        super(settings);
        this.params = params;
    }

    Params params() {
        return params;
    }

    @Override
    public Optional<Structure.GenerationStub> m_214086_(Structure.GenerationContext context) {
        if (!WorldsConfig.meteorFields()) {
            return Optional.empty();
        }
        ResourceKey<Level> dimension = MeteorFields.dimensionOf(context.f_226622_());
        if (dimension == null) {
            return Optional.empty();
        }
        ChunkPos chunk = context.f_226628_();
        MeteorFields.Plan plan = MeteorFields.plan(context.f_226627_(), chunk.f_45578_, chunk.f_45579_, params);
        LevelHeightAccessor height = context.f_226629_();
        if (plan.y() - plan.reachY() < height.m_141937_() + 2 || plan.y() + plan.reachY() > height.m_151558_() - 2
                || MeteorFields.blocked(dimension.m_135782_(), plan.x(), plan.y(), plan.z(), plan.reach())) {
            MeteorFields.refused();
            return Optional.empty();
        }
        MeteorFields.started();
        return Optional.of(new Structure.GenerationStub(new BlockPos(plan.x(), plan.y(), plan.z()), builder -> {
            for (MeteorRocks.Rock rock : plan.rocks()) {
                builder.m_142679_(new MeteorRockPiece(rock));
            }
        }));
    }

    @Override
    public StructureType<?> m_213658_() {
        return MeteorFields.FIELD.get();
    }
}
