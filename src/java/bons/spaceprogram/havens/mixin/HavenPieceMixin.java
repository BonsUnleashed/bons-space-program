package bons.spaceprogram.havens.mixin;

import bons.spaceprogram.havens.*;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A natural piece must not reject some chunk clips and accept later ones.
 *
 * <p>2.6.12 (space sweep 6 L3-07): the element's place call is wrapped (MixinExtras WrapOperation) instead of redirected:
 * a second mod redirecting the same call made the two redirects collide, which stopped both sides at load; wrappers
 * chain. With the havens config's require 0 a missing target is a warning from the havens Plugin, not a stop.
 */
@Mixin(PoolElementStructurePiece.class)
public abstract class HavenPieceMixin implements HavenPlacementDecision {
    @Unique private Boolean havenVerdict;
    @Override public Boolean havenDecision(){return havenVerdict;}
    @Override public void havenDecision(boolean value){havenVerdict=value;}
    @Override public BoundingBox havenBox(){return ((StructurePiece)(Object)this).m_73547_();}
    @Inject(method="<init>(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;Lnet/minecraft/nbt/CompoundTag;)V",at=@At("RETURN"),remap=false)
    private void havenRead(StructurePieceSerializationContext context,CompoundTag tag,CallbackInfo ci){
        if(tag.m_128441_("BspHavenFootingAccepted"))havenVerdict=tag.m_128471_("BspHavenFootingAccepted");
    }
    @Inject(method="m_183620_",at=@At("RETURN"),remap=false)
    private void havenWrite(StructurePieceSerializationContext context,CompoundTag tag,CallbackInfo ci){
        if(havenVerdict!=null)tag.m_128379_("BspHavenFootingAccepted",havenVerdict);
    }
    @WrapOperation(method="m_226509_",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/structure/pools/StructurePoolElement;m_213695_(Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Rotation;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Lnet/minecraft/util/RandomSource;Z)Z"),remap=false)
    private boolean havenPlace(StructurePoolElement element,StructureTemplateManager manager,WorldGenLevel level,StructureManager structures,ChunkGenerator generator,BlockPos origin,BlockPos pivot,Rotation rotation,BoundingBox clip,RandomSource random,boolean keep,Operation<Boolean> original){
        synchronized(this){
            var previous=HavenPlacementContext.CURRENT.get();
            HavenPlacementContext.CURRENT.set(this);
            try{return original.call(element,manager,level,structures,generator,origin,pivot,rotation,clip,random,keep);}
            finally{if(previous==null)HavenPlacementContext.CURRENT.remove();else HavenPlacementContext.CURRENT.set(previous);}
        }
    }
}
