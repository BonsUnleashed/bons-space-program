package bons.spaceprogram.planets.mixin;

import bons.spaceprogram.planets.BrineSea;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Space sweep 7, HO6 (2.6.18): Mars' Brine Sea (see {@link BrineSea}). At the end of NoiseChunk's one constructor the
 * chunk's disabled aquifer is rebuilt around {@link BrineSea}'s picker, when the noise settings ask for it; else nothing
 * changes. Every user of the noise chunk's fluid reads that field: the noise fill (NoiseChunk's block state rule reads
 * this.aquifer at each call), the carvers (NoiseChunk.aquifer()) and the single-column noise chunks the generator builds
 * for height queries (iterateNoiseColumn), so all of them see the same sea.
 */
@Mixin(value = NoiseChunk.class, remap = false)
public abstract class BrineSeaMixin {
    @Shadow
    @Final
    @Mutable
    private Aquifer f_188728_;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void bsp_planets$brineSea(int cellCountXZ, RandomState random, int firstX, int firstZ, NoiseSettings noise,
                                      DensityFunctions.BeardifierOrMarker beardifier, NoiseGeneratorSettings settings,
                                      Aquifer.FluidPicker picker, Blender blender, CallbackInfo ci) {
        Aquifer.FluidPicker sea = BrineSea.picker(settings, random, picker, firstX, firstZ, cellCountXZ * noise.m_189213_(),
                noise.m_189213_());
        if (sea != null) {
            this.f_188728_ = Aquifer.m_188374_(sea);
        }
    }
}
