package bons.spaceprogram.havens.mixin;

import com.google.gson.*;
import com.mojang.datafixers.util.Either;
import java.io.InputStreamReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Final, non-loading support check against actual carved terrain before any writes. */
@Mixin(SinglePoolElement.class)
public abstract class HavenFootingMixin {
    @Shadow @Final protected Either<ResourceLocation,StructureTemplate> f_210411_;
    @Unique private static final java.util.Set<String> OLD_PIECES=java.util.concurrent.ConcurrentHashMap.newKeySet();
    @Unique private static JsonObject havenLayout(){
        return bons.spaceprogram.havens.HavenFootprints.LAYOUT;
    }
    @Inject(method="m_213695_",at=@At("HEAD"),cancellable=true,remap=false)
    private void havenFooting(StructureTemplateManager manager,WorldGenLevel level,StructureManager structures,ChunkGenerator generator,BlockPos origin,BlockPos pivot,Rotation rotation,BoundingBox clip,RandomSource random,boolean keepJigsaws,CallbackInfoReturnable<Boolean> cir){
        var id=f_210411_.left().orElse(null);
        if(id==null||!id.m_135827_().equals("bons_space_program"))return;
        String path=id.m_135815_();
        if(!path.endsWith("/outpost"))return;
        String planet=path.substring(0,path.indexOf('/'));
        if(!havenLayout().has(planet))return;
        var decision=bons.spaceprogram.havens.HavenPlacementContext.CURRENT.get();
        // 2.6.0: a piece saved before the expanded havens (2.2.0-2.5.1, the 7 x 6 x 16 havens) keeps its small box; a chunk
        // of it generated now must not queue a whole expanded station over the small one: it places nothing.
        if(decision!=null&&decision.havenBox()!=null){
            var template=f_210411_.right().orElseGet(()->manager.m_230359_(id));
            var expected=template.m_74598_(origin,rotation,BlockPos.f_121853_,Mirror.NONE);
            if(!expected.equals(decision.havenBox())){
                if(OLD_PIECES.add(id+"@"+origin))
                    bons.spaceprogram.BonsSpaceProgram.LOG.info("Bons Space Program [havens]: BSP_HAVEN_OLD_PIECE {} origin={} box={} (saved before the expanded havens): left as it was",id,origin,decision.havenBox());
                cir.setReturnValue(false);return;
            }
        }
        if(level instanceof net.minecraft.server.level.WorldGenRegion region){
            // 2.6.7 (space sweep 5 review W2): Distant Horizons' own generation (its region extends WorldGenRegion and holds the
            // real level) queued stations too, for chunks it builds LODs from and throws away; the world's own generation of
            // those chunks queues the same station when a player comes near, so DH's pass only places nothing
            // 2.6.12 (space sweep 6 L3-02): with the chunk being generated (clip), so a station placed before gets only that
            // chunk's part again when one of its chunks is generated a second time
            if(!region.getClass().getName().startsWith("com.seibel.distanthorizons."))
                bons.spaceprogram.havens.DeferredHavens.enqueue(region.m_6018_(),id,origin,rotation,clip);
            cir.setReturnValue(false);return;
        }
        if(decision!=null&&decision.havenDecision()!=null){
            if(!decision.havenDecision())cir.setReturnValue(false);
            return;
        }
        for(JsonElement cell:havenLayout().getAsJsonObject(planet).getAsJsonArray("footprint")){
            int x=cell.getAsJsonArray().get(0).getAsInt(),z=cell.getAsJsonArray().get(1).getAsInt();
            BlockPos under=StructureTemplate.m_74593_(new BlockPos(x,-1,z),Mirror.NONE,rotation,BlockPos.f_121853_).m_121955_(origin);
            if(!level.m_7232_(under.m_123341_()>>4,under.m_123343_()>>4)||!level.m_8055_(under).m_60783_(level,under,Direction.UP)){
                bons.spaceprogram.BonsSpaceProgram.LOG.info("Bons Space Program [havens]: BSP_HAVEN_FOOTING_REJECT {} origin={} under={} clip={} available={} state={}",id,origin,under,clip,level.m_7232_(under.m_123341_()>>4,under.m_123343_()>>4),(level.m_7232_(under.m_123341_()>>4,under.m_123343_()>>4)?level.m_8055_(under):"missing"));
                if(decision!=null)decision.havenDecision(false);
                cir.setReturnValue(false);return;
            }
        }
        if(decision!=null)decision.havenDecision(true);
    }
}