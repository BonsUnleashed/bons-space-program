package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.landforms.ColumnBiomeCondition;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.6.18 (space sweep 7, lane outer_engine): SurfaceSystem.buildSurface (m_224648_) hands its BiomeManager argument, the
 * one its surface context's biome getter is made from (biomeManager::getBiome), to the surface condition
 * bons_space_program:column_biome for the length of the call (landforms/ColumnBiomeCondition). It changes nothing in
 * the method; without this hook the condition asks vanilla's biome test for every block (the same blocks, slower).
 */
@Mixin(value = SurfaceSystem.class, remap = false)
public abstract class SurfaceBiomesMixin {
    @Inject(method = "m_224648_(Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/biome/BiomeManager;"
            + "Lnet/minecraft/core/Registry;ZLnet/minecraft/world/level/levelgen/WorldGenerationContext;"
            + "Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/NoiseChunk;"
            + "Lnet/minecraft/world/level/levelgen/SurfaceRules$RuleSource;)V", at = @At("HEAD"), remap = false)
    private void bsp_logistics$enter(RandomState random, BiomeManager biomes, Registry<Biome> registry, boolean legacy,
                                     WorldGenerationContext generation, ChunkAccess chunk, NoiseChunk noise,
                                     SurfaceRules.RuleSource rules, CallbackInfo ci) {
        ColumnBiomeCondition.enter(biomes, chunk);
    }

    @Inject(method = "m_224648_(Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/biome/BiomeManager;"
            + "Lnet/minecraft/core/Registry;ZLnet/minecraft/world/level/levelgen/WorldGenerationContext;"
            + "Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/NoiseChunk;"
            + "Lnet/minecraft/world/level/levelgen/SurfaceRules$RuleSource;)V", at = @At("RETURN"), remap = false)
    private void bsp_logistics$leave(RandomState random, BiomeManager biomes, Registry<Biome> registry, boolean legacy,
                                     WorldGenerationContext generation, ChunkAccess chunk, NoiseChunk noise,
                                     SurfaceRules.RuleSource rules, CallbackInfo ci) {
        ColumnBiomeCondition.leave();
    }
}
