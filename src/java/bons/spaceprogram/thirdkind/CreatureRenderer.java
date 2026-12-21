package bons.spaceprogram.thirdkind;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.joml.*;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.*;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.RenderUtils;
import software.bernie.geckolib.core.animation.AnimationState;

public final class CreatureRenderer extends GeoEntityRenderer<CreatureEntity> {
    private final Vector3f normal=new Vector3f();private final Vector4f vertex=new Vector4f();
    private final AnatomyModel anatomy;
    public CreatureRenderer(EntityRendererProvider.Context context){this(context,new AnatomyModel());}
    private CreatureRenderer(EntityRendererProvider.Context context,AnatomyModel model){super(context,model);anatomy=model;addRenderLayer(new GlowLayer(this,model));
        addRenderLayer(new bons.spaceprogram.companions.client.CargoLayer(this));}   // 2.6.18 (lane companions, A14 d m7): a carrier wears its load
    @Override protected float getDeathMaxRotation(CreatureEntity e){return 0;}
    @Override public void m_7392_(CreatureEntity e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
        var camera=Minecraft.m_91087_().f_91063_.m_109153_().m_90583_();double distance=camera.m_82554_(e.m_20182_());
        anatomy.lod=distance>64?2:distance>(e.species.tier==1?24:48)?1:0;   // blocks (Vec3.distanceTo)
        // L6-09 (2.6.12): a baby is drawn at the half size of its hitbox (GeckoLib never scales one; the 5 % of pack members
        // born young were drawn adult-sized for 20 minutes), its shadow too
        float age=e.m_6162_()?.5f:1f;
        // 2.6.18 (space sweep 7, lane herds, A11 b): an elder is drawn at its larger size, its shadow too
        float elder=e.scale();
        anatomy.distance=distance;f_114477_=e.species.width*.45f*age*elder;
        var rig=AnatomyPhysics.rig(e.species);
        drawScale=(float)rig.scale()*age*elder;
        withScale(drawScale);   // the six small creatures are authored at 2x (32 texels per block)
        boolean emit=rig.particles!=null&&distance<=24&&!e.m_21224_()&&!e.m_19880_().contains("bons_vat_display");
        if(emit)for(var p:rig.particles)anatomy.getBone(p.bone).ifPresent(b->b.setTrackingMatrices(true));
        int members=e.colony();
        if(members<=1||e.m_21224_()){
            try{super.m_7392_(e,yaw,partial,stack,buffers,light);if(emit)emit(e,rig);}finally{AnatomyPhysics.restore();}
            return;
        }
        // A11 d: a colony is one animal drawn as four to six, as the Spindrift swarm is drawn as motes: the first member where
        // the animal is, the others around it (stable per individual, drifting slowly), each turned its own way
        long seed=e.m_20148_().getLeastSignificantBits();double t=(e.f_19797_+partial)*.02;
        for(int i=0;i<members;i++){
            double dx=0,dz=0;float turn=0;
            if(i>0){
                double a=(seed>>>(i*7)&1023)/1023.0*java.lang.Math.PI*2+java.lang.Math.sin(t+i)*.35,r=.45+.3*(i%3)+.08*java.lang.Math.sin(t*1.3+i*2);
                dx=java.lang.Math.cos(a)*r;dz=java.lang.Math.sin(a)*r;turn=(float)((seed>>>(i*5)&255)/255.0*80-40);
            }
            double dy=groundOffset(e,dx,dz);
            stack.m_85836_();
            try{
                stack.m_252880_((float)dx,(float)dy,(float)dz);
                if(turn!=0)stack.m_252781_(com.mojang.math.Axis.f_252436_.m_252977_(turn));
                super.m_7392_(e,yaw,partial,stack,buffers,light);
                if(emit&&i==0)emit(e,rig);
            }finally{stack.m_85849_();AnatomyPhysics.restore();}
        }
    }
    /** The scale this frame's creature is drawn at (rig x age x elder), for the bank pivot. */
    private float drawScale=1;
    /** A colony member off the animal's own spot stands on the ground below it when that is within a block and a half. */
    private static double groundOffset(CreatureEntity e,double dx,double dz){
        if(dx==0&&dz==0)return 0;
        var level=e.m_9236_();int x=net.minecraft.util.Mth.m_14107_(e.m_20185_()+dx),z=net.minecraft.util.Mth.m_14107_(e.m_20189_()+dz);
        // 2.8.7 (bug sweep B3): MOTION_BLOCKING; the client keeps no MOTION_BLOCKING_NO_LEAVES map (it read as the floor)
        int top=level.m_6924_(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,x,z);
        double d=top-e.m_20186_();
        return java.lang.Math.abs(d)<=1.5?d:0;
    }
    /** A12 a (2.6.18): flyers bank into their turns (CreatureEntity.roll from the yaw rate; the Tidewing's rule). */
    @Override protected void applyRotations(CreatureEntity e,PoseStack pose,float ageInTicks,float rotationYaw,float partialTick){
        super.applyRotations(e,pose,ageInTicks,rotationYaw,partialTick);
        if(e.f_20919_>0||!e.species.aerial())return;
        float roll=net.minecraft.util.Mth.m_14179_(partialTick,e.rollO,e.roll);
        if(java.lang.Math.abs(roll)<.5F)return;
        float h=e.m_20206_()*.5F/java.lang.Math.max(.05F,drawScale);
        pose.m_252880_(0,h,0);pose.m_252781_(com.mojang.math.Axis.f_252403_.m_252977_(-roll));pose.m_252880_(0,-h,0);
    }
    private static final java.util.Map<CreatureEntity,double[]> NEXT_PUFF=new java.util.WeakHashMap<>();
    /** rig.particles: puffs from a bone's world position, read right after this creature was drawn (the baked bones are
     *  shared by every creature of the model). The Censerling's incense wisp, the Choir Spindle's chord notes. */
    private void emit(CreatureEntity e,AnatomyPhysics.Rig rig){
        double now=e.f_19797_/20.0;double[] next=NEXT_PUFF.get(e);
        if(next==null||next.length!=rig.particles.length){next=new double[rig.particles.length];NEXT_PUFF.put(e,next);}
        var random=e.m_217043_();
        for(int i=0;i<rig.particles.length;i++){var p=rig.particles[i];
            if(now<next[i]||p.bone==null||p.type==null)continue;
            if(p.clips!=null&&p.clips.length>0&&!java.util.Arrays.asList(p.clips).contains(e.currentClip()))continue;
            if(p.not_clips!=null&&java.util.Arrays.asList(p.not_clips).contains(e.currentClip()))continue;
            var bone=anatomy.getBone(p.bone).orElse(null);var id=ResourceLocation.m_135820_(p.type);if(bone==null||id==null)continue;
            if(!(net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES.getValue(id) instanceof net.minecraft.core.particles.SimpleParticleType type))continue;
            next[i]=now+java.lang.Math.max(.05,p.every)*(.75+.5*random.m_188500_());
            var at=bone.getWorldPosition();double[] v=p.velocity!=null&&p.velocity.length==3?p.velocity:new double[3];
            double[] o=p.offset!=null&&p.offset.length==3?p.offset:new double[3];
            for(int n=0;n<java.lang.Math.max(1,p.count);n++)
                e.m_9236_().m_7106_(type,at.x+o[0]+(random.m_188500_()-.5)*2*p.spread,at.y+o[1]+(random.m_188500_()-.5)*2*p.spread,at.z+o[2]+(random.m_188500_()-.5)*2*p.spread,v[0],v[1],v[2]);
        }
    }
    @Override public void renderCube(PoseStack pose,GeoCube cube,VertexConsumer buffer,int light,int overlay,float red,float green,float blue,float alpha){
        float[] normals=SpecimenMeshFactory.normals(cube);if(normals==null){super.renderCube(pose,cube,buffer,light,overlay,red,green,blue,alpha);return;}
        RenderUtils.translateToPivotPoint(pose,cube);RenderUtils.rotateMatrixAroundCube(pose,cube);RenderUtils.translateAwayFromPivotPoint(pose,cube);
        Matrix4f matrix=pose.m_85850_().m_252922_();Matrix3f nmatrix=pose.m_85850_().m_252943_();int n=0;
        for(GeoQuad quad:cube.quads())for(GeoVertex v:quad.vertices()){
            normal.set(normals[n++],normals[n++],normals[n++]);nmatrix.transform(normal).normalize();
            vertex.set(v.position().x(),v.position().y(),v.position().z(),1);matrix.transform(vertex);
            buffer.m_5954_(vertex.x(),vertex.y(),vertex.z(),red,green,blue,alpha,v.texU(),v.texV(),overlay,light,normal.x(),normal.y(),normal.z());
        }
    }

