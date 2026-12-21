package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * {@code bons_space_program:bands}: a wave across the whole world along one compass bearing (0 = it changes as you go
 * north, 90 = as you go east), one period every {@code period} blocks. "shape" sine, triangle or saw give -1..1;
 * linear gives the distance along the bearing in periods (latitude as a number). "warp" is an optional density
 * function added to the distance, in blocks, so band edges meander. See {@link DuneMath#band}.
 */
public final class Bands implements DensityFunction {
    public static final KeyDispatchDataCodec<Bands> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.DOUBLE.optionalFieldOf("azimuth", 0.0).forGetter(f -> f.b.azimuth),
            Codec.DOUBLE.fieldOf("period").forGetter(f -> f.b.period),
            Codec.DOUBLE.optionalFieldOf("phase", 0.0).forGetter(f -> f.b.phase),
            Landforms.names(DuneMath.SHAPES).optionalFieldOf("shape", DuneMath.SINE).forGetter(f -> f.b.shape),
            DensityFunction.f_208218_.optionalFieldOf("warp").forGetter(f -> f.warp)
    ).apply(i, Bands::new)));

    private final DuneMath.Band b = new DuneMath.Band();
    private final Optional<DensityFunction> warp;
    private final DensityFunction warpFunction;
    private final int hash;

    Bands(double azimuth, double period, double phase, int shape, Optional<DensityFunction> warp) {
        b.azimuth = azimuth;
        b.period = Math.abs(period) < 1.0 ? 1.0 : period;
        b.phase = phase;
        b.shape = shape;
        b.prepare();
        this.warp = warp;
        this.warpFunction = warp.orElse(null);
        int h = Double.hashCode(b.azimuth);
        h = 31 * h + Double.hashCode(b.period);
        h = 31 * h + Double.hashCode(b.phase);
        h = 31 * h + b.shape;
        this.hash = 31 * h + warp.hashCode();
    }

    @Override
    public double m_207386_(DensityFunction.FunctionContext context) {
        double w = warpFunction == null ? 0.0 : warpFunction.m_207386_(context);
        return DuneMath.band(b, context.m_207115_(), context.m_207113_(), w);
    }

    @Override
    public void m_207362_(double[] out, DensityFunction.ContextProvider provider) {
        provider.m_207207_(out, this);
    }

    @Override
    public DensityFunction m_207456_(DensityFunction.Visitor visitor) {
        Optional<DensityFunction> mapped = warp.map(w -> w.m_207456_(visitor));
        if (Landforms.same(warp, mapped)) {
            return visitor.m_214017_(this);
        }
        return visitor.m_214017_(new Bands(b.azimuth, b.period, b.phase, b.shape, mapped));
    }

    /** Value identity, as {@link Landforms.Flat}: the game merges copies of a function only when they compare equal. */
    @Override
    public boolean equals(Object o) {
        if (o == this) {
            return true;
        }
        if (!(o instanceof Bands other)) {
            return false;
        }
        return hash == other.hash && b.azimuth == other.b.azimuth && b.period == other.b.period && b.phase == other.b.phase
                && b.shape == other.b.shape && warp.equals(other.warp);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public double m_207402_() {
        return b.shape == DuneMath.LINEAR ? -1.0e7 : -1.0;
    }

    @Override
    public double m_207401_() {
        return b.shape == DuneMath.LINEAR ? 1.0e7 : 1.0;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> m_214023_() {
        return CODEC;
    }
}
