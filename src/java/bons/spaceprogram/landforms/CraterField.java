package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** {@code bons_space_program:crater_field}: see {@link CraterMath} and {@link Landforms}. */
public final class CraterField extends Landforms.Flat {
    record Profile(double depth, double depthExp, double rim, double rimExp, double complexAt, double floor, int terraces,
                   double terraceMix, double peak, double peakWidth, double ejectaPower, double reach) {
        static final Profile DEFAULT = new Profile(0.40, 0.30, 0.085, 0.45, 28.0, 0.55, 4, 0.35, 0.42, 0.13, 3.0, 3.2);
        static final Codec<Profile> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("depth", DEFAULT.depth).forGetter(Profile::depth),
                Codec.DOUBLE.optionalFieldOf("depth_exp", DEFAULT.depthExp).forGetter(Profile::depthExp),
                Codec.DOUBLE.optionalFieldOf("rim", DEFAULT.rim).forGetter(Profile::rim),
                Codec.DOUBLE.optionalFieldOf("rim_exp", DEFAULT.rimExp).forGetter(Profile::rimExp),
                Codec.DOUBLE.optionalFieldOf("complex_at", DEFAULT.complexAt).forGetter(Profile::complexAt),
                Codec.DOUBLE.optionalFieldOf("floor", DEFAULT.floor).forGetter(Profile::floor),
                Codec.INT.optionalFieldOf("terraces", DEFAULT.terraces).forGetter(Profile::terraces),
                Codec.DOUBLE.optionalFieldOf("terrace_mix", DEFAULT.terraceMix).forGetter(Profile::terraceMix),
                Codec.DOUBLE.optionalFieldOf("peak", DEFAULT.peak).forGetter(Profile::peak),
                Codec.DOUBLE.optionalFieldOf("peak_width", DEFAULT.peakWidth).forGetter(Profile::peakWidth),
                Codec.DOUBLE.optionalFieldOf("ejecta_power", DEFAULT.ejectaPower).forGetter(Profile::ejectaPower),
                Codec.DOUBLE.optionalFieldOf("reach", DEFAULT.reach).forGetter(Profile::reach)
        ).apply(i, Profile::new));
    }

    record Rays(double fraction, int countMin, int countMax, double length, double sharpness) {
        static final Rays DEFAULT = new Rays(0.0, 9, 16, 6.0, 6.0);
        static final Codec<Rays> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("fraction", DEFAULT.fraction).forGetter(Rays::fraction),
                Codec.INT.optionalFieldOf("count_min", DEFAULT.countMin).forGetter(Rays::countMin),
                Codec.INT.optionalFieldOf("count_max", DEFAULT.countMax).forGetter(Rays::countMax),
                Codec.DOUBLE.optionalFieldOf("length", DEFAULT.length).forGetter(Rays::length),
                Codec.DOUBLE.optionalFieldOf("sharpness", DEFAULT.sharpness).forGetter(Rays::sharpness)
        ).apply(i, Rays::new));
    }

    public static final KeyDispatchDataCodec<CraterField> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.NoiseHolder.f_223996_.optionalFieldOf("seed_noise").forGetter(f -> f.seedNoise),
            Codec.LONG.optionalFieldOf("seed").forGetter(f -> f.fixedSeed),
            Codec.LONG.optionalFieldOf("salt", 0L).forGetter(f -> f.salt),
            Codec.DOUBLE.fieldOf("cell").forGetter(f -> f.p.cell),
            Codec.DOUBLE.optionalFieldOf("density", 0.5).forGetter(f -> f.p.density),
            Codec.DOUBLE.fieldOf("radius_min").forGetter(f -> f.p.radiusMin),
            Codec.DOUBLE.fieldOf("radius_max").forGetter(f -> f.p.radiusMax),
            Codec.DOUBLE.optionalFieldOf("size_exponent", 1.8).forGetter(f -> f.p.sizeExponent),
            Codec.DOUBLE.optionalFieldOf("jitter", 1.0).forGetter(f -> f.p.jitter),
            Codec.intRange(1, 3).optionalFieldOf("search", 1).forGetter(f -> f.p.search),
            Landforms.names(CraterMath.OUTPUTS).optionalFieldOf("output", CraterMath.HEIGHT).forGetter(f -> f.output),
            Profile.CODEC.optionalFieldOf("profile", Profile.DEFAULT).forGetter(f -> f.profile),
            Rays.CODEC.optionalFieldOf("rays", Rays.DEFAULT).forGetter(f -> f.rays),
            DensityFunction.f_208218_.optionalFieldOf("mask").forGetter(f -> f.mask)
    ).apply(i, CraterField::new)));

    private final Optional<DensityFunction.NoiseHolder> seedNoise;
    private final Optional<Long> fixedSeed;
    private final long salt;
    private final int output;
    private final Profile profile;
    private final Rays rays;
    private final Optional<DensityFunction> mask;
    private final CraterMath.Params p = new CraterMath.Params();
    private final LfMath.Field2 maskField;
    private final double min, max;

    CraterField(Optional<DensityFunction.NoiseHolder> seedNoise, Optional<Long> fixedSeed, long salt, double cell, double density,
                double radiusMin, double radiusMax, double sizeExponent, double jitter, int search, int output, Profile profile,
                Rays rays, Optional<DensityFunction> mask) {
        super(seedNoise, fixedSeed, salt, cell, density, radiusMin, radiusMax, sizeExponent, jitter, search, output, profile, rays, mask);
        this.seedNoise = seedNoise;
        this.fixedSeed = fixedSeed;
        this.salt = salt;
        this.output = output;
        this.profile = profile;
        this.rays = rays;
        this.mask = mask;
        p.cell = Math.max(cell, 4.0);
        p.density = density;
        p.radiusMin = Math.max(radiusMin, 1.0);
        p.radiusMax = Math.max(radiusMax, p.radiusMin);
        p.sizeExponent = Math.max(sizeExponent, 0.05);
        p.jitter = LfMath.clamp(jitter, 0.0, 1.0);
        p.search = search;
        p.depth = profile.depth;
        p.depthExp = profile.depthExp;
        p.rim = profile.rim;
        p.rimExp = profile.rimExp;
        p.complexAt = profile.complexAt;
        p.floor = LfMath.clamp(profile.floor, 0.0, 0.95);
        p.terraces = Math.max(profile.terraces, 0);
        p.terraceMix = LfMath.clamp(profile.terraceMix, 0.0, 1.0);
        p.peak = profile.peak;
        p.peakWidth = Math.max(profile.peakWidth, 0.01);
        p.ejectaPower = profile.ejectaPower;
        p.reach = Math.max(profile.reach, 1.05);
        p.rayFraction = rays.fraction;
        p.rayMin = Math.max(rays.countMin, 1);
        p.rayMax = Math.max(rays.countMax, p.rayMin);
        p.rayLength = Math.max(rays.length, 1.1);
        p.raySharpness = rays.sharpness;
        this.maskField = mask.map(Landforms::field).orElse(null);
        this.min = CraterMath.min(p, output);
        this.max = CraterMath.max(p, output);
    }

    @Override
    double at(double x, double z) {
        return CraterMath.eval(p, seed, x, z, output, maskField);
    }

    @Override
    public DensityFunction m_207456_(DensityFunction.Visitor visitor) {
        Optional<DensityFunction.NoiseHolder> noise = seedNoise.map(visitor::m_213918_);
        // 2.8.7 (bug sweep C1): the mask is read at crater centres, which the chunks around a crater all read; mapped
        // without cache markers it gives every chunk the same, exact answer (Landforms.exact)
        Optional<DensityFunction> mapped = mask.map(m -> Shared.apart(() -> m.m_207456_(Landforms.exact(visitor))));
        if (Landforms.same(seedNoise, noise) && Landforms.same(mask, mapped)) {
            return visitor.m_214017_(this);
        }
        return visitor.m_214017_(new CraterField(noise, fixedSeed, salt, p.cell, p.density, p.radiusMin, p.radiusMax, p.sizeExponent,
                p.jitter, p.search, output, profile, rays, mapped));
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
