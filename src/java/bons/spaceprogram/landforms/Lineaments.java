package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** {@code bons_space_program:lineaments}: see {@link LineamentMath} and {@link Landforms}. */
public final class Lineaments extends Landforms.Flat {
    public static final KeyDispatchDataCodec<Lineaments> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.NoiseHolder.f_223996_.optionalFieldOf("seed_noise").forGetter(f -> f.seedNoise),
            Codec.LONG.optionalFieldOf("seed").forGetter(f -> f.fixedSeed),
            Codec.LONG.optionalFieldOf("salt", 0L).forGetter(f -> f.salt),
            Codec.DOUBLE.fieldOf("cell").forGetter(f -> f.p.cell),
            Codec.DOUBLE.optionalFieldOf("density", 0.7).forGetter(f -> f.p.density),
            Codec.DOUBLE.fieldOf("length_min").forGetter(f -> f.p.lengthMin),
            Codec.DOUBLE.fieldOf("length_max").forGetter(f -> f.p.lengthMax),
            Codec.DOUBLE.optionalFieldOf("azimuth", 0.0).forGetter(f -> f.p.azimuth),
            Codec.DOUBLE.optionalFieldOf("spread", 180.0).forGetter(f -> f.p.spread),
            Codec.DOUBLE.optionalFieldOf("curvature", 0.0).forGetter(f -> f.p.curvature),
            Codec.DOUBLE.optionalFieldOf("reach", 200.0).forGetter(f -> f.p.reach),
            Landforms.names(LineamentMath.OUTPUTS).optionalFieldOf("output", LineamentMath.DISTANCE).forGetter(f -> f.output)
    ).apply(i, Lineaments::new)));

    private final Optional<DensityFunction.NoiseHolder> seedNoise;
    private final Optional<Long> fixedSeed;
    private final long salt;
    private final int output;
    private final LineamentMath.Params p = new LineamentMath.Params();

    Lineaments(Optional<DensityFunction.NoiseHolder> seedNoise, Optional<Long> fixedSeed, long salt, double cell, double density,
               double lengthMin, double lengthMax, double azimuth, double spread, double curvature, double reach, int output) {
        super(seedNoise, fixedSeed, salt, cell, density, lengthMin, lengthMax, azimuth, spread, curvature, reach, output);
        this.seedNoise = seedNoise;
        this.fixedSeed = fixedSeed;
        this.salt = salt;
        this.output = output;
        p.cell = Math.max(cell, 16.0);
        p.density = density;
        p.lengthMin = Math.max(lengthMin, 8.0);
        p.lengthMax = Math.max(lengthMax, p.lengthMin);
        p.azimuth = azimuth;
        p.spread = spread;
        p.curvature = Math.abs(curvature);
        p.reach = Math.max(reach, 1.0);
        p.key();   // computed here, before the instance is shared between worker threads
    }

    @Override
    double at(double x, double z) {
        return LineamentMath.eval(p, seed, x, z, output);
    }

    @Override
    public DensityFunction m_207456_(DensityFunction.Visitor visitor) {
        Optional<DensityFunction.NoiseHolder> noise = seedNoise.map(visitor::m_213918_);
        if (Landforms.same(seedNoise, noise)) {
            return visitor.m_214017_(this);
        }
        return visitor.m_214017_(new Lineaments(noise, fixedSeed, salt, p.cell, p.density, p.lengthMin, p.lengthMax, p.azimuth,
                p.spread, p.curvature, p.reach, output));
    }

    @Override
    public double m_207402_() {
        return LineamentMath.min(p, output);
    }

    @Override
    public double m_207401_() {
        return LineamentMath.max(p, output);
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> m_214023_() {
        return CODEC;
    }
}