    // ---- client-only helpers the (common) entity calls from its animation controller ----
    private static final java.util.Map<String,software.bernie.geckolib.core.animation.Animation> CLIPS=new java.util.HashMap<>();
    private static software.bernie.geckolib.core.animation.Animation animation(Species s,String clip){
        return CLIPS.computeIfAbsent(s.id+"/"+clip,k->{var baked=GeckoLibCache.getBakedAnimations().get(XenoMod.id("animations/menagerie/"+s.id+".animation.json"));
            return baked==null?null:baked.getAnimation("animation."+s.id+"."+clip);});
    }
    static boolean hasClip(Species s,String clip){return animation(s,clip)!=null;}
    static double clipSeconds(Species s,String clip){var a=animation(s,clip);return a==null?3:a.length()/20;}
    /** C5 sound keyframes: "namespace:event/volume/pitch" (a legal resource location: TACZ parses every mod's animation
     *  files and builds a ResourceLocation from each effect), played locally for creatures near the camera; the old
     *  "namespace:event|volume|pitch" form is still read. (an earlier pass's rc.3 method, merged for 2.7.1.)
     *  X7 (2.6.18, lane voices): an optional fourth number is the cue's range in blocks, "namespace:event/volume/pitch/range"
     *  (default 20, as before); a cue that carries names an event whose sounds.json attenuation matches it. */
    private static final java.util.regex.Pattern NUMBER=java.util.regex.Pattern.compile("\\d+(\\.\\d+)?");
    static void keyframeSound(net.minecraft.world.entity.LivingEntity e,String spec){
        if(spec==null||spec.isEmpty())return;
        var mc=Minecraft.m_91087_();if(mc.f_91073_==null||mc.f_91074_==null)return;
        String name=spec;float volume=1,pitch=1,range=20;
        String[] p=spec.split("\\|");
        if(p.length>1){name=p[0];try{volume=Float.parseFloat(p[1]);if(p.length>2)pitch=Float.parseFloat(p[2]);}catch(NumberFormatException ignored){}}
        else{String[] s=spec.split("/");int n=s.length;
            if(n>=4&&NUMBER.matcher(s[n-1]).matches()&&NUMBER.matcher(s[n-2]).matches()&&NUMBER.matcher(s[n-3]).matches()){
                range=Float.parseFloat(s[n-1]);volume=Float.parseFloat(s[n-3]);pitch=Float.parseFloat(s[n-2]);name=String.join("/",java.util.Arrays.copyOf(s,n-3));}
            else if(n>=3&&NUMBER.matcher(s[n-1]).matches()&&NUMBER.matcher(s[n-2]).matches()){
                volume=Float.parseFloat(s[n-2]);pitch=Float.parseFloat(s[n-1]);name=String.join("/",java.util.Arrays.copyOf(s,n-2));}}
        if(mc.f_91074_.m_20280_(e)>range*range)return;
        var id=ResourceLocation.m_135820_(name);if(id==null)return;
        var sound=net.minecraftforge.registries.ForgeRegistries.SOUND_EVENTS.getValue(id);if(sound==null)return;
        if(e instanceof CreatureEntity c)pitch*=(float)(.94+.12*c.personality()[0]);   // every individual sounds a little different
        mc.f_91073_.m_7785_(e.m_20185_(),e.m_20186_(),e.m_20189_(),sound,net.minecraft.sounds.SoundSource.NEUTRAL,volume,pitch,false);
    }

