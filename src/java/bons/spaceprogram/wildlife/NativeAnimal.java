package bons.spaceprogram.wildlife;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

/** AI chooses intent on the server. Animation follows the replicated intent and actual displacement. */
public class NativeAnimal extends PathfinderMob implements GeoEntity {
    public static final class Hunter extends NativeAnimal implements Enemy {
        Hunter(EntityType<? extends NativeAnimal> type, Level level, Kind k) { super(type, level, k); }
    }
    private static final EntityDataAccessor<Integer> INTENT = SynchedEntityData.m_135353_(NativeAnimal.class, EntityDataSerializers.f_135028_);
    private static final int CALM=0, FEED=1, FLEE=2, HUNT=3, STRIKE=4;
    private static final RawAnimation[] MOTION = Arrays.stream(new String[]{"idle","feed","flee","hunt","strike","move","hurt","death","swim"})
            .map(id -> Set.of("death","strike","hurt").contains(id) ? RawAnimation.begin().thenPlayAndHold(id) : RawAnimation.begin().thenLoop(id))
            .toArray(RawAnimation[]::new);
    private static final RawAnimation LEAP=RawAnimation.begin().thenPlayAndHold("leap");
    private static final RawAnimation LAND=RawAnimation.begin().thenPlayAndHold("land");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    public final Kind kind;
    final ResourceLocation geometry, clips;
    private final ResourceLocation[] skins = new ResourceLocation[3];
    private int biteTicks, recovery, grazeTicks, fleeTicks, course, nextHunt;
    private Vec3 waypoint;
    private NativeAnimal anchor;
    private double lastHeading;
    private int searchCooldown, contactDelay;
    private LivingEntity pendingVictim;
    private double contactRadius;
    private void beginStrike(LivingEntity victim,double reach) {
        if (biteTicks>0 || !m_142582_(victim)) return;
        biteTicks=10;
        contactDelay=4;
        pendingVictim=victim;
        contactRadius=reach+.28;
    }
    private void advanceStrike() {
        if (biteTicks>0) biteTicks--;
        if (pendingVictim==null || --contactDelay>0) return;
        LivingEntity victim=pendingVictim;
        pendingVictim=null;
        if (victim==m_5448_() && victim.m_6084_() && m_20280_(victim)<=contactRadius*contactRadius
                && m_142582_(victim)) m_7327_(victim);
    }
    private float oldBank, bank, oldPitch, pitch;
    public float bank(float partial) { return Mth.m_14179_(partial,oldBank,bank); }
    public float tilt(float partial) { return Mth.m_14179_(partial,oldPitch,pitch); }

    @Override public void m_8119_() {
        super.m_8119_();
        if (!m_9236_().m_5776_() || !freeMoving()) return;
        oldBank=bank;
        oldPitch=pitch;
        double dx=m_20185_()-f_19790_, dz=m_20189_()-f_19792_, dy=m_20186_()-f_19791_;
        double speed=Math.hypot(dx,dz);
        double heading=speed<.01?lastHeading:Math.atan2(-dx,dz);
        double turn=Math.sin(heading-lastHeading);
        lastHeading=heading;
        bank += ((float)Math.max(-26,Math.min(26,turn*(kind.flying?85:35)))-bank)*.26F;
        pitch += ((float)Math.max(-31,Math.min(31,Math.toDegrees(Math.atan2(dy,Math.max(.09,speed)))))-pitch)*.2F;
    }

