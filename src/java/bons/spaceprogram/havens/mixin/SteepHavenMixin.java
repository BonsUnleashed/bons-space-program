package bons.spaceprogram.havens.mixin;

import java.util.Optional;
import com.google.gson.JsonElement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Candidate-only conservative terrain gate. Never affects other structures. */
@Mixin(Structure.class)
public abstract class SteepHavenMixin {
    @Inject(method="m_262864_",at=@At("RETURN"),cancellable=true,remap=false)
    private void havenFlatSite(Structure.GenerationContext c,CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir){
        ResourceLocation id=c.f_226621_().m_175515_(Registries.f_256944_).m_7981_((Structure)(Object)this);
        if(id==null||!id.m_135827_().equals("bons_space_program")||
            !java.util.Set.of("moon_outpost","mars_outpost","venus_outpost","mercury_outpost","glacio_outpost").contains(id.m_135815_()))return;
        if(cir.getReturnValue().isEmpty())return;
        var stub=cir.getReturnValue().get();
        var pieces=stub.m_226677_();
        String planet=id.m_135815_().replace("_outpost","");
        // 2.6.12 (space sweep 6 L3-i8): the same cells, spread-out ones first (HavenFootprints.spread: same answer, a steep
        // site fails after a few noise columns)
        var footprint=bons.spaceprogram.havens.HavenFootprints.spread(planet);
        int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        // Empty bounding-box margins are not foundations. Transform the exact
        // occupied footprint for each real piece; still no chunk loads/fills.
        for(var piece:pieces.m_192780_().f_192741_()){
          if(!(piece instanceof PoolElementStructurePiece pool)){cir.setReturnValue(Optional.empty());return;}
          for(int[] local:footprint){
            BlockPos under=StructureTemplate.m_74593_(new BlockPos(local[0],-1,local[1]),Mirror.NONE,pool.m_6830_(),BlockPos.f_121853_).m_121955_(pool.m_72646_());
            int x=under.m_123341_(),z=under.m_123343_(),base=under.m_123342_()+1;
            int h=c.f_226622_().m_214096_(x,z,Heightmap.Types.OCEAN_FLOOR_WG,c.f_226629_(),c.f_226624_());
            var below=c.f_226622_().m_214184_(x,z,c.f_226629_(),c.f_226624_()).m_183556_(under.m_123342_());
            if(below.m_60795_()||!below.m_60819_().m_76178_()){cir.setReturnValue(Optional.empty());return;}
            // Heightmap is first air above terrain. Flat ground below the actual
            // generated foundation is still floating, even with zero variation.
            if(h<base||h>base+2){cir.setReturnValue(Optional.empty());return;}
            min=Math.min(min,h);max=Math.max(max,h);
            if(max-min>2){cir.setReturnValue(Optional.empty());return;}
          }
        }
        cir.setReturnValue(Optional.of(new Structure.GenerationStub(stub.f_226669_(),com.mojang.datafixers.util.Either.right(pieces))));
    }
}