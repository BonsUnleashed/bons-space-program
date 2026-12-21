package bons.spaceprogram.companions.client;

import bons.spaceprogram.companions.CompanionData;
import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/** A14 d m7 (2.6.18, lane companions; the companion expansion's "cargo you can see", redone), client: a carrier wears
 *  what it carries. Up to three of its cargo stacks (one item of each, synced: CompanionData.SHOW) lie on its back, in
 *  a row along the longer side of the part that carries them: the Cradleback's middle shell, the Loomkeeper's cabinet,
 *  the Thimblemaw's pouch, the Lode Grazer's back, the Silt Pilgrim's middle dome; under the Haze Comb's pouch they hang.
 *  The candidate drew panniers as extra cubes in the models with the body's own texture (they read as lumps of skin and,
 *  on the Cradleback, sat inside its hatches); this draws the real items and changes no model or texture.
 *  Added to CreatureRenderer by the patch (one line in its constructor). Runs for the one anchor bone of a carrier with
 *  something shown: the anchor's size is measured once from its cubes. */
public final class CargoLayer extends GeoRenderLayer<CreatureEntity> {
    /** bone: the part that carries; below: hang under it; ends: only the two ends of its top (a head on a neck stands in
     *  the middle of the Loomkeeper's cabinet), so at most two stacks. */
    private record Place(String bone,boolean below,boolean ends){}
    private static final Map<Species,Place> PLACES=new EnumMap<>(Species.class);
    static{
        PLACES.put(Species.CRADLEBACK,new Place("shell3",false,false));
        PLACES.put(Species.LOOMKEEPER,new Place("body",false,true));
        PLACES.put(Species.THIMBLEMAW,new Place("pouch",false,false));
        PLACES.put(Species.LODE_GRAZER,new Place("body",false,false));
        PLACES.put(Species.SILT_PILGRIM,new Place("dome_mid",false,false));
        PLACES.put(Species.HAZE_COMB,new Place("pouch",true,false));
    }
    /** min x, y, z, max x, y, z of a baked bone's own cubes, in its render space (blocks). */
    private static final Map<GeoBone,float[]> BOUNDS=new WeakHashMap<>();

    public CargoLayer(GeoRenderer<CreatureEntity> renderer){super(renderer);}

    @Override public void renderForBone(PoseStack pose,CreatureEntity e,GeoBone bone,RenderType type,MultiBufferSource buffers,VertexConsumer buffer,
                                        float partial,int light,int overlay){
        Place place=PLACES.get(e.species);
        if(place==null||bone.isHidden()||!place.bone().equals(bone.getName()))return;
        ItemStack[] shown=CompanionData.shown(e);
        int n=0;for(ItemStack s:shown)if(!s.m_41619_())n++;
        if(place.ends())n=Math.min(n,2);
        if(n==0)return;
        float[] b=BOUNDS.computeIfAbsent(bone,CargoLayer::bounds);
        if(b==null)return;
        boolean alongX=b[3]-b[0]>=b[5]-b[2];
        float span=alongX?b[3]-b[0]:b[5]-b[2],across=alongX?b[5]-b[2]:b[3]-b[0];
        float size=Math.max(.12f,Math.min(.5f,Math.min(span/n,across)*.8f));
        float cx=(b[0]+b[3])/2,cz=(b[2]+b[5])/2,y=place.below()?b[1]-size*.45f:b[4]+size*.06f;
        var items=Minecraft.m_91087_().m_91291_();
        int i=0;
        for(ItemStack s:shown){
            if(s.m_41619_()||i>=n)continue;
            float t=n==1?(place.ends()?-.5f*Math.max(0,span-size):0):(i/(float)(n-1)-.5f)*Math.max(0,span-size);
            pose.m_85836_();
            try{
                pose.m_252880_(alongX?cx+t:cx,y,alongX?cz:cz+t);
                if(!place.below())pose.m_252781_(Axis.f_252529_.m_252977_(-90));   // lying on its back; hanging ones face out
                if(!alongX)pose.m_252781_(Axis.f_252403_.m_252977_(90));
                pose.m_85841_(size,size,size);
                items.m_269128_(s,ItemDisplayContext.FIXED,light,overlay,pose,buffers,e.m_9236_(),e.m_19879_()*31+i);
            }finally{pose.m_85849_();}
            i++;
        }
        buffers.m_6299_(type);   // the creature's own batch goes on (as GeckoLib's BlockAndItemGeoLayer does after its items)
    }
    private static float[] bounds(GeoBone bone){
        float[] b={Float.MAX_VALUE,Float.MAX_VALUE,Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE};
        boolean any=false;
        for(GeoCube cube:bone.getCubes())for(GeoQuad quad:cube.quads())for(GeoVertex v:quad.vertices()){
            var p=v.position();any=true;
            b[0]=Math.min(b[0],p.x());b[1]=Math.min(b[1],p.y());b[2]=Math.min(b[2],p.z());
            b[3]=Math.max(b[3],p.x());b[4]=Math.max(b[4],p.y());b[5]=Math.max(b[5],p.z());
        }
        return any?b:null;
    }
}
