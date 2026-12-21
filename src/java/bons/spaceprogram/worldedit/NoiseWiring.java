package bons.spaceprogram.worldedit;

import bons.spaceprogram.worldedit.mixin.RandomStateAccessor;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * Wires a density function read from data to this world's noises before it is sampled (what vanilla's private
 * RandomState.NoiseWiringHelper does for the noise router). Ported from Lithostitched 1.4.11's NoiseWiringHelper
 * (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt). One difference: the End islands function is left as it is
 * (DensityFunctions.EndIslandDensityFunction is not accessible outside its package without an access transformer); no
 * function sampled by our data uses it.
 */
final class NoiseWiring implements DensityFunction.Visitor {
    private final Map<DensityFunction, DensityFunction> wrapped = new HashMap<>();
    private final boolean useLegacySource;
    private final long seed;
    private final RandomState randomState;
    private final PositionalRandomFactory random;

    NoiseWiring(PlacementCondition.Context context, NoiseGeneratorSettings settings) {
        this.seed = context.seed();
        this.useLegacySource = settings.f_209354_();
        this.randomState = context.randomState();
        this.random = ((RandomStateAccessor) (Object) context.randomState()).bsp$getRandom();
    }

    @Override
    public DensityFunction.NoiseHolder m_213918_(DensityFunction.NoiseHolder noiseHolder) {
        Holder<NormalNoise.NoiseParameters> noiseData = noiseHolder.f_223997_();
        if (this.useLegacySource) {
            if (noiseData.m_203565_(Noises.f_189269_)) {
                return new DensityFunction.NoiseHolder(noiseData, NormalNoise.m_230508_(legacy(0L), new NormalNoise.NoiseParameters(-7, 1.0, 1.0)));
            }
            if (noiseData.m_203565_(Noises.f_189278_)) {
                return new DensityFunction.NoiseHolder(noiseData, NormalNoise.m_230508_(legacy(1L), new NormalNoise.NoiseParameters(-7, 1.0, 1.0)));
            }
            if (noiseData.m_203565_(Noises.f_189286_)) {
                return new DensityFunction.NoiseHolder(noiseData,
                        NormalNoise.m_230511_(this.random.m_224540_(Noises.f_189286_.m_135782_()), new NormalNoise.NoiseParameters(0, 0.0)));
            }
        }
        return new DensityFunction.NoiseHolder(noiseData, this.randomState.m_224560_(noiseData.m_203543_().orElseThrow()));
    }

    @Override
    public DensityFunction m_214017_(DensityFunction densityFunction) {
        return this.wrapped.computeIfAbsent(densityFunction, this::wrapNew);
    }

    private DensityFunction wrapNew(DensityFunction densityFunction) {
        if (densityFunction instanceof BlendedNoise blended) {
            return blended.m_230483_(this.useLegacySource ? legacy(0L) : this.random.m_224540_(new ResourceLocation("terrain")));
        }
        return densityFunction;
    }

    private RandomSource legacy(long noiseSeed) {
        return new LegacyRandomSource(this.seed + noiseSeed);
    }
}
