package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** {@code bons_space_program:cells}: see {@link CellsMath} and {@link Landforms}. */
public final class Cells extends Landforms.Flat {
    public static final KeyDispatchDataCodec<Cells> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.NoiseHolder.f_223996_.optionalFieldOf("seed_noise").forGetter(f -> f.seedNoise),
            Codec.LONG.optionalFieldOf("seed").forGetter(f -> f.fixedSeed),
            Codec.LONG.optionalFieldOf("salt", 0L).forGetter(f -> f.salt),
            Codec.DOUBLE.fieldOf("cell").forGetter(f -> f.p.cell),
            Codec.DOUBLE.optionalFieldOf("jitter", 0.85).forGetter(f -> f.p.jitter),
            Codec.DOUBLE.optionalFieldOf("tilt", 0.1).forGetter(f -> f.p.tilt),
            Landforms.names(CellsMath.OUTPUTS).optionalFieldOf("output", CellsMath.EDGE).forGetter(f -> f.output)
    ).apply(i, Cells::new)));

    private final Optional<DensityFunction.NoiseHolder> seedNoise;
    private final Optional<Long> fixedSeed;
    private final long salt;
    private final int output;
    private final CellsMath.Params p = new CellsMath.Params();

    Cells(Optional<DensityFunction.NoiseHolder> seedNoise, Optional<Long> fixedSeed, long salt, double cell, double jitter, double tilt,
          int output) {
        super(seedNoise, fixedSeed, salt, cell, jitter, tilt, output);
        this.seedNoise = seedNoise;
        this.fixedSeed = fixedSeed;
        this.salt = salt;
        this.output = output;
        p.cell = Math.max(cell, 4.0);
        p.jitter = LfMath.clamp(jitter, 0.0, 1.0);
        p.tilt = tilt;
    }

    @Override
    double at(double x, double z) {
        return CellsMath.eval(p, seed, x, z, output);
    }

    @Override
    public DensityFunction m_207456_(DensityFunction.Visitor visitor) {
        Optional<DensityFunction.NoiseHolder> noise = seedNoise.map(visitor::m_213918_);
        if (Landforms.same(seedNoise, noise)) {
            return visitor.m_214017_(this);
        }
        return visitor.m_214017_(new Cells(noise, fixedSeed, salt, p.cell, p.jitter, p.tilt, output));
    }

    @Override
    public double m_207402_() {
        return CellsMath.min(p, output);
    }

    @Override
    public double m_207401_() {
        return CellsMath.max(p, output);
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> m_214023_() {
        return CODEC;
    }
}
