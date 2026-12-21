package bons.spaceprogram.extras.mixin;

import bons.spaceprogram.extras.TemplateExtras;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Jigsaw piece placement (SinglePoolElement.place, also the legacy element): tells TemplateExtras which template is being
 * placed, and after a successful pass applies that template's extras for the chunk just written.
 */
@Mixin(SinglePoolElement.class)
public abstract class SinglePoolElementMixin {
    @Shadow
    @Final
    protected Either<ResourceLocation, StructureTemplate> f_210411_;

    private static final String PLACE = "m_213695_(Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;"
            + "Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/StructureManager;"
            + "Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/level/block/Rotation;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;"
            + "Lnet/minecraft/util/RandomSource;Z)Z";

    // 2.6.12 (space sweep 6 L3-07): require 0 (was 1): a missing target is the extras Plugin's warning, not a stop at load
    @Inject(method = PLACE, at = @At("HEAD"), require = 0)
    private void bsp_extras$begin(StructureTemplateManager manager, WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                                  BlockPos pos, BlockPos pivot, Rotation rotation, BoundingBox box, RandomSource random, boolean keepJigsaws,
                                  CallbackInfoReturnable<Boolean> cir) {
        TemplateExtras.begin(f_210411_.left().orElse(null));
    }

    @Inject(method = PLACE, at = @At("RETURN"), require = 0)
    private void bsp_extras$end(StructureTemplateManager manager, WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                                BlockPos pos, BlockPos pivot, Rotation rotation, BoundingBox box, RandomSource random, boolean keepJigsaws,
                                CallbackInfoReturnable<Boolean> cir) {
        TemplateExtras.end(cir.getReturnValueZ(), manager, level, pos, rotation, box, random);
    }

    // 2.6.16 (structures sweep 2): SinglePoolElement.getSettings(Rotation, BoundingBox, boolean); the legacy element calls it too
    private static final String SETTINGS = "m_207169_(Lnet/minecraft/world/level/block/Rotation;"
            + "Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Z)"
            + "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructurePlaceSettings;";

    /**
     * 2.6.16: a template whose extras say "ignore_waterlogging" is placed with keepLiquids off (1.21's
     * liquid_settings "ignore_waterlogging", backported): no block gets water it was not saved with (TemplateExtras).
     */
    @Inject(method = SETTINGS, at = @At("RETURN"), require = 0)
    private void bsp_extras$liquids(Rotation rotation, BoundingBox box, boolean keepJigsaws, CallbackInfoReturnable<StructurePlaceSettings> cir) {
        if (TemplateExtras.ignoresWaterlogging(f_210411_.left().orElse(null))) {
            cir.getReturnValue().m_163782_(false);
        }
    }
}
