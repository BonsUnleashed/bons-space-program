package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.wonders.WonderGround;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 2.11.0: ChunkGenerator.tryGenerateStructure starts nothing else where a wonder stands ({@link WonderGround}). */
@Mixin(value = ChunkGenerator.class, remap = false)
public abstract class WonderGroundMixin {
    @Inject(method = "m_223104_(Lnet/minecraft/world/level/levelgen/structure/StructureSet$StructureSelectionEntry;"
            + "Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/core/RegistryAccess;"
            + "Lnet/minecraft/world/level/levelgen/RandomState;"
            + "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;J"
            + "Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/core/SectionPos;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$stepAside(StructureSet.StructureSelectionEntry entry, StructureManager manager, RegistryAccess registries,
                                         RandomState random, StructureTemplateManager templates, long seed, ChunkAccess chunk, ChunkPos pos,
                                         SectionPos section, CallbackInfoReturnable<Boolean> cir) {
        if (WonderGround.taken(entry.f_210026_().m_203334_(), (ChunkGenerator) (Object) this, registries, random, templates, seed, chunk, pos)) {
            cir.setReturnValue(false);
        }
    }
}