    public NativeAnimal(EntityType<? extends NativeAnimal> type, Level level, Kind kind) {
        super(type,level);
        this.kind=kind;
        String id=kind.id;
        geometry = new ResourceLocation(NativeLife.NS, "geo/native/"+id+".geo.json");
        clips = new ResourceLocation(NativeLife.NS, "animations/native/"+id+".animation.json");
        for (int i=0;i<skins.length;i++) skins[i]=new ResourceLocation(NativeLife.NS,
                "textures/entity/native/"+id+(i==0?"":"_v"+i)+".png");
        // Mob calls registerGoals before the species field is assigned.
        if (!level.m_5776_()) setupGoals();
        // 2.8.7 (bug sweep A3): experience as the creatures these replaced gave (Monster 5; Animal / WaterAnimal 1 to 3)
        f_21364_ = kind.hostile ? 5 : 1 + f_19796_.m_188503_(3);
    }
    ResourceLocation skin() { return skins[Math.floorMod(m_20148_().hashCode(),skins.length)]; }
    @Override protected void m_8097_() {
        super.m_8097_();
        f_19804_.m_135372_(INTENT,CALM);
    }
    private void setupGoals() {
        if (kind.bite>0) {
            f_21346_.m_25352_(1, new HurtByTargetGoal(this));
            if (kind.hostile) f_21346_.m_25352_(2,new NearestAttackableTargetGoal<>(this,Player.class,10,true,false,
                    e -> !kind.volcanic || e.m_20077_() || e.m_20186_() < m_20186_()+2));
            else if (!kind.diet.equals("guard"))
                f_21346_.m_25352_(3,new NearestAttackableTargetGoal<>(this,NativeAnimal.class,24,true,false,
                        e -> e instanceof NativeAnimal n && hunts(n) && f_19797_ >= nextHunt));
        }
        if (kind.flying || kind.liquid) return;
        f_21345_.m_25352_(0,new FloatGoal(this));
        if (kind.bite>0) f_21345_.m_25352_(1,new MeleeAttackGoal(this,1.22,true) {
            @Override protected void m_6739_(LivingEntity victim,double distanceSqr) {
                double reach=m_6639_(victim);
                if (distanceSqr<=reach && m_25564_() && m_142582_(victim)) {
                    m_25563_();
                    beginStrike(victim,Math.sqrt(reach));
                }
            }
        });
        else f_21345_.m_25352_(1,new PanicGoal(this,1.42));
        if (kind.category==MobCategory.CREATURE) {
            f_21345_.m_25352_(2,new AvoidEntityGoal<>(this,NativeAnimal.class,
                    e -> e instanceof NativeAnimal n && n.hunts(this), 10F,1.15,1.5,e->true));
        }
        f_21345_.m_25352_(5,new WaterAvoidingRandomStrollGoal(this,.85));
        f_21345_.m_25352_(6,new LookAtPlayerGoal(this,Player.class,6F));
        f_21345_.m_25352_(7,new RandomLookAroundGoal(this));
    }
    boolean hunts(NativeAnimal other) {
        return other != this && other.kind != null && kind != null && kind.eats(other.kind.id);
    }

    static boolean canPlace(Kind k, LevelAccessor l, MobSpawnType reason, BlockPos p) {
        if (reason==MobSpawnType.SPAWN_EGG || reason==MobSpawnType.COMMAND) return true;
        if (k.hostile && l.m_46791_()==Difficulty.PEACEFUL) return false;
        if (k==Kind.HUSK_COLONY && l instanceof ServerLevelAccessor world) {
            String dim=world.m_6018_().m_46472_().m_135782_().toString();
            if (Set.of("cosmos:marslands","cosmos:venuslands","ad_astra:mars","ad_astra:venus").contains(dim)) return false;
        }
        if (k.liquid) {
            var fluid=k.volcanic ? FluidTags.f_13132_ : FluidTags.f_13131_;
            if (!l.m_6425_(p).m_205070_(fluid)) return false;
            if (k.mode.equals("raft")) return l.m_8055_(p.m_7494_()).m_60795_();
            return !k.mode.equals("deep") || p.m_123342_()<l.m_5736_()-12;
        }
        if (k.flying) return l.m_8055_(p).m_60795_() && l.m_8055_(p.m_7494_()).m_60795_()
                && (k!=Kind.DUSK_CHIME || l.m_46803_(p)<=7);
        if (k==Kind.QUILTLING && (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)) {
            var floor=l.m_8055_(p.m_7495_()).m_60734_();
            String key=bons.spaceprogram.standin.StandIns.key(floor);   // 2.21.0: our stand-ins by Ad Astra's names
            return key.equals("ad_astra:permafrost") || key.equals("bons_space_program:frost_moss")
                    || key.equals("minecraft:grass_block");
        }
        // Keep the Moon's open surface barren.
        return k!=Kind.MARE_SCYTHE || !l.m_45527_(p);
    }

