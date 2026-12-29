package bons.spaceprogram.thirdkind;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.control.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.ForgeRegistries;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Server-authoritative companion. All work belongs to this loaded entity; no global hooks. */
public final class CreatureEntity extends TamableAnimal implements GeoEntity,PlayerRideableJumping {
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    private static final EntityDataAccessor<Boolean> SUPPORT_REST=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135035_);
    private static final EntityDataAccessor<Integer> FUEL=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    /** C6 (2.6.0): colour/pattern variant roll, chosen once at birth (any int; the client maps it onto the textures it has). */
    private static final EntityDataAccessor<Integer> VARIANT=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    /** 2.7.0 (WildLife): born wild on its world (no owner until tamed with its culture) and its homeworld morph (0 = none). */
    private static final EntityDataAccessor<Boolean> WILD=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135035_);
    private static final EntityDataAccessor<Integer> MORPH=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    /** A11 b (2.6.18, space sweep 7 lane herds): an elder's size (1 = ordinary): hitbox, renderer and seat follow it. */
    private static final EntityDataAccessor<Float> SCALE=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135029_);
    /** A11 d (2.6.18): a colony of small creatures, drawn as this many (0 = one creature). */
    private static final EntityDataAccessor<Integer> COLONY=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    /** A12 (2.6.18): what a wild creature is doing that its client shows: NONE, RESTING (idle_rest held), FEASTING (special
     *  looped), SOARING (banking). */
    private static final EntityDataAccessor<Integer> WILD_STATE=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    /** 2.6.18 (lane companions, A14): what the client draws for companions.CompanionData: the hearts a wild one has (Q13 b),
     *  how full a carrier is and the three stacks it wears (A14 d m7). Numbered here with this class's own data, so no id
     *  depends on which class loads first. Synced data is never saved: no save format changes. */
    public static final EntityDataAccessor<Integer> COMPANION_TRUST=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    public static final EntityDataAccessor<Integer> COMPANION_LOAD=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135028_);
    public static final EntityDataAccessor<ItemStack> COMPANION_SHOW_0=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135033_);
    public static final EntityDataAccessor<ItemStack> COMPANION_SHOW_1=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135033_);
    public static final EntityDataAccessor<ItemStack> COMPANION_SHOW_2=SynchedEntityData.m_135353_(CreatureEntity.class,EntityDataSerializers.f_135033_);
    public static final int NONE=0,RESTING=1,FEASTING=2,SOARING=3;
    /** The elder's extra health (+50 %), one modifier per creature. */
    private static final UUID ELDER_HEALTH=UUID.fromString("6d1c3f2e-2618-4e1d-9b0a-e1de4c0a2618");
    public static final int FOLLOW=0,STAY=1,GUARD=2,REST=0,ATTACK=1,SPECIAL=2,INTERACT=3,HURT=4,JUMP=5,LAND=6,GREET=7,STARTLE=8,HAPPY=9;
    public final Species species;
    private final double[] motion;
    public final SimpleContainer cargo;
    private ItemStack filter=ItemStack.f_41583_;
    private int actionTicks,cooldown,supportCooldown,jumpCooldown,ownerAway,greetCooldown,startleCooldown;
    private float jumpCharge;
    private boolean wasGrounded;
    private LivingEntity committedTarget;
    private ItemEntity courierTarget;
    /** The guarded spot as CompanionNav.spot keeps it, and the world it was given in (2.14.0). */
    private Vec3 guardOrigin;private String guardDim="";
    // Transient render-owned state; never accessed by a server ticker or serialized.
    public Object visualState;
    private double[] personality;
    private int phraseIndex=-1,phraseEnd,stayStart,lastMode=-1;private String phraseClip="idle",lastClip="idle";private boolean sleeping;
    /** L6-01 (2.6.12, server, not saved): ticks a Thimblemaw has ridden another creature, and its wait before the next ride
     *  (Ecology reads it). */
    int rideTicks,rideCooldown;
    /** L6-02 (2.6.12, server): the player this creature was last seen perched on, so its own client hears of each change. */
    private Player perchedOn;
    /** L6-03 (2.6.12, server): the first-tick check for a creature that never went through finalizeSpawn has run. */
    private boolean wildChecked;
    /** A11 a (2.6.18, server): placed by the herd director (entity tag HerdDirector.TAG, read back at load): persistent, so it
     *  takes none of the 20 natural places, and removed by the director once no player is near. */
    private boolean directed;
    /** The synced scale, cached (getDimensions runs inside the vanilla constructor, before the data exists: 0 = 1). */
    private float scaleCache;
    /** A12 a (2.6.18, server): a wild flyer that circles its soaring anchor does not sink (WildLife's soaring). */
    boolean soaring;
    /** Soaring circle (server, not saved): anchor, radius, angle, direction; a flock copies its leader's. */
    Vec3 soarAnchor;double soarRadius,soarAngle,soarBaseY;boolean soarClockwise;long soarUntil;
    /** A12 (server, not saved): a habit a herd shares through its leader (Ecology): the comb wall's place, a caravan's
     *  heading, a lick, a Pilgrim's crack; and until when it holds. */
    Vec3 habitAnchor;long habitUntil;
    /** A12 f (2.6.18, server, not saved): a wild leap (Rift Hopper) along an arc from leapFrom to leapTo. */
    private Vec3 leapFrom,leapTo;private double leapArc;private int leapTick,leapTicks;
    /** A12 a (client): bank angle from the yaw rate, as the Tidewing's. */
    public float roll,rollO;
    private final AnimatableInstanceCache animationCache=GeckoLibUtil.createInstanceCache(this);
    private final Map<String,RawAnimation> animations=new HashMap<>();

    public CreatureEntity(EntityType<? extends CreatureEntity> type,Level level,Species species){
        super(type,level);this.species=species;this.motion=MotionProfile.of(species);
        cargo=new SimpleContainer(species.slots){@Override public boolean m_6542_(Player p){return CreatureEntity.this.m_6084_()&&m_21830_(p)&&m_20280_(p)<64;}};
        if(species.aerial()){
            f_21344_=new FlyingPathNavigation(this,level);f_21342_=new FlyingMoveControl(this,12,true);
            m_21441_(BlockPathTypes.WATER,-1);m_21441_(BlockPathTypes.WALKABLE,0);
            // L6-04 (2.6.12): a floater that lives IN water (the Marrow Lantern in Europa's ocean) paths through it: with water
            // closed to it, wild ones hung motionless and a tame one could not follow its owner through water
            if("IN_WATER".equals(WildTable.PLACEMENT.get(species.id))){m_21441_(BlockPathTypes.WATER,0);m_21441_(BlockPathTypes.WATER_BORDER,0);}
        }else if(species.amphibious()){
            f_21344_=new AmphibiousPathNavigation(this,level);f_21342_=new ShoreMoveControl(this);
            m_21441_(BlockPathTypes.WATER,0);
        }
        configureGoals();m_21530_();
    }
    @Override protected void m_8099_(){} // Species is initialized after the vanilla constructor calls this method.
    private void configureGoals(){
        if(!species.aerial()&&!species.amphibious())f_21345_.m_25352_(0,new FloatGoal(this));
        f_21345_.m_25352_(0,bons.spaceprogram.companions.Breeding.goal(this));   // 2.6.18 (lane companions, A14 b): two in love walk to each other
        f_21345_.m_25352_(1,new CompanionGoal(this));
        f_21345_.m_25352_(5,new LookAtPlayerGoal(this,Player.class,6));
        f_21345_.m_25352_(6,new RandomLookAroundGoal(this));
        if(species.fighter()){
            f_21346_.m_25352_(1,new OwnerHurtByTargetGoal(this));f_21346_.m_25352_(2,new OwnerHurtTargetGoal(this));
            f_21346_.m_25352_(3,new HurtByTargetGoal(this));
        }
        WildLife.addGoals(this,f_21345_,f_21346_);
    }
    @Override protected void m_8097_(){super.m_8097_();f_19804_.m_135372_(SUPPORT_REST,false);f_19804_.m_135372_(MODE,FOLLOW);f_19804_.m_135372_(ACTION,REST);f_19804_.m_135372_(FUEL,0);f_19804_.m_135372_(VARIANT,-1);f_19804_.m_135372_(WILD,false);f_19804_.m_135372_(MORPH,0);
        f_19804_.m_135372_(SCALE,1F);f_19804_.m_135372_(COLONY,0);f_19804_.m_135372_(WILD_STATE,NONE);
        f_19804_.m_135372_(COMPANION_TRUST,0);f_19804_.m_135372_(COMPANION_LOAD,0);   // 2.6.18 (lane companions, A14)
        f_19804_.m_135372_(COMPANION_SHOW_0,ItemStack.f_41583_);f_19804_.m_135372_(COMPANION_SHOW_1,ItemStack.f_41583_);f_19804_.m_135372_(COMPANION_SHOW_2,ItemStack.f_41583_);}
    // ---- 2.6.18 (space sweep 7, lane herds): elders, colonies, the director's mark, wild states
    public float scale(){return scaleCache<=0?1F:scaleCache;}
    /** An elder: larger than its kind (A11 b). The client draws it in its species' last pattern. */
    public boolean elder(){return scale()>1.01F;}
    void setScale(float s){s=Math.max(.5F,Math.min(2.5F,s));scaleCache=s;f_19804_.m_135381_(SCALE,s);m_6210_();}
    /** Makes this creature its herd's elder at the given size when its larger box fits where it stands (A11 b): +50 % health,
     *  healed. False (and nothing changed) when there is no room. */
    boolean becomeElder(net.minecraft.world.level.LevelAccessor level,float s){
        if(elder()||m_6162_())return false;
        var box=m_20191_();double w=species.width*s,h=species.height*s;
        var big=new net.minecraft.world.phys.AABB(m_20185_()-w/2,box.f_82289_,m_20189_()-w/2,m_20185_()+w/2,box.f_82289_+h,m_20189_()+w/2);
        if(!level.m_45756_(this,big))return false;
        setScale(s);
        var health=m_21051_(net.minecraft.world.entity.ai.attributes.Attributes.f_22276_);
        if(health!=null&&health.m_22111_(ELDER_HEALTH)==null)health.m_22125_(new net.minecraft.world.entity.ai.attributes.AttributeModifier(ELDER_HEALTH,"bons_elder",.5,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
        m_21153_(m_21233_());return true;
    }
    public int colony(){return f_19804_.m_135370_(COLONY);}
    void setColony(int n){f_19804_.m_135381_(COLONY,Math.max(0,Math.min(8,n)));}
    public int wildState(){return f_19804_.m_135370_(WILD_STATE);}
    void setWildState(int s){if(wildState()!=s)f_19804_.m_135381_(WILD_STATE,s);}
    public boolean directed(){return directed;}
    void setDirected(boolean d){directed=d;if(d)m_20049_(HerdDirector.TAG);else m_20137_(HerdDirector.TAG);}
    @Override public void m_7350_(EntityDataAccessor<?> key){super.m_7350_(key);if(SCALE.equals(key)){scaleCache=f_19804_.m_135370_(SCALE);m_6210_();}}
    @Override public EntityDimensions m_6972_(Pose pose){EntityDimensions d=super.m_6972_(pose);float s=scale();return s==1F?d:d.m_20388_(s);}
    /** Part 3 (2.6.18, lane herds): a mount a player rides counts as no-gravity on the SERVER only, where vanilla's
     *  floating-vehicle check reads it (ServerGamePacketListenerImpl.handleMoveVehicle: a dedicated server with
     *  allow-flight=false, the vanilla default, kicked a Cathedral Ray's or Tholin Kite's rider after 80 ticks in the air,
     *  "Flying is not enabled"; 2.6.17 fixed the Veilwing the same way, A1). Nothing moves differently: the rider's client
     *  moves a ridden mount (the server does not run its travel), and the synced flag the client reads is left alone; Ad
     *  an assistant's and Cosmic Horizons' gravity keep their say. The save keeps the synced value (see addAdditionalSaveData). */
    @Override public boolean m_20068_(){
        if(super.m_20068_())return true;
        // only the mounts a rider keeps in the air for long: the Ray flies, the Kite glides, the Hopper's long hop; a
        // walking mount (the Strider) keeps vanilla's anti-fly check
        if(species==null||!(species==Species.CATHEDRAL_RAY||species==Species.RIFT_HOPPER||kite()))return false;
        Level level=m_9236_();
        return level!=null&&!level.m_5776_()&&m_146895_() instanceof ServerPlayer rider&&m_6688_()==rider;
    }
    /** A11 d (2.6.18): the small species are drawn to at least 48 blocks (vanilla's rule gave a Thimblemaw 14.5). */
    @Override public boolean m_6783_(double distance){
        if(species!=null&&species.tier==1){double r=48*m_20150_();if(distance<r*r)return true;}
        return super.m_6783_(distance);
    }
    /** A12 f (2.6.18): starts a wild leap along an arc (no gravity sum: the arc is the path, so any world's gravity mod
     *  agrees with it); the fall distance stays 0 for the whole leap. */
    void leap(Vec3 to,double arc,int ticks){leapFrom=m_20182_();leapTo=to;leapArc=arc;leapTicks=Math.max(8,ticks);leapTick=0;m_21573_().m_26573_();beginAction(JUMP,12);}
    public boolean leaping(){return leapTo!=null;}
    private Vec3 arcAt(double t){return leapFrom.m_165921_(leapTo,t).m_82520_(0,4*leapArc*t*(1-t),0);}
    /** After a leap ends (landed, or stopped by a wall or water) no fall counts until it stands again. */
    private boolean leapFall;
    @Override public void m_8107_(){
        if(!m_9236_().m_5776_()){
            if(leapTo!=null){
                leapTick++;
                if(leapTick>leapTicks||leapTick>3&&(m_20096_()||f_19862_||m_20069_())){leapTo=null;leapFall=true;}
                else m_20256_(arcAt(leapTick/(double)leapTicks).m_82546_(arcAt((leapTick-1)/(double)leapTicks)));
                f_19789_=0;
            }else if(leapFall){f_19789_=0;if(m_20096_()||m_20069_())leapFall=false;}
        }
        super.m_8107_();
    }
    public int xenoVariant(){return f_19804_.m_135370_(VARIANT);}
    public void setXenoVariant(int n){f_19804_.m_135381_(VARIANT,Math.floorMod(n,65536));}
    public boolean isWild(){return f_19804_.m_135370_(WILD);}
    public void setWild(boolean wild){f_19804_.m_135381_(WILD,wild);}
    /** L6-03 (2.6.12): a tamed creature is never wild. Every untamed spawn is wild now, so a taming by any path (a serum
     *  conversion, another mod) clears the flag as WildLife.interact does. */
    @Override public void m_7105_(boolean tame){super.m_7105_(tame);if(tame&&!m_9236_().m_5776_()){setWild(false);
        // 2.6.18 (lane herds): a tamed creature leaves the director's care and its colony (a colony tamed is one pet)
        if(directed)setDirected(false);if(colony()>0)setColony(0);setWildState(NONE);soaring=false;}}
    public int morph(){return f_19804_.m_135370_(MORPH);}
    public void setMorph(int n){f_19804_.m_135381_(MORPH,Math.max(0,Math.min(15,n)));}
    @Override public SpawnGroupData m_6518_(ServerLevelAccessor level,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData data,CompoundTag tag){
        WildLife.onSpawn(this,level,reason);
        // 2.6.18 (lane herds, A11 b/c): a natural herd shares one HerdData (calves one in five, the elder at three)
        boolean herd=(reason==MobSpawnType.NATURAL||reason==MobSpawnType.CHUNK_GENERATION)&&!m_21824_();
        SpawnGroupData in=herd&&data==null?HerdData.natural(this):data;
        SpawnGroupData out=super.m_6518_(level,difficulty,reason,in,tag);
        if(herd&&out instanceof HerdData h)h.join(this,level);
        return out;
    }
    /** The spawn placement predicate (WildLife.canSpawn) is the whole rule: Animal's grass-and-daylight check would keep
     *  every creature out of the Martian Hollows. */
    @Override public boolean m_5545_(LevelAccessor level,MobSpawnType reason){return true;}
    @Override public boolean m_7301_(MobEffectInstance effect){return !WildLife.acidProof(species.id,effect)&&super.m_7301_(effect);}
    /** C7: stable per individual (from its UUID): energy, curiosity, tidiness, laziness, quirkiness, each 0..1. */
    public double[] personality(){
        if(personality==null){UUID u=m_20148_();long h=u.getMostSignificantBits()*0x9E3779B97F4A7C15L^u.getLeastSignificantBits();
            personality=new double[5];for(int i=0;i<5;i++)personality[i]=((h>>>(i*12))&4095)/4095.0;}
        return personality;
    }
    /** The clip the body controller chose last frame (client presentation state, read by the life layer). */
    public String currentClip(){return lastClip;}
    /** Eyes closed: napping/sleeping, or curled in a growth vat. */
    public boolean asleep(){return sleeping&&lastClip.equals("idle_rest")||m_19880_().contains("bons_vat_display");}
    public int mode(){return f_19804_.m_135370_(MODE);}
    public int action(){return f_19804_.m_135370_(ACTION);}
    public boolean supportResting(){return f_19804_.m_135370_(SUPPORT_REST);}
    public int fuel(){return f_19804_.m_135370_(FUEL);}
    public void setFuel(int n){f_19804_.m_135381_(FUEL,Math.max(0,Math.min(12,n)));}
    public void setMode(int n){mode(n);if(n==GUARD&&!m_9236_().m_5776_()){guardOrigin=bons.spaceprogram.companions.CompanionNav.spot(this);guardDim=m_9236_().m_46472_().m_135782_().toString();}}
    /** The guarded spot in the world now, or null. */
    private Vec3 guarded(){return bons.spaceprogram.companions.CompanionNav.world(m_9236_(),guardOrigin,guardDim);}
    private void mode(int n){n=bons.spaceprogram.companions.CompanionPolicy.mode(n);f_19804_.m_135381_(MODE,n);m_21839_(n==STAY);guardOrigin=m_20182_();guardDim="";m_6710_(null);f_21344_.m_26573_();}   // 2.6.18 (lane companions, A14 d): also HOME 3, WORK 4
    public void beginAction(int a,int ticks){if(m_9236_().m_5776_())return;f_19804_.m_135381_(ACTION,a);bons.spaceprogram.companions.Companions.react(this,a);   // 2.6.18 (lane companions, A14 d m5): reaction voices
        double seconds=switch(a){case INTERACT->motion[2];case SPECIAL->motion[3];case GREET->motion.length>8?motion[8]:2.0;case STARTLE->motion.length>9?motion[9]:1.0;case HAPPY->motion.length>10?motion[10]:1.6;default->-1;};
        actionTicks=Math.max(1,seconds>0?(int)Math.round(seconds*20):ticks);}
    public boolean isBusy(){return action()!=REST;}
    public boolean validEnemy(LivingEntity other){return other!=null&&other!=this&&other.m_6084_()&&!other.m_5833_()&&!m_7307_(other)&&!(other instanceof Player p&&(p.m_7500_()||p.m_5833_()));}
    @Override public boolean m_7307_(Entity other){
        if(other==this)return true;
        UUID owner=m_21805_();
        if(owner!=null&&(owner.equals(other.m_20148_())||(other instanceof OwnableEntity o&&owner.equals(o.m_21805_()))))return true;   // 2.14.0: horses and the like too
        if(isWild()&&other instanceof CreatureEntity c&&c.isWild()&&c.species==species)return true;   // a wild herd sticks together
        return super.m_7307_(other);
    }
    @Override public boolean m_7757_(LivingEntity target,LivingEntity owner){return species!=null&&species.fighter()&&validEnemy(target)&&!(target instanceof net.minecraft.world.entity.animal.horse.AbstractHorse h&&h.m_30614_());}   // 2.14.0: no tame horse, as a wolf
    // 2.6.18 (lane companions, A14 b): breeding: two tame adults of one species and one owner, fed their culture by the owner
    @Override public AgeableMob m_142606_(ServerLevel level,AgeableMob mate){return bons.spaceprogram.companions.Breeding.offspring(this,level,mate);}
    @Override public boolean m_6898_(ItemStack stack){return bons.spaceprogram.companions.Breeding.food(this,stack);}
    @Override public boolean m_7848_(net.minecraft.world.entity.animal.Animal other){return bons.spaceprogram.companions.Breeding.canMate(this,other)&&super.m_7848_(other);}
    @Override public boolean m_6785_(double distance){return false;}
    /** 2.7.0: a WILD creature reports no persistence so the natural spawner counts it toward the mob cap (it leaves
     *  persistent mobs out of its count: with the constructor's setPersistenceRequired, census W2 kept spawning wild
     *  ones without limit on Mars); it still never despawns, removeWhenFarAway being false. Tamed: persistent again. */
    @Override public boolean m_21532_(){return (!isWild()||directed)&&super.m_21532_();}   // 2.6.18: the director's are persistent
    /** 2.7.0: a creature that spawns IN water (Brine Button, Marrow Lantern) is not obstructed by the water around it.
     *  Mob's rule refuses every spawn whose box touches a liquid unless the mob is a WaterAnimal: census W3 refused 2,672
     *  of 2,672 Brine Button spawns on Europa. */
    @Override public boolean m_6914_(net.minecraft.world.level.LevelReader level){
        return species!=null&&"IN_WATER".equals(WildTable.PLACEMENT.get(species.id))?level.m_45784_(this):super.m_6914_(level);
    }
    // 2.7.0: species that live IN water (the Marrow Lantern floats in Europa's ocean) breathe there too: census W4 drowned 3 of 3
    @Override public boolean m_6040_(){return species!=null&&(species.amphibious()||"IN_WATER".equals(WildTable.PLACEMENT.get(species.id)))||super.m_6040_();}
    @Override public Packet<ClientGamePacketListener> m_5654_(){return NetworkHooks.getEntitySpawningPacket(this);}
    // X7 (2.6.18, space sweep 7 lane voices): a voice of its own (voices/Voices: an ambient call, hurt and death sounds
    // heard as far as the animal is big, an elder deeper), the big walkers' footfalls; each falls back to vanilla's sound
    @Override protected net.minecraft.sounds.SoundEvent m_7515_(){return bons.spaceprogram.voices.Voices.sound(this,"ambient",null);}
    @Override protected net.minecraft.sounds.SoundEvent m_7975_(DamageSource source){return bons.spaceprogram.voices.Voices.sound(this,"hurt",super.m_7975_(source));}
    @Override protected net.minecraft.sounds.SoundEvent m_5592_(){return bons.spaceprogram.voices.Voices.sound(this,"death",super.m_5592_());}
    @Override public int m_8100_(){return bons.spaceprogram.voices.Voices.interval(this,super.m_8100_());}
    @Override public float m_6100_(){return bons.spaceprogram.voices.Voices.pitch(this,super.m_6100_());}
    @Override protected void m_7355_(net.minecraft.core.BlockPos pos,net.minecraft.world.level.block.state.BlockState state){super.m_7355_(pos,state);bons.spaceprogram.voices.Voices.footfall(this);}

    @Override public InteractionResult m_6071_(Player player,InteractionHand hand){
        InteractionResult wild=WildLife.interact(this,player,hand);if(wild!=null)return wild;   // 2.7.0: taming a wild one with its culture
        InteractionResult care=bons.spaceprogram.companions.Companions.interact(this,player,hand);if(care!=null)return care;   // 2.6.18 (lane companions, A14 a, b): plant feed, the owner's culture
        ItemStack held=player.m_21120_(hand);
        if(!m_21830_(player))return super.m_6071_(player,hand);
        if(m_9236_().m_5776_())return InteractionResult.SUCCESS;
        if(held.m_41619_()&&player.m_6144_()){
            if(m_20159_()){m_8127_();setMode(FOLLOW);}else{setMode((mode()+1)%3);if(!isBusy())beginAction(INTERACT,20);} // C7: acknowledges the order (2.6.18: the three quick orders; home and work by panel or /companion)
            player.m_5661_(Component.m_237115_("message.bons_space_program.mode."+mode()),true);return InteractionResult.CONSUME;
        }
        if(held.m_41720_()==XenoMod.CONTENT.get(species.culture+"_culture").get()){
            if(fuel()<12||m_21223_()<m_21233_()){
                if(!player.m_7500_())held.m_41774_(1);setFuel(fuel()+3);m_5634_(species.tier*3);beginAction(HAPPY,32);
                player.m_5661_(Component.m_237110_("message.bons_space_program.fuel",fuel()),true);
            }return InteractionResult.CONSUME;
        }
        if(species.role==Species.Role.COURIER&&!held.m_41619_()){
            filter=held.m_41777_();filter.m_41764_(1);player.m_5661_(Component.m_237110_("message.bons_space_program.filter",filter.m_41786_()),true);beginAction(INTERACT,24);return InteractionResult.CONSUME;
        }
        if(!held.m_41619_())return super.m_6071_(player,hand);
        if(species.mount()&&!m_20160_()){setMode(FOLLOW);player.m_7998_(this,true);return InteractionResult.CONSUME;}
        if(species.role==Species.Role.SCOUT){if(!player.m_20160_()){m_7998_(player,true);beginAction(INTERACT,20);}return InteractionResult.CONSUME;}
        if(species.slots>=9){
            int rows=species.slots/9;
            MenuType<?> type=rows==1?MenuType.f_39957_:rows==2?MenuType.f_39958_:MenuType.f_39959_;
            player.m_5893_(new SimpleMenuProvider((id,inv,p)->new ChestMenu(type,id,inv,cargo,rows),m_5446_()));beginAction(INTERACT,30);return InteractionResult.CONSUME;
        }
        if(species.role==Species.Role.COURIER){deliver(player);beginAction(INTERACT,24);return InteractionResult.CONSUME;}
        if(activateSupport(player))return InteractionResult.CONSUME;
        if(!isBusy())beginAction(HAPPY,32);   // C7: petted with an empty hand
        player.m_5661_(Component.m_237110_("message.bons_space_program.status",Component.m_237115_("message.bons_space_program.mode."+mode()),fuel()),true);
        return InteractionResult.CONSUME;
    }
    public boolean activateSupport(Player owner){
        if(!m_21830_(owner)||m_20280_(owner)>36||fuel()<=0||supportCooldown>0)return false;
        String effect;int ticks;int level=0;
        switch(species.role){
            case HEALER->{if(owner.m_21223_()>=owner.m_21233_())return false;effect="regeneration";ticks=160;}
            case BREATHER->{effect="water_breathing";ticks=1200;}
            case BUFFER->{effect="resistance";ticks=600;}
            default->{return false;}
        }
        owner.m_7292_(new MobEffectInstance(ForgeRegistries.MOB_EFFECTS.getValue(new net.minecraft.resources.ResourceLocation("minecraft",effect)),ticks,level));
        setFuel(fuel()-1);f_19804_.m_135381_(SUPPORT_REST,true);supportCooldown=species.role==Species.Role.HEALER?240:400;beginAction(SPECIAL,32);return true;
    }
    private void deliver(Player p){
        if(species.slots!=1||cargo.m_7983_())return;
        ItemStack stack=cargo.m_8020_(0).m_41777_();p.m_150109_().m_36054_(stack);cargo.m_6836_(0,stack); // remainder stays owned, never duplicated/dropped on a full inventory
    }
    private void courier(Player owner){
        if(filter.m_41619_()||mode()!=FOLLOW||m_20280_(owner)>100){courierTarget=null;return;}if(isBusy())return;
        if(!cargo.m_7983_()){if(m_20280_(owner)<5){deliver(owner);beginAction(INTERACT,18);}return;}
        ItemEntity nearest=null;double distance=25;
        for(ItemEntity item:m_9236_().m_6443_(ItemEntity.class,m_20191_().m_82400_(5),i->i.m_6084_()&&!i.m_32063_()&&ItemStack.m_150942_(i.m_32055_(),filter))){
            double d=m_20280_(item);if(d<distance&&m_142582_(item)){nearest=item;distance=d;}
        }
        if(nearest==null){courierTarget=null;return;}
        CompoundTag ownership=new CompoundTag();nearest.m_7380_(ownership);
        if(ownership.m_128403_("Owner")&&!owner.m_20148_().equals(ownership.m_128342_("Owner"))){courierTarget=null;return;}
        courierTarget=nearest;if(distance>1.2){f_21344_.m_5624_(nearest,1.15);return;}
        ItemStack remaining=cargo.m_19173_(nearest.m_32055_().m_41777_());
        if(remaining.m_41619_())nearest.m_146870_();else nearest.m_32045_(remaining);courierTarget=null;beginAction(INTERACT,20);
    }
    @Override public void m_8119_(){
        double incomingY=m_20184_().f_82480_;
        super.m_8119_();
        if(m_9236_().m_5776_()){   // 2.6.18 (lane herds, A12 a): flyers bank into their turns, as the Tidewing does
            if(species.aerial()){rollO=roll;float rate=net.minecraft.util.Mth.m_14177_(m_146908_()-f_19859_);
                roll=net.minecraft.util.Mth.m_14179_(.12F,roll,net.minecraft.util.Mth.m_14036_(rate*6F,-35F,35F));}
            return;
        }
        if(!m_6084_())return;
        if(xenoVariant()<0)setXenoVariant(f_19796_.m_188503_(65536));   // C6: chosen at birth (or on the first load of an older creature)
        if(cooldown>0)--cooldown;if(supportCooldown>0 && --supportCooldown==0)f_19804_.m_135381_(SUPPORT_REST,false);if(jumpCooldown>0)--jumpCooldown;
        if(actionTicks>0){
            if(action()==ATTACK&&actionTicks==species.recovery())impact();
            if(--actionTicks==0){f_19804_.m_135381_(ACTION,REST);committedTarget=null;}
        }
        boolean ground=m_20096_();
        if(ground&&!wasGrounded&&incomingY<-.12&&!isBusy())beginAction(LAND,10);
        wasGrounded=ground;
        if(m_20159_()&&m_20202_() instanceof Player p&&(!m_21830_(p)||p.m_6144_()||p.m_20072_()||!p.m_6084_()))m_8127_();
        // L6-02 (2.6.12): the Veilkit hops off its owner's shoulder at a portal block (Entity.canChangeDimensions refuses a
        // player who carries a passenger: the End portal let its owner nowhere), and the owner's own client is told of every
        // perch change (vanilla sends a player's passengers only to the players tracking it, never to that player, so the
        // owner saw the Veilkit frozen where it had stood). It stays behind at the portal like any pet.
        if(m_20202_() instanceof Player carrier&&carrier.m_9236_().m_46847_(carrier.m_20191_().m_82400_(.25)).anyMatch(s->s.m_204336_(BlockTags.f_13075_)))m_8127_();
        Player perch=m_20202_() instanceof Player carrier?carrier:null;
        if(perch!=perchedOn){sendPassengers(perchedOn);sendPassengers(perch);perchedOn=perch;}
        // L6-01 (2.6.12): a Thimblemaw riding a Lode Grazer (Ecology) gets off after 30-60 s, and at once when either of the
        // pair is no longer wild; the pair used to stay together for good with neither's goals running (and was saved that
        // way: such pairs come apart here too after their load)
        if(rideCooldown>0)--rideCooldown;
        if(species==Species.THIMBLEMAW&&m_20202_() instanceof CreatureEntity mount){
            if(!isWild()||!mount.isWild()||++rideTicks>600+Math.floorMod(m_20148_().hashCode(),600)){m_8127_();rideTicks=0;rideCooldown=2400;}
        }else rideTicks=0;
        // L6-03 (2.6.12): a creature that never went through finalizeSpawn (/summon with data, an egg-spawned one saved by
        // 2.6.11 or earlier) and has no owner turns wild at its first tick here; NoAI and bons_* tagged copies stay as they are
        if(!wildChecked){wildChecked=true;
            if(!isWild()&&!m_21824_()&&!m_21525_()&&m_19880_().stream().noneMatch(t->t.startsWith("bons_")))WildLife.onSpawn(this,(ServerLevel)m_9236_(),MobSpawnType.COMMAND);}
        if((f_19797_+m_19879_())%20!=0)return;
        LivingEntity owner=m_269323_();
        reactions(owner);
        bons.spaceprogram.companions.Companions.second(this,owner);   // 2.6.18 (lane companions, A14): products, trust, cargo shown, routines, jobs
        if(owner instanceof Player p&&p.m_6084_()){
            if(species.role==Species.Role.COURIER)courier(p);
            if(species.role==Species.Role.SCOUT&&m_20159_()&&supportCooldown==0){
                // 2.6.17 (bug sweep): a scout warns of any hostile (Enemy): the Hollow Lurker is no Monster subclass
                var enemies=m_9236_().m_6443_(LivingEntity.class,m_20191_().m_82400_(8),e->e instanceof net.minecraft.world.entity.monster.Enemy&&validEnemy(e));
                if(enemies.stream().anyMatch(this::m_142582_)){beginAction(SPECIAL,30);supportCooldown=120;p.m_5661_(Component.m_237115_("message.bons_space_program.alert"),true);}
            }
            if(mode()==GUARD&&species.fighter()&&m_5448_()==null&&!m_20160_()){
                Monster nearest=null;double d=64;
                for(Monster enemy:m_9236_().m_6443_(Monster.class,m_20191_().m_82400_(8),this::validEnemy))if(m_20280_(enemy)<d&&m_142582_(enemy)){nearest=enemy;d=m_20280_(enemy);}
                m_6710_(nearest);
            }
        }
    }
    /** C7, every 20 ticks: greets its owner after 30 s apart; non-fighters startle at a close monster or a stranger
     *  sprinting at them. Cheap: two small box queries for non-fighters only, none while busy or riding. */
    private void reactions(LivingEntity owner){
        if(greetCooldown>0)greetCooldown-=20;if(startleCooldown>0)startleCooldown-=20;
        if(isBusy()||m_20159_()||m_20160_())return;
        if(owner instanceof Player p&&p.m_6084_()){
            double d=m_20280_(p);
            if(d>144)ownerAway=Math.min(ownerAway+20,72000);
            else{if(ownerAway>=600&&d<49&&greetCooldown<=0){beginAction(GREET,40);greetCooldown=1200;}ownerAway=0;}
        }else if(m_21824_())ownerAway=Math.min(ownerAway+20,72000);
        if(species.fighter()||startleCooldown>0||isBusy())return;
        // 2.6.17 (bug sweep): any hostile (Enemy) startles a non-fighter, as a Monster did (the Hollow Lurker is none)
        boolean scare=!m_9236_().m_6443_(LivingEntity.class,m_20191_().m_82400_(3),m->m instanceof net.minecraft.world.entity.monster.Enemy&&m.m_6084_()&&m_142582_(m)).isEmpty();
        if(!scare){UUID mine=m_21805_();scare=!m_9236_().m_6443_(Player.class,m_20191_().m_82400_(4),p->p.m_20142_()&&!p.m_5833_()&&!p.m_20148_().equals(mine)).isEmpty();}
        if(scare){beginAction(STARTLE,20);startleCooldown=600;}
    }
    public boolean startAttack(LivingEntity target){   // 2.6.18: public for companions.CompanionRoles (lane companions)
        if(cooldown>0||isBusy()||!validEnemy(target)||!m_142582_(target)||species.ranged()&&fuel()==0)return false;
        committedTarget=target;beginAction(ATTACK,species.windup()+species.recovery());cooldown=species.windup()+species.recovery()+8;
        if(species.role==Species.Role.SKIRMISHER&&m_20096_()){
            Vec3 v=target.m_20182_().m_82546_(m_20182_()).m_82541_();m_20334_(v.f_82479_*.35,.3,v.f_82481_*.35);
        }
        return true;
    }
    private void impact(){
        LivingEntity target=committedTarget;if(!validEnemy(target)||!m_142582_(target))return;
        if(species.ranged()){
            if(m_20280_(target)>576||fuel()==0)return;setFuel(fuel()-1);
            if("jovian_bell".equals(species.id)){Ecology.discharge(this,target);return;}   // 2.7.0: a lightning strike, not a dart
            MarrowDart.fire(this,target,species.role==Species.Role.MARKSMAN);return;
        }
        if(m_20280_(target)>Math.pow(species.reach()+target.m_20205_()*.5,2))return;
        super.m_7327_(target);
        if(species.role==Species.Role.DEFENDER){
            target.m_147240_(1.1,m_20185_()-target.m_20185_(),m_20189_()-target.m_20189_());
            for(LivingEntity other:m_9236_().m_6443_(LivingEntity.class,m_20191_().m_82400_(2.3),e->e!=target&&validEnemy(e)&&e instanceof Monster)){
                if(m_142582_(other)){other.m_6469_(m_269291_().m_269333_(this),3);other.m_147240_(.6,m_20185_()-other.m_20185_(),m_20189_()-other.m_20189_());}
            }
        }
    }
    @Override public boolean m_6469_(DamageSource source,float amount){
        Entity attacker=source.m_7639_();
        if(attacker!=null&&m_7307_(attacker))return false;
        if(species!=null&&attacker!=null){
            Vec3 toward=attacker.m_20182_().m_82546_(m_20182_()).m_82541_();double facing=m_20154_().m_82526_(toward);
            if(species.role==Species.Role.DEFENDER&&action()!=ATTACK&&facing>.35)amount*=.35f;
            if(species.role==Species.Role.GUARD){if(action()==SPECIAL)amount*=.25f;else beginAction(SPECIAL,40);}
            if(species.role==Species.Role.DUELIST&&action()==ATTACK&&actionTicks>species.recovery()&&facing>.3){amount*=.5f;cooldown=Math.min(cooldown,16);}
        }
        boolean result=super.m_6469_(source,amount);if(result&&!isBusy())beginAction(HURT,9);return result;
    }
    /** L6-05 (2.6.12): the pet's cargo falls out once, from dropEquipment, as a horse's chest does (vanishing-cursed items
     *  vanish). It was dropped inside dropFromLootTable, which needs doMobLoot and never runs for a baby: otherwise the
     *  inventory was deleted with the pet. (The Bellback and Veilwing are XenoMounts: their own dropEquipment.) */
    @Override protected void m_5907_(){super.m_5907_();if(m_9236_().m_5776_())return;
        for(int i=0;i<cargo.m_6643_();i++){ItemStack s=cargo.m_8016_(i);if(!s.m_41619_()&&!EnchantmentHelper.m_44924_(s))m_19983_(s);}}
    /** 2.14.0: the game saves no passenger with the world, and a player's file never brings one back: a Veilkit on its owner's
     *  shoulder was gone after a server stop or crash with the owner in the game. On a player it is saved like any animal. */
    @Override public boolean m_142391_(){return m_20202_() instanceof Player?m_146911_()==null||m_146911_().m_146966_():super.m_142391_();}
    @Override public boolean m_20223_(CompoundTag tag){return m_20202_() instanceof Player?m_20086_(tag):super.m_20223_(tag);}
    /** L6-02 (2.6.12): a player's own client learns its passengers only from this packet. */
    private static void sendPassengers(Player player){
        if(player instanceof ServerPlayer sp&&!sp.m_213877_()&&sp.f_8906_!=null)sp.f_8906_.m_9829_(new ClientboundSetPassengersPacket(sp));
    }
    @Override public void m_7380_(CompoundTag tag){
        super.m_7380_(tag);tag.m_128405_("XenoMode",mode());tag.m_128405_("XenoFuel",fuel());if(xenoVariant()>=0)tag.m_128405_("XenoVariant",xenoVariant());tag.m_128405_("XenoCooldown",cooldown);tag.m_128405_("XenoSupportCooldown",supportCooldown);
        if(isWild())tag.m_128379_("XenoWild",true);if(morph()>0)tag.m_128405_("XenoMorph",morph());
        // 2.6.18 (lane herds): elder scale and colony; a ridden mount's server-only no-gravity (Part 3) is never saved
        if(elder())tag.m_128350_("XenoScale",scale());if(colony()>0)tag.m_128405_("XenoColony",colony());
        if(!super.m_20068_())tag.m_128473_("NoGravity");
        ListTag contents=new ListTag();for(int i=0;i<cargo.m_6643_();i++){if(cargo.m_8020_(i).m_41619_())continue;CompoundTag item=cargo.m_8020_(i).m_41739_(new CompoundTag());item.m_128405_("Slot",i);contents.add(item);}
        tag.m_128365_("XenoCargo",contents);tag.m_128365_("XenoFilter",filter.m_41739_(new CompoundTag()));
        bons.spaceprogram.companions.Trust.save(this,tag);   // 2.6.18 (lane companions, Q13 b): XenoTrust, the hearts a wild one has
        if(guardOrigin!=null){tag.m_128347_("GuardX",guardOrigin.f_82479_);tag.m_128347_("GuardY",guardOrigin.f_82480_);tag.m_128347_("GuardZ",guardOrigin.f_82481_);tag.m_128359_("GuardDim",guardDim);}
    }
    @Override public void m_7378_(CompoundTag tag){
        super.m_7378_(tag);mode(tag.m_128451_("XenoMode"));setFuel(tag.m_128451_("XenoFuel"));   // 2.6.18: setMode keeps any known order (HOME, WORK)
        // A growth vat passes XenoVariantSeed so the released creature wears the variant its display copy showed.
        if(tag.m_128441_("XenoVariantSeed"))setXenoVariant(tag.m_128451_("XenoVariantSeed"));else if(tag.m_128441_("XenoVariant"))setXenoVariant(tag.m_128451_("XenoVariant"));
        // 2.7.0: wild flag and morph; a creature grown from a sample (Bons in a Lifetime 4.0.1 writes XenoHomeworld) wears its sample world's morph
        setWild(tag.m_128471_("XenoWild")&&!m_21824_());   // L6-03 (2.6.12): tame is never wild
        if(tag.m_128441_("XenoMorph"))setMorph(tag.m_128451_("XenoMorph"));else if(tag.m_128441_("XenoHomeworld"))setMorph(WildLife.morphFor(species.id,tag.m_128461_("XenoHomeworld")));
        // 2.6.18 (lane herds): the director's mark is the entity tag (read before this method), elder and colony
        directed=m_19880_().contains(HerdDirector.TAG)&&!m_21824_();
        if(tag.m_128441_("XenoScale"))setScale(tag.m_128457_("XenoScale"));
        setColony(m_21824_()?0:tag.m_128451_("XenoColony"));
        cooldown=Math.max(0,Math.min(200,tag.m_128451_("XenoCooldown")));supportCooldown=Math.max(0,Math.min(1200,tag.m_128451_("XenoSupportCooldown")));f_19804_.m_135381_(SUPPORT_REST,supportCooldown>0);
        cargo.m_6211_();ListTag contents=tag.m_128437_("XenoCargo",10);for(int i=0;i<Math.min(contents.size(),cargo.m_6643_());i++){CompoundTag item=contents.m_128728_(i);int slot=item.m_128451_("Slot");if(slot>=0&&slot<cargo.m_6643_())cargo.m_6836_(slot,ItemStack.m_41712_(item));}
        filter=ItemStack.m_41712_(tag.m_128469_("XenoFilter"));if(!filter.m_41619_())filter.m_41764_(1);
        bons.spaceprogram.companions.Trust.load(this,tag);   // 2.6.18 (lane companions, Q13 b)
        if(tag.m_128441_("GuardX")){double x=tag.m_128459_("GuardX"),y=tag.m_128459_("GuardY"),z=tag.m_128459_("GuardZ");if(Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)){guardOrigin=new Vec3(x,y,z);guardDim=tag.m_128461_("GuardDim");}}
    }

    @Override public LivingEntity m_6688_(){Entity first=m_146895_();return species!=null&&species.mount()&&first instanceof Player p&&m_21830_(p)?p:null;}
    @Override protected boolean m_7310_(Entity passenger){return species.mount()&&passenger instanceof Player p&&m_21830_(p)&&!m_20160_();}
    /** 2.6.18 (lane companions, A14 d m8): the rider steps down onto safe ground beside the mount when there is some. */
    @Override public Vec3 m_7688_(LivingEntity rider){Vec3 safe=bons.spaceprogram.companions.Companions.dismount(this,rider);return safe!=null?safe:super.m_7688_(rider);}
    @Override public void m_6083_(){
        super.m_6083_();
        if(species==Species.VEILKIT&&m_20202_() instanceof Player owner){double angle=Math.toRadians(owner.f_20883_);m_6034_(owner.m_20185_()+Math.cos(angle)*.35,owner.m_20186_()+owner.m_20206_()*.78,owner.m_20189_()+Math.sin(angle)*.35);m_146922_(owner.f_20883_);f_20883_=owner.f_20883_;}
    }
    @Override public double m_6048_(){return seat()*scale();}   // 2.6.18 (lane herds): an elder's seat is as much higher
    private double seat(){
        if(kite())return .5;                                  // 2.7.0: the rig's seat on the frame centre
        if("lode_grazer".equals(species.id))return 1.06;      // 2.7.0: a riding Thimblemaw sits on the shell hatch (rig passenger_seat)
        return switch(species){case SUTURE_STRIDER->2.68;case CATHEDRAL_RAY->1.95;case RIFT_HOPPER->.86;default->species.height*.75;};
    }
    /** The Tholin Kite (2.7.0 N4): the Rift Hopper's long jump, then a glide (by id: its enum row is generated). */
    boolean kite(){return species!=null&&"tholin_kite".equals(species.id);}
    /** The Jovian Bell (2.7.0 N2): hovers 6 blocks up, its culling box reaches its tendril tips. */
    boolean bell(){return species!=null&&"jovian_bell".equals(species.id);}
    /** Air blocks straight under the creature, counted down to max. */
    private int clearance(int max){net.minecraft.core.BlockPos p=m_20183_();for(int i=1;i<=max;i++)if(!m_9236_().m_46859_(p.m_6625_(i)))return i-1;return max;}
    /** The Bell's tendrils hang about 5.5 blocks under its hitbox: keep them drawn while the bell itself is off-screen. */
    @Override public net.minecraft.world.phys.AABB m_6921_(){var box=super.m_6921_();if(colony()>0)box=box.m_82377_(1.4,.3,1.4);return bell()?box.m_82363_(0,-6*scale(),0):box;}
    @Override protected Vec3 m_274312_(Player rider,Vec3 input){return new Vec3(rider.f_20900_*.5,0,rider.f_20902_*(rider.f_20902_<=0?.25:1));}
    @Override protected float m_245547_(Player rider){return (float)species.speed;}
    @Override protected void m_274498_(Player rider,Vec3 input){
        super.m_274498_(rider,input);m_146922_(rider.m_146908_());f_20883_=m_146908_();f_20885_=m_146908_();m_146926_(rider.m_146909_()*.35f);
        if(jumpCharge>0&&m_20096_()){
            boolean hopper=species==Species.RIFT_HOPPER||kite();
            double y=hopper?.48+.55*jumpCharge:.42+.28*jumpCharge;
            Vec3 dir=m_20154_();double thrust=hopper?.3+.65*jumpCharge:.25;
            m_20334_(dir.f_82479_*thrust,y,dir.f_82481_*thrust);jumpCharge=0;beginAction(JUMP,12);
        }
        if(species==Species.CATHEDRAL_RAY&&!m_20096_()){
            double vertical=-Math.sin(Math.toRadians(rider.m_146909_()))*Math.max(0,rider.f_20902_)*.22-.025;
            Vec3 velocity=m_20184_();m_20256_(new Vec3(velocity.f_82479_,velocity.f_82480_*.88+vertical,velocity.f_82481_));
        }
    }
    @Override public void m_7888_(int charge){if(m_7132_())jumpCharge=Math.min(1,Math.max(.2f,charge/90f));}
    @Override public boolean m_7132_(){return species.mount()&&m_20096_()&&jumpCooldown==0;}
    @Override public void m_7199_(int charge){if(m_7132_()){jumpCharge=Math.min(1,Math.max(.2f,charge/90f));jumpCooldown=species==Species.RIFT_HOPPER||kite()?35:15;}}
    @Override public void m_8012_(){}
    @Override public void m_7023_(Vec3 input){
        if(species!=null&&(species.aerial()||species.amphibious()&&m_20072_())){
            if(!m_6109_()){m_267651_(false);return;}
            boolean settling=species.aerial()&&m_6688_()==null&&(mode()==STAY||isBusy());
            if(settling)input=Vec3.f_82478_;
            m_19920_(m_6113_()*(species.aerial()&&m_6688_()==null?.15f:1),input);m_6478_(MoverType.SELF,m_20184_());
            double drag=species.amphibious()?.82:settling?.72:.91;Vec3 v=m_20184_().m_82490_(drag);
            // tame flyers settle when idle; wild floaters hover (on a gas giant there is nothing to settle on) (2.7.0)
            boolean hover=isWild()&&species.locomotion==Species.Locomotion.FLOAT;
            // the Jovian Bell (2.7.0) floats like the Marrow Lantern and keeps 6 blocks of air under it (its tendrils hang
            // 5.5 below the hitbox); only STAY lets it settle, tendrils flat on the floor
            boolean bellAloft=bell()&&mode()!=STAY&&m_6688_()==null;
            // 2.6.18 (lane herds, A12 a): a wild flyer soaring its circle does not sink (it has no path, it steers)
            if(species.aerial()&&m_6688_()==null&&!hover){if(mode()==STAY||!m_21824_()&&!isWild()||species!=Species.MARROW_LANTERN&&!bellAloft&&f_21344_.m_26571_()&&!soaring)v=v.m_82520_(0,-.025,0);}
            if(bellAloft&&clearance(6)<6)v=new Vec3(v.f_82479_,Math.max(v.f_82480_,.05),v.f_82481_);
            m_20256_(v);m_267651_(false);
        }else{super.m_7023_(input);if(kite())glide();}
    }
    /** Tholin Kite (2.7.0): spread flat in the air it sinks slowly and keeps most of its speed, a 30-50 block arc at
     *  Pluto's 6 % gravity and a short glide elsewhere; never above 0.6 blocks a tick from the glide alone, never fall
     *  damage (its rider's is the vehicle's, so the rider lands soft too). */
    private void glide(){
        if(m_20096_()||m_20069_()||m_20077_())return;
        Vec3 v=m_20184_();double h=Math.sqrt(v.f_82479_*v.f_82479_+v.f_82481_*v.f_82481_),k=h<.6?1.08:1;
        m_20256_(new Vec3(v.f_82479_*k,Math.max(v.f_82480_,-.08),v.f_82481_*k));f_19789_=0;
    }
    @Override protected void m_7840_(double y,boolean onGround,net.minecraft.world.level.block.state.BlockState state,net.minecraft.core.BlockPos pos){
        if(species!=null&&species.aerial()){f_19789_=0;return;}super.m_7840_(y,onGround,state,pos);
    }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return animationCache;}
    /** Finite corpse presentation, inside the existing native death lifecycle. */
    @Override protected void m_6153_(){
        int duration=species.tier==3?64:52;
        if(f_20919_<duration-1){f_20919_++;return;}
        // Vanilla owns the removal event and reason; normal death loot is unchanged.
        super.m_6153_();
    }
    private RawAnimation clip(String name,boolean loop){return animations.computeIfAbsent(name,n->{String full="animation."+species.id+"."+n;
        return loop?RawAnimation.begin().thenLoop(full):n.equals("death")||n.equals("jump")?RawAnimation.begin().thenPlayAndHold(full):RawAnimation.begin().thenPlay(full);});}
    /** The quirk plays once, then the creature idles until its next phrase. */
    private RawAnimation quirk(){return animations.computeIfAbsent("idle_quirk>idle",n->RawAnimation.begin().thenPlay("animation."+species.id+".idle_quirk").thenLoop("animation."+species.id+".idle"));}
    private boolean has(String clip){return CreatureRenderer.hasClip(species,clip);}
    private boolean night(){long t=m_9236_().m_46468_()%24000;return t>13000&&t<23000;}
    /** C7 idle phrases, client presentation only: weighted by this individual's personality, longer rests at night. */
    private String phrase(){
        if(phraseIndex>=0&&f_19797_<phraseEnd)return phraseClip;
        phraseIndex++;double[] p=personality();boolean night=night();
        Random r=new Random(m_20148_().getLeastSignificantBits()*31+phraseIndex*1000003L);
        double wIdle=3,wAlert=.5+1.6*p[1],wGroom=.4+1.6*p[2],wRest=(.3+1.4*p[3])*(night?3.5:1),wQuirk=has("idle_quirk")?.3+1.2*p[4]:0;
        double x=r.nextDouble()*(wIdle+wAlert+wGroom+wRest+wQuirk);int ticks;
        if((x-=wIdle)<0){phraseClip="idle";ticks=160+r.nextInt(200);}
        else if((x-=wAlert)<0){phraseClip="idle_alert";ticks=80+r.nextInt(80);}
        else if((x-=wGroom)<0){phraseClip="idle_groom";ticks=100+r.nextInt(100);}
        else if((x-=wRest)<0){phraseClip="idle_rest";ticks=(night?400:240)+r.nextInt(night?600:360);}
        else{phraseClip="idle_quirk";ticks=(int)Math.round(CreatureRenderer.clipSeconds(species,"idle_quirk")*20)+60+r.nextInt(80);}
        phraseEnd=f_19797_+Math.max(40,(int)(ticks*(1.2-.4*p[0])));   // energetic individuals change activity sooner
        return phraseClip;
    }
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar registrar){
        registrar.add(new AnimationController<CreatureEntity>(this,"body",5,event->{
            event.getController().setTransitionLength(m_21224_()?1:isBusy()?3:mode()==STAY?12:8);   // 2.6.18 (lane companions, A14 d m4): softer blends, longest into rest
            event.getController().setAnimationSpeed(1);
            // A display copy drawn inside a growth vat (Bons in a Lifetime tags it bons_vat_display) floats curled up.
            if(species.incubates()&&m_19880_().contains("bons_vat_display")){event.getController().setTransitionLength(20);lastClip="incubate";return event.setAndContinue(clip("incubate",true));}
            // Woken for readiness and release it idles in place, whatever the never-ticked copy's motion state says.
            if(m_19880_().contains("bons_vat_awake")){event.getController().setTransitionLength(20);lastClip="idle";return event.setAndContinue(clip("idle",true));}
            if(mode()!=lastMode){lastMode=mode();stayStart=f_19797_;}
            String name=m_21224_()?"death":switch(action()){case ATTACK->"attack";case SPECIAL->"special";case INTERACT->"interact";case HURT->"hurt";case JUMP->"jump";case LAND->"land";
                case GREET->has("greet")?"greet":"interact";case STARTLE->has("startle")?"startle":"hurt";case HAPPY->has("happy")?"happy":"interact";default->null;};
            if(name!=null){lastClip=name;return event.setAndContinue(clip(name,false));}
            // Veilkit on its owner's shoulder: perched, not "airborne".
            if(m_20159_()&&m_20202_() instanceof Player){name=has("perch")?"perch":"idle_rest";sleeping=false;lastClip=name;return event.setAndContinue(clip(name,true));}
            // The Tholin Kite (2.7.0) holds its spread glide pose ("fly") for the whole hop.
            if(!species.aerial()&&!m_20096_()&&!m_20072_()){boolean glide=kite()&&has("fly");lastClip=glide?"fly":"jump";return event.setAndContinue(clip(lastClip,glide));}
            boolean quirk=false;sleeping=false;
            if(mode()==STAY){name="idle_rest";sleeping=night()&&f_19797_-stayStart>400;}
            // 2.6.18 (lane herds, A12 b): the Haze Comb wall holds its sieving pass through the storm feast
            else if(isWild()&&wildState()==FEASTING&&has("special"))name="special";
            // 2.6.18 (A12 d, j): a resting wild creature (a herd asleep at night, a Bastion Maw closed under the acid storm)
            else if(isWild()&&wildState()==RESTING&&!event.isMoving()){name="idle_rest";sleeping=night();}
            // Floaters (Marrow Lantern) live in the air: fly while travelling, their hovering idles otherwise.
            else if(species.aerial()&&!m_20096_()&&(species.locomotion!=Species.Locomotion.FLOAT||event.isMoving()))name="fly";
            else if(species.amphibious()&&m_20072_())name="swim";
            else if(event.isMoving()){
                // Match rendered displacement, not next-tick velocity after drag.
                // Tiny bodies need faster steps than the old universal 4x ceiling.
                double velocity=Math.min(12,Math.hypot(m_20185_()-f_19854_,m_20189_()-f_19856_)*20);
                // Walk or run by this species' own gaits: switch between the natural speeds of its two cycles.
                boolean own=motion.length>7;
                double walkSpeed=motion[0]/(motion[4]*motion[1]),runSpeed=own?motion[6]/(motion[5]*motion[7]):walkSpeed*1.35*1.45/motion[5]*motion[4];
                name=velocity>Math.sqrt(walkSpeed*runSpeed)?"run":"walk";
                boolean running=name.equals("run");
                double period=running?(own?motion[7]:motion[1]/1.45):motion[1],stride=running?(own?motion[6]:motion[0]*1.35):motion[0];
                event.getController().setAnimationSpeed(Math.max(.10,Math.min(32,velocity*period*motion[name.equals("run")?5:4]/stride)));
            }else{
                name=m_19880_().contains("bons_photo_idle")?"idle":phrase();   // photo fixtures pin the plain idle
                quirk=name.equals("idle_quirk");sleeping=name.equals("idle_rest");
                event.getController().setAnimationSpeed(.9+.2*personality()[0]);
            }
            lastClip=name;
            return event.setAndContinue(quirk?quirk():clip(name,true));
        }).setSoundKeyframeHandler(event->CreatureRenderer.keyframeSound(this,event.getKeyframeData().getSound())));
    }

    /** Native walking controller on shore; native smooth steering in water. */
    private static final class ShoreMoveControl extends SmoothSwimmingMoveControl {
        final MoveControl land;final CreatureEntity creature;
        ShoreMoveControl(CreatureEntity c){super(c,70,15,.3f,1f,false);creature=c;land=new MoveControl(c);}
        @Override public void m_8126_(){
            if(creature.m_20069_()){super.m_8126_();return;}
            if(f_24981_==Operation.MOVE_TO){land.m_6849_(f_24975_,f_24976_,f_24977_,f_24978_*(creature.species==Species.BRINE_BUTTON?.7:1));f_24981_=Operation.WAIT;}
            land.m_8126_();
        }
    }
    private static final class CompanionGoal extends Goal {
        final CreatureEntity c;int nextPath;int orbit;
        CompanionGoal(CreatureEntity creature){c=creature;nextPath=Math.floorMod(c.m_19879_(),20);m_7021_(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean m_8036_(){return c.m_21824_()&&!c.m_20160_()&&!c.m_20159_()&&c.mode()!=STAY&&c.mode()!=bons.spaceprogram.companions.CompanionPolicy.WORK;}   // 2.6.18: a working pet's job steers it
        @Override public boolean m_8045_(){return m_8036_();}
        @Override public void m_8041_(){c.f_21344_.m_26573_();}
        @Override public boolean m_183429_(){return true;}
        @Override public void m_8037_(){
            if(c.courierTarget!=null&&c.courierTarget.m_6084_()&&c.cargo.m_7983_()&&c.mode()==FOLLOW){if(--nextPath<=0){nextPath=10;c.f_21344_.m_5624_(c.courierTarget,1.15);}return;}
            LivingEntity target=c.m_5448_();
            if(target!=null&&(!c.validEnemy(target)||c.m_20280_(target)>900)){c.m_6710_(null);target=null;}
            if(c.isBusy()&&c.action()!=HURT){c.f_21344_.m_26573_();if(target!=null)c.m_21563_().m_24960_(target,25,25);return;}
            if(target!=null&&c.species.fighter()){
                c.m_21563_().m_24960_(target,25,25);double d=c.m_20280_(target);boolean ranged=c.species.ranged();
                if(d<Math.pow(ranged?18:c.species.reach(),2)&&c.m_142582_(target))c.startAttack(target);
                if(--nextPath<=0){nextPath=10;
                    if(ranged&&d<324){
                        if(c.species==Species.GLASS_HARRIER){double a=(++orbit)*.7;go(target.m_20185_()+Math.cos(a)*6,target.m_20186_()+2.5,target.m_20189_()+Math.sin(a)*6,1);}
                        else if(d<25){Vec3 away=c.m_20182_().m_82546_(target.m_20182_()).m_82541_();go(c.m_20185_()+away.f_82479_*3,c.m_20186_(),c.m_20189_()+away.f_82481_*3,.9);}else c.f_21344_.m_26573_();
                    }else if(c.mode()!=GUARD||c.guarded()==null||target.m_20182_().m_82554_(c.guarded())<100)c.f_21344_.m_5624_(target,c.species.role==Species.Role.PURSUER?1.25:1);
                    else c.m_6710_(null);
                }return;
            }
            if(--nextPath>0)return;nextPath=20;
            // 2.6.18 (lane companions, A14 d: home, spacing, loaded walks; squared distances, 2.6.17's follow distance kept)
            LivingEntity owner=c.m_269323_();
            Vec3 destination=bons.spaceprogram.companions.CompanionNav.destination(c,owner,c.mode()==GUARD?c.guarded():null);
            if(destination==null){if(c.mode()==bons.spaceprogram.companions.CompanionPolicy.HOME)c.f_21344_.m_26573_();return;}
            double distance=c.m_20182_().m_82557_(destination);
            if(distance>bons.spaceprogram.companions.CompanionNav.arrival(c)&&bons.spaceprogram.companions.CompanionNav.canRoute(c,destination,distance))go(destination.f_82479_,destination.f_82480_+(c.species.aerial()?1.7:0),destination.f_82481_,1.1);
            else c.f_21344_.m_26573_();
        }
        void go(double x,double y,double z,double speed){int wait=bons.spaceprogram.companions.CompanionNav.go(c,x,y,z,speed);if(wait>0)nextPath=wait;}   // 2.6.18 (lane companions, A14 d m9): loaded targets, a side step when stuck
    }
}