    /** Glowing pixels from the creature's own _glowmask (per variant texture). */
    static final class GlowLayer extends AutoGlowingGeoLayer<CreatureEntity>{
        private final AnatomyModel model;
        GlowLayer(GeoRenderer<CreatureEntity> renderer,AnatomyModel model){super(renderer);this.model=model;}
        @Override public void render(PoseStack pose,CreatureEntity e,BakedGeoModel baked,RenderType type,MultiBufferSource buffers,VertexConsumer buffer,float partial,int light,int overlay){
            ResourceLocation texture=model.getTextureResource(e);
            if(!model.glows(texture))return;
            var tags=e.m_19880_();
            // A growth-vat display copy (Bons in a Lifetime) sleeps dark while curled...
            if(tags.contains("bons_vat_display"))return;
            if(tags.contains("bons_vat_awake")){
                // ...and once awake glows through a full-light translucent pass: inside a block-entity renderer Oculus drops
                // GeckoLib's emissive type. Asking GeckoLib for its type first registers its processed mask at the same path.
                software.bernie.geckolib.cache.texture.AutoGlowingTexture.getRenderType(texture);
                RenderType glow=RenderType.m_110473_(AnatomyModel.glowmask(texture));
                getRenderer().reRender(baked,pose,buffers,e,glow,buffers.m_6299_(glow),partial,0xF000F0,net.minecraft.client.renderer.texture.OverlayTexture.f_118083_,1,1,1,1);
                return;
            }
            super.render(pose,e,baked,type,buffers,buffer,partial,light,overlay);
        }
    }
    public static final class AnatomyModel extends GeoModel<CreatureEntity>{
        int lod;double distance;
        private final java.util.Map<Species,ResourceLocation[]> paths=new java.util.EnumMap<>(Species.class);
        private static final java.util.Map<Species,ResourceLocation[]> textures=new java.util.EnumMap<>(Species.class);
        private static final java.util.Map<ResourceLocation,Boolean> glow=new java.util.HashMap<>();
        private ResourceLocation[] paths(Species s){return paths.computeIfAbsent(s,k->new ResourceLocation[]{XenoMod.id("geo/menagerie/"+s.id+".geo.json"),XenoMod.id("geo/menagerie/"+s.id+"_lod1.geo.json"),XenoMod.id("geo/menagerie/"+s.id+"_lod2.geo.json"),XenoMod.id("animations/menagerie/"+s.id+".animation.json")});}
        private static final ResourceLocation TEXTURE=XenoMod.id("textures/entity/menagerie_atlas.png");
        private static boolean present(ResourceLocation id){return Minecraft.m_91087_().m_91098_().m_213713_(id).isPresent();}
        static ResourceLocation glowmask(ResourceLocation texture){String p=texture.m_135815_();return new ResourceLocation(texture.m_135827_(),p.substring(0,p.length()-4)+"_glowmask.png");}
        /** 2.7.0 (S1): the homeworld morph's textures in a folder, <id>_<morph>.png, _v1, _v2... whichever exist (empty when
         *  none is painted), cached per folder and species; shared with XenoClient's legacy and lab renderers. */
        private static final java.util.Map<String,ResourceLocation[]> morphs=new java.util.HashMap<>();
        static ResourceLocation[] morphTextures(String dir,String id){
            return morphs.computeIfAbsent(dir+id,k->{
                var list=new java.util.ArrayList<ResourceLocation>();
                for(int i=0;i<=4;i++){var t=WildLife.morphTexture(dir,id,i);if(t==null||!present(t))break;list.add(t);}
                return list.toArray(ResourceLocation[]::new);});
        }
        /** C6: <id>.png, <id>_v1.png, <id>_v2.png... whichever exist; each creature's variant roll picks one.
         *  A creature with its homeworld morph (2.7.0) wears morph variant i instead of base variant i, when painted. */
        @Override public ResourceLocation getTextureResource(CreatureEntity e){
            if(e.morph()>0){
                ResourceLocation[] m=morphTextures("textures/entity/menagerie/",e.species.id);
                if(m.length>0){int roll=e.xenoVariant();return m[e.elder()?m.length-1:roll<0?0:java.lang.Math.floorMod(roll,m.length)];}
            }
            ResourceLocation[] all=textures.computeIfAbsent(e.species,s->{
                var base=XenoMod.id("textures/entity/menagerie/"+s.id+".png");if(!present(base))return new ResourceLocation[]{TEXTURE};
                var list=new java.util.ArrayList<ResourceLocation>();list.add(base);
                for(int i=1;i<=4;i++){var v=XenoMod.id("textures/entity/menagerie/"+s.id+"_v"+i+".png");if(present(v))list.add(v);else break;}
                return list.toArray(ResourceLocation[]::new);});
            // 2.6.18 (lane herds, A11 b): an elder wears its species' last (rarest) pattern
            int roll=e.xenoVariant();return all[e.elder()?all.length-1:roll<0?0:java.lang.Math.floorMod(roll,all.length)];
        }
        boolean glows(ResourceLocation texture){return glow.computeIfAbsent(texture,k->present(glowmask(k)));}
        /** Resource reloads may add or remove textures, glowmasks, clips or rigs. */
        static void forget(){textures.clear();glow.clear();CLIPS.clear();morphs.clear();}
        @Override public RenderType getRenderType(CreatureEntity e,ResourceLocation texture){return AnatomyPhysics.rig(e.species).translucent()?RenderType.m_110473_(texture):super.getRenderType(e,texture);}
        @Override public ResourceLocation getModelResource(CreatureEntity e){return paths(e.species)[lod];}
        @Override public ResourceLocation getAnimationResource(CreatureEntity e){return paths(e.species)[3];}
        @Override public void setCustomAnimations(CreatureEntity e,long id,AnimationState<CreatureEntity> state){AnatomyPhysics.apply(this,e,state,distance);}
    }
}