    /** 2.8.7.3: the Scarlet Cleaver and the Mare Scythe took the places of Ad Astra's Martian raptor and star crawler, which
     * vanilla's monster darkness rule kept out of lit places; without it they walked into torch-lit cave bases. Natural
     * spawns only, checked once in the placement test with the spawner's own random, as vanilla does. */
    static boolean darkEnough(Kind k, ServerLevelAccessor l, MobSpawnType reason, BlockPos p, net.minecraft.util.RandomSource r) {
        if (k!=Kind.SCARLET_CLEAVER && k!=Kind.MARE_SCYTHE) return true;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return net.minecraft.world.entity.monster.Monster.m_219009_(l, p, r);
    }
    @Override public boolean m_7301_(net.minecraft.world.effect.MobEffectInstance effect) {
        if (kind==Kind.FUMAROLE_BOAR && bons.spaceprogram.thirdkind.WildLife.acidProof(kind.id,effect)) return false;
        return super.m_7301_(effect);
    }
    @Override public boolean m_5545_(LevelAccessor l,MobSpawnType reason) { return canPlace(kind,l,reason,m_20183_()); }
    @Override public boolean m_6914_(LevelReader l) { return kind.liquid ? l.m_45784_(this) : super.m_6914_(l); }
    @Override public boolean m_6040_() { return kind!=null && (kind.liquid || kind.mode.equals("shore")); }
    @Override protected boolean m_8028_() { return kind!=null && kind.hostile; }
    @Override public boolean m_6785_(double dist) { return kind.category!=MobCategory.CREATURE; }
    public boolean freeMoving() { return kind!=null && (kind.flying || kind.liquid && (kind.volcanic ? m_20077_() : m_20069_())); }

