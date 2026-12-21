package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** {@code bons_space_program:landmark}: see {@link LandmarkMath} and {@link Landforms}. */
public final class Landmark extends Landforms.Flat {
    record Lobes(int count, double amplitude, double from, double to) {
        static final Lobes NONE = new Lobes(0, 0.0, 0.0, 1.0);
        static final Codec<Lobes> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("count").forGetter(Lobes::count),
                Codec.DOUBLE.fieldOf("amplitude").forGetter(Lobes::amplitude),
                Codec.DOUBLE.optionalFieldOf("from", 0.0).forGetter(Lobes::from),
                Codec.DOUBLE.optionalFieldOf("to", 1.0).forGetter(Lobes::to)
        ).apply(i, Lobes::new));
    }

    record Spiral(int arms, double amplitude, double twist) {
        static final Spiral NONE = new Spiral(0, 0.0, 0.0);
        static final Codec<Spiral> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("arms").forGetter(Spiral::arms),
                Codec.DOUBLE.fieldOf("amplitude").forGetter(Spiral::amplitude),
                Codec.DOUBLE.optionalFieldOf("twist", 3.0).forGetter(Spiral::twist)
        ).apply(i, Spiral::new));
    }

    /** One landmark as the file gives it. "profile" is a list of [distance in radii, height in blocks] points. */
    record Spec(double x, double z, double radius, double aspect, double rotation, int sides, boolean smooth,
                List<List<Double>> profile, double warp, double warpScale, Lobes lobes, Spiral spiral) {
        static final Codec<Spec> CODEC = RecordCodecBuilder.<Spec>create(i -> i.group(
                Codec.DOUBLE.fieldOf("x").forGetter(Spec::x),
                Codec.DOUBLE.fieldOf("z").forGetter(Spec::z),
                Codec.DOUBLE.fieldOf("radius").forGetter(Spec::radius),
                Codec.DOUBLE.optionalFieldOf("aspect", 1.0).forGetter(Spec::aspect),
                Codec.DOUBLE.optionalFieldOf("rotation", 0.0).forGetter(Spec::rotation),
                Codec.INT.optionalFieldOf("sides", 0).forGetter(Spec::sides),
                Codec.BOOL.optionalFieldOf("smooth", true).forGetter(Spec::smooth),
                Codec.DOUBLE.listOf().listOf().fieldOf("profile").forGetter(Spec::profile),
                Codec.DOUBLE.optionalFieldOf("warp", 0.0).forGetter(Spec::warp),
                Codec.DOUBLE.optionalFieldOf("warp_scale", 256.0).forGetter(Spec::warpScale),
                Lobes.CODEC.optionalFieldOf("lobes", Lobes.NONE).forGetter(Spec::lobes),
                Spiral.CODEC.optionalFieldOf("spiral", Spiral.NONE).forGetter(Spec::spiral)
        ).apply(i, Spec::new)).comapFlatMap(Spec::check, s -> s);

        static DataResult<Spec> check(Spec s) {
            if (s.radius <= 0.0) {
                return DataResult.error(() -> "landmark radius must be positive");
            }
            if (s.profile.size() < 2) {
                return DataResult.error(() -> "landmark profile needs at least two [distance, height] points");
            }
            double last = -1.0;
            for (List<Double> point : s.profile) {
                if (point.size() != 2) {
                    return DataResult.error(() -> "a landmark profile point is [distance, height]");
                }
                if (point.get(0) < last) {
                    return DataResult.error(() -> "landmark profile distances must not decrease");
                }
                last = point.get(0);
            }
            return DataResult.success(s);
        }

        LandmarkMath.Mark mark() {
            LandmarkMath.Mark m = new LandmarkMath.Mark();
            m.x = x;
            m.z = z;
            m.radius = radius;
            m.aspect = Math.max(aspect, 0.05);
            m.rotation = rotation;
            m.sides = sides;
            m.smooth = smooth;
            int n = profile.size();
            m.pd = new double[n];
            m.ph = new double[n];
            for (int k = 0; k < n; k++) {
                m.pd[k] = profile.get(k).get(0);
                m.ph[k] = profile.get(k).get(1);
            }
            m.warp = LfMath.clamp(warp, -0.4, 0.4);
            m.warpScale = Math.max(warpScale, 1.0);
            m.lobes = lobes.count;
            m.lobeAmp = lobes.amplitude;
            m.lobeFrom = lobes.from;
            m.lobeTo = lobes.to;
            m.spiralArms = spiral.arms;
            m.spiralAmp = LfMath.clamp(spiral.amplitude, 0.0, 1.0);
            m.spiralTwist = spiral.twist;
            return m.prepare();
        }
    }

    public static final KeyDispatchDataCodec<Landmark> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.NoiseHolder.f_223996_.optionalFieldOf("seed_noise").forGetter(f -> f.seedNoise),
            Codec.LONG.optionalFieldOf("seed").forGetter(f -> f.fixedSeed),
            Codec.LONG.optionalFieldOf("salt", 0L).forGetter(f -> f.salt),
            Landforms.names(LandmarkMath.OUTPUTS).optionalFieldOf("output", LandmarkMath.HEIGHT).forGetter(f -> f.output),
            Spec.CODEC.listOf().fieldOf("landmarks").forGetter(f -> f.specs)
    ).apply(i, Landmark::new)));

    private final Optional<DensityFunction.NoiseHolder> seedNoise;
    private final Optional<Long> fixedSeed;
    private final long salt;
    private final int output;
    private final List<Spec> specs;
    private final LandmarkMath.Mark[] marks;
    private final double min, max;

    Landmark(Optional<DensityFunction.NoiseHolder> seedNoise, Optional<Long> fixedSeed, long salt, int output, List<Spec> specs) {
        super(seedNoise, fixedSeed, salt, output, specs);
        this.seedNoise = seedNoise;
        this.fixedSeed = fixedSeed;
        this.salt = salt;
        this.output = output;
        this.specs = specs;
        this.marks = new LandmarkMath.Mark[specs.size()];
        for (int k = 0; k < marks.length; k++) {
            marks[k] = specs.get(k).mark();
        }
        this.min = LandmarkMath.min(marks, output);
        this.max = LandmarkMath.max(marks, output);
    }

    @Override
    double at(double x, double z) {
        return LandmarkMath.eval(marks, seed, x, z, output);
    }

    @Override
    public DensityFunction m_207456_(DensityFunction.Visitor visitor) {
        Optional<DensityFunction.NoiseHolder> noise = seedNoise.map(visitor::m_213918_);
        if (Landforms.same(seedNoise, noise)) {
            return visitor.m_214017_(this);
        }
        return visitor.m_214017_(new Landmark(noise, fixedSeed, salt, output, specs));
    }

    @Override
    public double m_207402_() {
        return min;
    }

    @Override
    public double m_207401_() {
        return max;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> m_214023_() {
        return CODEC;
    }
}
