package bons.spaceprogram.thirdkind;

import java.util.*;
import java.io.*;
import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.constant.DataTickets;

/** Visible-entity articulation only. Near feet sample collision at <=10 Hz; no server IK. The 2.6.0 life layer adds
 *  blinking, breathing, ear/antenna flicks, a curious head tilt and a tail wag, all declared per creature in its rig. */
public final class AnatomyPhysics {
    private static final Map<String,Rig> RIGS=new HashMap<>();
    private static final Map<LivingEntity,State> LEGACY=new WeakHashMap<>();
    public static void reload(){RIGS.clear();}
    // Every procedural change is recorded and undone after the creature is drawn (restore()): GeckoLib only rewrites the
    // bones the current clip animates, so an offset left on any other bone would add up frame after frame and leak into
    // the next creature drawn with the same (shared) model. Render thread only.
    private static final int RX=0,RY=1,RZ=2,PX=3,PY=4,PZ=5;
    private static final ArrayList<GeoBone> TOUCHED=new ArrayList<>();private static float[] deltas=new float[64];private static int[] channels=new int[64];
    private static float get(GeoBone b,int ch){return switch(ch){case RX->b.getRotX();case RY->b.getRotY();case RZ->b.getRotZ();case PX->b.getPosX();case PY->b.getPosY();default->b.getPosZ();};}
    private static void put(GeoBone b,int ch,float v){switch(ch){case RX->b.setRotX(v);case RY->b.setRotY(v);case RZ->b.setRotZ(v);case PX->b.setPosX(v);case PY->b.setPosY(v);default->b.setPosZ(v);}}
    private static void nudge(GeoBone b,int ch,float delta){
        if(delta==0)return;put(b,ch,get(b,ch)+delta);int n=TOUCHED.size();
        if(n==deltas.length){deltas=Arrays.copyOf(deltas,n*2);channels=Arrays.copyOf(channels,n*2);}
        TOUCHED.add(b);deltas[n]=delta;channels[n]=ch;
    }
    private static void setTo(GeoBone b,int ch,float value){nudge(b,ch,value-get(b,ch));}
    /** Undo this frame's procedural changes; the renderers call it after drawing each creature. */
    public static void restore(){for(int i=TOUCHED.size()-1;i>=0;i--){GeoBone b=TOUCHED.get(i);put(b,channels[i],get(b,channels[i])-deltas[i]);}TOUCHED.clear();}
    public static final class Leg {String hip,knee,foot;double[] a,b,c;}
    public static final class Chain {String[] bones;String axis;double drag;}
    public static final class Eyes {String[] lids,half;}
    public static final class BreathBone {String bone;double[] rot,pos;}
    public static final class Breath {double rate;BreathBone[] bones;}
    public static final class Twitch {String[] bones;double[] rot,every;double dur;}
    public static final class Tilt {String bone;double deg;}
    public static final class Wag {String[] bones;String axis;double deg,hz;}
    /** A legacy state row: first true state (highest priority) plays its clip; gait = [stride, period, duty] speed-matches it. */
    public static final class StateClip {String state,clip,speed_if;int priority,transition;double speed=1;double[] gait;}
    /** An extra legacy controller (keys only its own bones, drawn over the body clip): rows, else the `otherwise` clip. */
    public static final class Controller {String name,otherwise;int transition;StateClip[] rows;}
    /** Particles from a bone's world position (+ offset in blocks) every `every` seconds, only during `clips` when given
     *  and never during `not_clips`, near the camera. */
    public static final class Emitter {String bone,type;String[] clips,not_clips;double every=.5,spread=.02;double[] velocity,offset;int count=1;}
    public static final class Rig {
        double height,mass,scale=1,seat_height,stride,period,walk_duty,run_duty,run_stride,run_period;boolean translucent;int variants=1;
        Leg[] legs;Chain[] chains;Eyes eyes;Breath breath;Twitch[] twitch;Tilt tilt;Wag wag;StateClip[] state_clips;Controller[] controllers;
        Map<String,String> show_when;double[] look;Emitter[] particles;
        /** Head look limited to [yaw, pitch] degrees when the rig asks (a face that would slide under its own plates). */
        double lookYaw(double radians){return look!=null&&look.length>0&&look[0]>0?JointDynamics.clamp(radians,-Math.toRadians(look[0]),Math.toRadians(look[0])):radians;}
        double lookPitch(double radians){return look!=null&&look.length>1&&look[1]>0?JointDynamics.clamp(radians,-Math.toRadians(look[1]),Math.toRadians(look[1])):radians;}
        public double scale(){return scale>0?scale:1;}
        public boolean translucent(){return translucent;}
    }
    /** The rig of a menagerie species or a legacy specimen (rigs/<id>.json); an empty rig when a creature has none. */
    public static Rig rig(String id){return RIGS.computeIfAbsent(id,k->{
        var resource=Minecraft.m_91087_().m_91098_().m_213713_(XenoMod.id("rigs/"+id+".json"));
        if(resource.isEmpty())return clean(new Rig());
        try(var stream=resource.get().m_215507_();var reader=new InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8)){
            return clean(new Gson().fromJson(reader,Rig.class));
        }catch(IOException|RuntimeException ex){throw new IllegalStateException("Broken anatomy for "+id,ex);}
    });}
    private static Rig clean(Rig r){if(r.legs==null)r.legs=new Leg[0];if(r.chains==null)r.chains=new Chain[0];if(r.twitch==null)r.twitch=new Twitch[0];
        if(r.state_clips!=null)Arrays.sort(r.state_clips,(a,b)->Integer.compare(b.priority,a.priority));
        if(r.controllers!=null)for(var c:r.controllers)if(c.rows!=null)Arrays.sort(c.rows,(a,b)->Integer.compare(b.priority,a.priority));return r;}
    public static Rig rig(Species s){return rig(s.id);}

    private static final class State {
        final Rig rig;final JointDynamics.Spring yaw=new JointDynamics.Spring(),pitch=new JointDynamics.Spring(),bank=new JointDynamics.Spring(),tilt=new JointDynamics.Spring(),wag=new JointDynamics.Spring();
        final JointDynamics.Spring[] chains,feet;final double[] ground,solved=new double[3],twitchStart,twitchNext;
        final Random random;
        double time=-1,bodyYaw,speed,exertion,breathPhase,wagPhase,blinkStart=-9,blinkNext,watched,tiltUntil,tiltNext,tiltSide=1;
        boolean doubleBlink;int contactTick=-100;
        State(Rig rig,int seed){this.rig=rig;random=new Random(seed*0x9E3779B97F4A7C15L);
            chains=new JointDynamics.Spring[rig.chains.length];for(int i=0;i<chains.length;i++)chains[i]=new JointDynamics.Spring();
            feet=new JointDynamics.Spring[rig.legs.length];ground=new double[feet.length];for(int i=0;i<feet.length;i++)feet[i]=new JointDynamics.Spring();
            twitchStart=new double[rig.twitch.length];twitchNext=new double[rig.twitch.length];Arrays.fill(twitchStart,-9);
            for(int i=0;i<twitchNext.length;i++)twitchNext[i]=1+random.nextDouble()*4;blinkNext=.5+random.nextDouble()*3;tiltNext=2+random.nextDouble()*4;}
        double between(double[] range){return range==null||range.length<2?4:range[0]+random.nextDouble()*Math.max(0,range[1]-range[0]);}
    }

    public static void apply(CreatureRenderer.AnatomyModel model,CreatureEntity e,AnimationState<CreatureEntity> animation,double distance){
        Rig rig=rig(e.species);State state=e.visualState instanceof State s&&s.rig==rig?s:new State(rig,e.m_19879_());e.visualState=state;
        double time=(e.f_19797_+animation.getPartialTick())*.05;
        double energy=e.personality()[0];
        // Lid bones are shared by every creature of this model: set them for each one drawn, near or far.
        lids(model,rig,state,time,distance,e.m_21224_()||e.asleep(),e.action()==CreatureEntity.HAPPY,.75+.5*energy);
        if(distance>40||e.m_21224_()){state.time=time;return;}
        double dt=state.time<0?0:JointDynamics.clamp(time-state.time,0,.05);
        double yaw=Math.toRadians(e.f_20883_);double turn=state.time<0?0:JointDynamics.wrap(yaw-state.bodyYaw)/Math.max(dt,.001);
        double speed=e.m_20184_().m_165924_();
        if(state.time>=0&&time-state.time>.5){state.bank.velocity=0;turn=0;}
        EntityModelData look=animation.getData(DataTickets.ENTITY_MODEL_DATA);
        double headYaw=look==null?0:rig.lookYaw(Math.toRadians(look.netHeadYaw())),headPitch=look==null?0:rig.lookPitch(Math.toRadians(look.headPitch()));
        state.yaw.advance(headYaw,dt,12,.9,.65);state.pitch.advance(headPitch,dt,11,.9,.4);
        state.bank.advance(-turn*(e.species.aerial()?.07:.018),dt,9,.85,e.species.aerial()?.22:.08);
        GeoBone head=model.getBone("head").orElse(null),body=model.getBone("body").orElse(null);
        if(head!=null){nudge(head,RY,(float)state.yaw.position);nudge(head,RX,(float)state.pitch.position);}
        if(body!=null)nudge(body,RZ,(float)state.bank.position);
        boolean idle=!e.isBusy()&&speed<.02&&!e.m_20159_();
        LivingEntity owner=e.m_21824_()?e.m_269323_():null;
        // No wag on the owner's shoulder: the Veilkit's tail hangs down the owner's back there.
        life(model,rig,state,e,time,dt,distance,speed,idle,owner!=null&&owner.m_20280_(e)<36&&speed<.16&&!e.isBusy()&&!e.m_20159_(),energy,e.currentClip().equals("idle_alert"));
        if(distance<=24){
            chains(model,rig,state,dt,turn,speed);
            if(e.m_20096_()&&!e.isBusy()&&e.mode()!=CreatureEntity.STAY&&!e.m_20072_())feet(model,e,state,yaw,dt,rig.scale());
        }
        state.time=time;state.bodyYaw=yaw;state.speed=speed;
    }

    /** The same look + life layer for the legacy specimens (Thornback, Bellback, Veilwing), which are not CreatureEntity. */
    public static void applyLegacy(GeoModel<?> model,LivingEntity e,String id,AnimationState<?> animation,double distance,boolean curled){
        Rig rig=rig(id);State state=LEGACY.get(e);if(state==null||state.rig!=rig){state=new State(rig,e.m_19879_());LEGACY.put(e,state);}
        double time=(e.f_19797_+animation.getPartialTick())*.05;
        lids(model,rig,state,time,distance,e.m_21224_()||curled,false,1);
        if(distance>40||e.m_21224_()||curled){state.time=time;return;}
        double dt=state.time<0?0:JointDynamics.clamp(time-state.time,0,.05);
        double yaw=Math.toRadians(e.f_20883_);double turn=state.time<0?0:JointDynamics.wrap(yaw-state.bodyYaw)/Math.max(dt,.001);
        double speed=e.m_20184_().m_165924_();
        if(state.time>=0&&time-state.time>.5)turn=0;
        EntityModelData look=animation.getData(DataTickets.ENTITY_MODEL_DATA);
        double headYaw=look==null?0:rig.lookYaw(Math.toRadians(look.netHeadYaw())),headPitch=look==null?0:rig.lookPitch(Math.toRadians(look.headPitch()));
        state.yaw.advance(headYaw,dt,10,.9,.6);state.pitch.advance(headPitch,dt,10,.9,.4);
        GeoBone head=model.getBone("head").orElse(null);
        if(head!=null){nudge(head,RY,(float)state.yaw.position);nudge(head,RX,(float)state.pitch.position);}
        boolean tame=e instanceof TamableAnimal t&&t.m_21824_()||e instanceof net.minecraft.world.entity.animal.horse.AbstractHorse h&&h.m_30614_();
        var player=Minecraft.m_91087_().f_91074_;
        life(model,rig,state,e,time,dt,distance,speed,speed<.02,tame&&player!=null&&player.m_20280_(e)<25&&speed<.16,.5,false);
        if(distance<=24)chains(model,rig,state,dt,turn,speed);
        state.time=time;state.bodyYaw=yaw;state.speed=speed;
    }

    private static void lids(GeoModel<?> model,Rig rig,State s,double time,double distance,boolean closed,boolean happy,double blinkRate){
        if(rig.eyes==null)return;
        boolean hasHalf=rig.eyes.half!=null&&rig.eyes.half.length>0;
        int level=0;   // 0 open, 1 half, 2 closed
        if(closed)level=2;
        else if(happy)level=hasHalf?1:0;
        else if(distance<=32){
            if(time>=s.blinkNext){s.blinkStart=time;s.doubleBlink=s.random.nextDouble()<.18;
                s.blinkNext=time+(s.doubleBlink?.28:(1.6+s.random.nextDouble()*4.4)/blinkRate);}
            double u=time-s.blinkStart;
            if(u>=0&&u<.16)level=hasHalf?(u<.04||u>=.12?1:2):(u<.13?2:0);
        }
        hide(model,rig.eyes.lids,level!=2);
        if(hasHalf)hide(model,rig.eyes.half,level!=1);
    }
    private static void hide(GeoModel<?> model,String[] bones,boolean hidden){if(bones!=null)for(String n:bones)model.getBone(n).ifPresent(b->b.setHidden(hidden));}

    private static void life(GeoModel<?> model,Rig rig,State s,LivingEntity e,double time,double dt,double distance,double speed,boolean idle,boolean wagging,double energy,boolean alert){
        // Exertion rises quickly while running and fades over ~8 s: breathing speeds up and deepens (panting).
        double bps=speed*20,target=JointDynamics.clamp((bps-2.2)/4,0,1);
        s.exertion+=(target-s.exertion)*Math.min(1,dt/(target>s.exertion?1.5:8));
        if(rig.breath!=null&&rig.breath.bones!=null&&distance<=32){
            double rate=Math.max(4,rig.breath.rate)/60*(1+1.3*s.exertion)*(.9+.2*energy);
            s.breathPhase+=dt*rate*Math.PI*2;
            double w=Math.sin(s.breathPhase)+.18*Math.sin(2*s.breathPhase),amp=1+.9*s.exertion;
            for(BreathBone b:rig.breath.bones){GeoBone bone=model.getBone(b.bone).orElse(null);if(bone==null)continue;add(bone,b.rot,b.pos,w*amp);}
        }
        if(distance>24)return;
        for(int i=0;i<rig.twitch.length;i++){
            Twitch t=rig.twitch[i];
            if(time>=s.twitchNext[i]){s.twitchStart[i]=time;s.twitchNext[i]=time+s.between(t.every)*(alert?.5:1);}
            double dur=t.dur>0?t.dur:.25,u=(time-s.twitchStart[i])/dur;
            if(u<0||u>=1||t.bones==null)continue;
            double f=u<.3?1-Math.pow(1-u/.3,2):1-smooth((u-.3)/.7);
            for(String n:t.bones)model.getBone(n).ifPresent(b->add(b,t.rot,null,f));
        }
        if(rig.tilt!=null){
            // Curious tilt: a player close by, looking straight at it, while it stands idle.
            var player=Minecraft.m_91087_().f_91074_;double goal=0;
            if(player!=null&&idle&&player.m_20280_(e)<36){
                Vec3 to=e.m_20182_().m_82520_(0,e.m_20206_()*.6,0).m_82546_(player.m_146892_()).m_82541_();
                s.watched=player.m_20252_(1).m_82526_(to)>.96?s.watched+dt:Math.max(0,s.watched-dt*2);
                if(s.watched>.8&&time>=s.tiltNext&&time>=s.tiltUntil){s.tiltUntil=time+1.4+s.random.nextDouble()*1.8;s.tiltNext=s.tiltUntil+3+s.random.nextDouble()*5;s.tiltSide=s.random.nextBoolean()?1:-1;}
            }else s.watched=0;
            if(time<s.tiltUntil)goal=Math.toRadians(rig.tilt.deg)*s.tiltSide;
            s.tilt.advance(goal,dt,7,.75,1);
            GeoBone b=model.getBone(rig.tilt.bone==null?"head":rig.tilt.bone).orElse(null);
            if(b!=null)nudge(b,RZ,(float)s.tilt.position);
        }
        if(rig.wag!=null&&rig.wag.bones!=null){
            s.wag.advance(wagging?1:0,dt,4,1,1);
            s.wagPhase+=dt*Math.max(.5,rig.wag.hz)*Math.PI*2;
            double amp=Math.toRadians(rig.wag.deg)*JointDynamics.clamp(s.wag.position,0,1);
            if(amp>1e-4)for(int j=0;j<rig.wag.bones.length;j++){
                GeoBone b=model.getBone(rig.wag.bones[j]).orElse(null);if(b==null)continue;
                float v=(float)(amp*Math.sin(s.wagPhase-j*.7));
                switch(rig.wag.axis==null?"y":rig.wag.axis){case "x"->nudge(b,RX,-v);case "z"->nudge(b,RZ,v);default->nudge(b,RY,-v);}
            }
        }
    }
    /** Adds rot (degrees, animation-JSON convention: GeckoLib negates x and y) and pos (model units) times f. */
    private static void add(GeoBone b,double[] rot,double[] pos,double f){
        if(rot!=null&&rot.length==3){nudge(b,RX,-(float)Math.toRadians(rot[0]*f));nudge(b,RY,-(float)Math.toRadians(rot[1]*f));nudge(b,RZ,(float)Math.toRadians(rot[2]*f));}
        if(pos!=null&&pos.length==3){nudge(b,PX,(float)(pos[0]*f));nudge(b,PY,(float)(pos[1]*f));nudge(b,PZ,(float)(pos[2]*f));}
    }
    private static double smooth(double x){x=JointDynamics.clamp(x,0,1);return x*x*(3-2*x);}
    private static void chains(GeoModel<?> model,Rig rig,State state,double dt,double turn,double speed){
        for(int i=0;i<rig.chains.length;i++){
            Chain chain=rig.chains[i];double target=-turn*.025*chain.drag+(speed-state.speed)*.9;
            state.chains[i].advance(target,dt,7+i%3,.7,.22);
            for(int j=0;j<chain.bones.length;j++){
                GeoBone b=model.getBone(chain.bones[j]).orElse(null);if(b==null)continue;
                float offset=(float)(state.chains[i].position*(1+j*.10));
                nudge(b,chain.axis.equals("y")?RY:chain.axis.equals("x")?RX:RZ,offset);
            }
        }
    }
    private static void feet(CreatureRenderer.AnatomyModel model,CreatureEntity e,State s,double yaw,double dt,double scale){
        boolean sample=e.f_19797_-s.contactTick>=2;double limit=Math.min(.25,e.species.height*.22);
        for(int i=0;i<s.rig.legs.length;i++){
            Leg leg=s.rig.legs[i];GeoBone hip=model.getBone(leg.hip).orElse(null),knee=model.getBone(leg.knee).orElse(null),foot=model.getBone(leg.foot).orElse(null);if(hip==null||knee==null||foot==null)continue;
            double h=hip.getRotX(),k=knee.getRotX(),uy=leg.b[1]-leg.a[1],uz=leg.b[2]-leg.a[2],vy=leg.c[1]-leg.b[1],vz=leg.c[2]-leg.b[2];
            double y=leg.a[1]+uy*Math.cos(h)-uz*Math.sin(h)+vy*Math.cos(h+k)-vz*Math.sin(h+k);
            double z=leg.a[2]+uy*Math.sin(h)+uz*Math.cos(h)+vy*Math.sin(h+k)+vz*Math.cos(h+k);
            if(sample){
                // Existing 10 Hz rays must follow authored shoulder/hip translation; rig joints are model units / 16 at the
                // authored size, so world offsets take the rig's render scale (0.5 for the small creatures).
                double x=(leg.c[0]+hip.getPosX()/16.0)*scale,az=(z+hip.getPosZ()/16.0)*scale;
                double wx=e.m_20185_()+x*Math.cos(yaw)+az*Math.sin(yaw),wz=e.m_20189_()+x*Math.sin(yaw)-az*Math.cos(yaw);
                Vec3 start=new Vec3(wx,e.m_20186_()+limit+.1,wz),end=new Vec3(wx,e.m_20186_()-limit-.1,wz);
                BlockHitResult hit=e.m_9236_().m_45547_(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e));
                s.ground[i]=hit.m_6662_()==HitResult.Type.MISS?0:JointDynamics.clamp(hit.m_82450_().f_82480_-e.m_20186_(),-limit,limit);
            }
            s.feet[i].advance(s.ground[i],dt,18,1,limit);
            // The baked gait now includes 3D support compensation and toe roll.
            // Flat ground must leave that authored pose intact.
            if(Math.abs(s.feet[i].position)<1.0e-5)continue;
            // Preserve the authored swing clearance, adapting its floor without stretching either segment.
            JointDynamics.solveLeg(leg.a,leg.b,leg.c,y+s.feet[i].position/scale,z,s.solved);
            float toe=foot.getRotX();
            setTo(hip,RX,(float)s.solved[0]);setTo(knee,RX,(float)s.solved[1]);setTo(foot,RX,toe+(float)(h+k-s.solved[0]-s.solved[1]));
        }
        if(sample)s.contactTick=e.f_19797_;
    }
    private AnatomyPhysics(){}
}