    @Override public boolean m_7327_(Entity victim) {
        boolean hit = super.m_7327_(victim);
        if (hit && !m_9236_().m_5776_()) {
            if (biteTicks==0) biteTicks=9;
            if (victim instanceof NativeAnimal && !victim.m_6084_()) nextHunt=f_19797_+1600;
        }
        return hit;
    }
    private void scan() {
        anchor=null;
        double best=144;
        for (NativeAnimal n:m_9236_().m_6443_(NativeAnimal.class,m_20191_().m_82400_(10),e->e!=this && e.m_6084_())) {
            if (n.hunts(this) && n.m_142582_(this)) {
                fleeTicks=38;
                waypoint=m_20182_().m_82549_(m_20182_().m_82546_(n.m_20182_()).m_82541_().m_82490_(7));
                course=36;
                if (!kind.flying && !kind.liquid) m_21573_().m_26519_(waypoint.f_82479_,waypoint.f_82480_,waypoint.f_82481_,1.4);
                return;
            }
            double d=m_20280_(n);
            if (n.kind==kind && n.m_19879_()<m_19879_() && d<best) { best=d; anchor=n; }
        }
        if (anchor!=null && best>32 && kind.category==MobCategory.CREATURE && !kind.flying && !kind.liquid && m_21573_().m_26571_())
            m_21573_().m_5624_(anchor,.86);
    }
    @Override protected void m_8024_() {
        super.m_8024_();
        advanceStrike();
        if (recovery>0) recovery--;
        if (fleeTicks>0) fleeTicks--;
        LivingEntity target=m_5448_();
        if (target==null && !kind.hostile && (f_19797_+m_19879_())%24==0) scan();
        if (f_20916_>0 && target==null && kind.bite==0) {
            fleeTicks=36;
            LivingEntity threat=m_21188_();
            if (threat!=null && freeMoving()) {
                waypoint=m_20182_().m_82549_(m_20182_().m_82546_(threat.m_20182_()).m_82541_().m_82490_(9));
                course=32;
            }
        }
        if (target!=null || fleeTicks>0 || f_20916_>0) grazeTicks=0;
        else if (grazeTicks>0) grazeTicks--;
        else if (!kind.hostile && m_21573_().m_26571_() && f_19796_.m_188503_(220)==0)
            grazeTicks=30+f_19796_.m_188503_(25);
        if (kind.mode.equals("shore") && m_20069_() && searchCooldown--<=0) {
            // Short shore excursions. Pick only visible water in loaded terrain.
            searchCooldown=42;
            for (int i=0;i<8;i++) {
                BlockPos p=m_20183_().m_7918_(f_19796_.m_188503_(11)-5,0,f_19796_.m_188503_(11)-5);
                if (m_9236_().m_46805_(p) && m_9236_().m_6425_(p).m_205070_(FluidTags.f_13131_)) {
                    m_21573_().m_26519_(p.m_123341_()+.5,p.m_123342_()+.5,p.m_123343_()+.5,1.08); break;
                }
            }
        }
        if (freeMoving()) steer(target);
        else if (grazeTicks>0) m_21573_().m_26573_();
        else if ((kind==Kind.REED_BELL || kind==Kind.CINDER_BOUNCER) && m_20096_() && !m_21573_().m_26571_() && f_19797_%15==0)
            m_20256_(m_20184_().m_82520_(0,.36,0));
        int state = biteTicks>0 ? STRIKE : target!=null ? HUNT : fleeTicks>0 ? FLEE : grazeTicks>0 ? FEED : CALM;
        f_19804_.m_135381_(INTENT,state);
    }
    private void steer(LivingEntity target) {
        Vec3 here=m_20182_();
        if (target!=null) {
            waypoint=target.m_20182_().m_82520_(0,target.m_20206_()*.45,0);
            course=0;
            double reach=1.1 + (m_20205_()+target.m_20205_())*.5;
            if (recovery==0 && m_20280_(target)<reach*reach && m_142582_(target)) {
                beginStrike(target,reach);
                recovery=24;
            }
        } else if (--course<=0 || waypoint==null || here.m_82557_(waypoint)<.8 || f_19862_) {
            course=25+f_19796_.m_188503_(42);
            double a=f_19796_.m_188500_()*Math.PI*2;
            double r=kind.flying?8:4;
            Vec3 focus=anchor!=null && anchor.m_6084_() && m_20280_(anchor)<160 ? anchor.m_20182_() : here;
            if (focus!=here) r*=.42;
            waypoint=focus.m_82520_(r*Math.cos(a),f_19796_.m_188500_()*4-2,r*Math.sin(a));
        }
        Vec3 dir=waypoint.m_82546_(here).m_82541_();
        double v=kind.speed*(grazeTicks>0?.10:target!=null || fleeTicks>0?1.15:.54);
        Vec3 wanted=dir.m_82490_(v);
        BlockPos at=m_20183_();
        if (kind.liquid) {
            var fluid=kind.volcanic ? FluidTags.f_13132_ : FluidTags.f_13131_;
            BlockPos ahead=BlockPos.m_274561_(here.f_82479_+dir.f_82479_,here.f_82480_+.12,here.f_82481_+dir.f_82481_);
            if (!m_9236_().m_6425_(ahead).m_205070_(fluid)) { course=0; wanted=wanted.m_82490_(-.35); }
            double dy=wanted.f_82480_;
            if (kind.mode.equals("raft")) dy=m_9236_().m_6425_(at.m_7494_()).m_205070_(fluid)?.15:(at.m_123342_()+.62-here.f_82480_)*.35;
            else if (kind==Kind.ABYSS_CHANDELIER && here.f_82480_>m_9236_().m_5736_()-10) dy=-.055;
            else if (!m_9236_().m_6425_(at.m_7494_()).m_205070_(fluid)) dy=Math.min(dy,-.06);
            else if (!m_9236_().m_6425_(at.m_7495_()).m_205070_(fluid)) dy=Math.max(dy,.06);
            wanted=new Vec3(wanted.f_82479_,dy,wanted.f_82481_);
        } else if (target==null) {
            if (!m_9236_().m_8055_(at.m_7494_()).m_60795_()) wanted=wanted.m_82520_(0,-.17,0);
            else if (!m_9236_().m_8055_(at.m_7495_()).m_60795_() || !m_9236_().m_8055_(at.m_6625_(2)).m_60795_())
                wanted=new Vec3(wanted.f_82479_,Math.max(.14,wanted.f_82480_),wanted.f_82481_);
            else if ((kind==Kind.FORGE_LACE || kind==Kind.WICK_HUNTER || kind==Kind.DUSK_CHIME)
                    && m_9236_().m_8055_(at.m_6625_(4)).m_60795_()) wanted=wanted.m_82520_(0,-.075,0);
            else if (m_20186_()>m_9236_().m_151558_()-4) wanted=wanted.m_82520_(0,-.2,0);
        }
        if (kind.flying) {
            // A one-block ledge or the lip of a liquid can sit between the old height samples.
            // Look ahead along the actual velocity and abort a low approach before entering it.
            Vec3 projected=here.m_82549_(m_20184_().m_82490_(4)).m_82549_(wanted.m_82490_(4));
            BlockPos ahead=BlockPos.m_274561_(projected.f_82479_,Math.min(here.f_82480_,projected.f_82480_),projected.f_82481_);
            if (m_9236_().m_46805_(ahead) && (!m_9236_().m_6425_(ahead).m_76178_() ||
                    !m_9236_().m_6425_(ahead.m_7495_()).m_76178_())) {
                course=0;
                wanted=new Vec3(-wanted.f_82479_*.45,.22,-wanted.f_82481_*.45);
            }
        }
        Vec3 velocity=m_20184_().m_82490_(.76).m_82549_(wanted.m_82490_(.24));
        m_20256_(velocity);
        if (velocity.m_165925_()>.0001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-velocity.f_82479_,velocity.f_82481_));
            m_146922_(Mth.m_14189_(.23F,m_146908_(),yaw));
            f_20883_=f_20885_=m_146908_();
        }
    }
    // Steering looks several ticks ahead. A bank or a collision can change the
    // path between AI updates, especially for small fliers alongside a lava lip.
    // Test the swept body at the movement step, including the two lower corners.
    private Vec3 flightClearance(Vec3 velocity) {
        Vec3 here=m_20182_();
        double pad=m_20205_()*.5+.17;
        // Limit the probe cost even if a mod supplies a very large impulse.
        double dx=Math.max(-1,Math.min(1,velocity.f_82479_));
        double dy=Math.max(-1,Math.min(1,velocity.f_82480_));
        double dz=Math.max(-1,Math.min(1,velocity.f_82481_));
        int x0=(int)Math.floor(here.f_82479_+Math.min(0,dx)-pad);
        int x1=(int)Math.floor(here.f_82479_+Math.max(0,dx)+pad);
        int z0=(int)Math.floor(here.f_82481_+Math.min(0,dz)-pad);
        int z1=(int)Math.floor(here.f_82481_+Math.max(0,dz)+pad);
        int bottom=(int)Math.floor(here.f_82480_+Math.min(0,dy)-.34);
        int top=(int)Math.floor(here.f_82480_+m_20206_()+Math.max(0,dy));
        for(int x=x0;x<=x1;x++) for(int z=z0;z<=z1;z++) {
            BlockPos foot=new BlockPos(x,bottom,z);
            if (!m_9236_().m_46805_(foot)) continue;
            for(int y=bottom;y<=top;y++) {
                BlockPos p=y==bottom?foot:new BlockPos(x,y,z);
                if (m_9236_().m_6425_(p).m_76178_()) continue;
                // Arrest inward momentum now instead of waiting for the low-pass
                // steering blend. Keep moving away from the offending column.
                double sx=Math.signum(here.f_82479_-(x+.5));
                double sz=Math.signum(here.f_82481_-(z+.5));
                course=0;
                return new Vec3(sx*Math.max(.054,sx*dx*.76),Math.max(.18,dy),sz*Math.max(.054,sz*dz*.76));
            }
        }
        return velocity;
    }
    @Override public void m_7023_(Vec3 travel) {
        if (freeMoving()) {
            // 2.8.7 (bug sweep A1): only where the mob is simulated (isControlledByLocalInstance, as vanilla's travel); a
            // client places a remote mob by the server's position updates and moved it by the synced velocity as well
            // (a 3-tick surge and stop, its bank and wing beat flickering with it)
            if (!m_6109_()) return;
            if (kind.flying && !m_9236_().m_5776_()) m_20256_(flightClearance(m_20184_()));
            m_6478_(MoverType.SELF,m_20184_());
            f_19789_=0;
        } else super.m_7023_(travel);
    }
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        c.add(new AnimationController<>(this,"intent",1,s->{
            double dx=m_20185_()-f_19790_, dy=m_20186_()-f_19791_, dz=m_20189_()-f_19792_;
            double speed=Math.sqrt(dx*dx+dy*dy+dz*dz);
            int i=f_19804_.m_135370_(INTENT);
            if (m_21224_()) i=7;
            else if (f_20916_>4) i=6;
            else if (i==FLEE && kind.mode.equals("shore") && m_20069_()) i=8;
            else if (i==CALM && (m_20069_() || kind.volcanic && m_20077_())) i=8;
            else if (i==CALM && speed>.018) i=5;
            if ((kind==Kind.REED_BELL || kind==Kind.CINDER_BOUNCER) && !m_20096_() && !m_20069_() && i!=4 && i!=6 && i!=7) {
                s.getController().setAnimationSpeed(1);
                return s.setAndContinue(dy>0?LEAP:LAND);
            }
            double rate=1;
            if (i==5 || i==8 || i==FLEE || i==HUNT) {
                double stride=i==8 ? 0 : Stride.groundSpeed(kind.id,i);
                // Only horizontal travel consumes steps. A stationary hunter still breathes.
                double horizontal=Math.hypot(dx,dz);
                if (stride>0 && horizontal<.012) i=CALM;
                else if (stride>0) rate=Math.max(.36,Math.min(2.35,horizontal/stride));
                else rate=Math.max(.65,Math.min(1.7,speed/(kind.speed*.55)));
            }
            s.getController().setAnimationSpeed(rate);
            return s.setAndContinue(MOTION[i]);
        }));
    }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
