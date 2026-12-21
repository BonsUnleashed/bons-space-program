package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** {@code bons_space_program:dunes}: see {@link DuneMath} and {@link Landforms}. */
public final class Dunes extends Landforms.Flat {
    public static final KeyDispatchDataCodec<Dunes> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.NoiseHolder.f_223996_.optionalFieldOf("seed_noise").forGetter(f -> f.seedNoise),
            Codec.LONG.optionalFieldOf("seed").forGetter(f -> f.fixedSeed),
            Codec.LONG.optionalFieldOf("salt", 0L).forGetter(f -> f.salt),
            Codec.DOUBLE.fieldOf("wavelength").forGetter(f -> f.p.wavelength),
            Codec.DOUBLE.fieldOf("height").forGetter(f -> f.p.height),
            Codec.DOUBLE.optionalFieldOf("azimuth", 90.0).forGetter(f -> f.p.azimuth),
            Codec.DOUBLE.optionalFieldOf("lee", 0.72).forGetter(f -> f.p.lee),
            Codec.DOUBLE.optionalFieldOf("warp", 0.35).forGetter(f -> f.p.warp),
            Codec.DOUBLE.optionalFieldOf("warp_scale", 160.0).forGetter(f -> f.p.warpScale),
            Codec.DOUBLE.optionalFieldOf("crescent", 0.4).forGetter(f -> f.p.crescent),
            Landforms.names(DuneMath.OUTPUTS).optionalFieldOf("output", DuneMath.HEIGHT).forGetter(f -> f.output)
    ).apply(i, Dunes::new)));

    private final Optional<DensityFunction.NoiseHolder> seedNoise;
    private final Optional<Long> fixedSeed;
    private final long salt;
    private final int output;
    private final DuneMath.Params p = new DuneMath.Params();

    Dunes(Optional<DensityFunction.NoiseHolder> seedNoise, Optional<Long> fixedSeed, long salt, double wavelength, double height,
          double azimuth, double lee, double warp, double warpScale, double crescent, int output) {
        super(seedNoise, fixedSeed, salt, wavelength, height, azimuth, lee, warp, warpScale, crescent, output);
        this.seedNoise = seedNoise;
        this.fixedSeed = fixedSeed;
        this.salt = salt;
        this.output = output;
        p.wavelength = Math.max(wavelength, 4.0);
        p.height = height;
        p.azimuth = azimuth;
        p.lee = LfMath.clamp(lee, 0.1, 0.95);
        p.warp = warp;
        p.warpScale = Math.max(warpScale, 4.0);
        p.crescent = crescent;
        p.prepare();
    }

    @Override
    double at(double x, double z) {
        return DuneMath.eval(p, seed, x, z, output);
    }

    @Override
    public DensityFunction m_207456_(DensityFunction.Visitor visitor) {
        Optional<DensityFunction.NoiseHolder> noise = seedNoise.map(visitor::m_213918_);
        if (Landforms.same(seedNoise, noise)) {
            return visitor.m_214017_(this);
        }
        return visitor.m_214017_(new Dunes(noise, fixedSeed, salt, p.wavelength, p.height, p.azimuth, p.lee, p.warp, p.warpScale,
                p.crescent, output));
    }

    @Override
    public double m_207402_() {
        return Math.min(0.0, output == DuneMath.CREST ? 0.0 : p.height);
    }

    @Override
    public double m_207401_() {
        return Math.max(0.0, output == DuneMath.CREST ? 1.0 : p.height);
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> m_214023_() {
        return CODEC;
    }
}
