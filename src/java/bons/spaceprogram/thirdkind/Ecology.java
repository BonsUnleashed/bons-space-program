package bons.spaceprogram.thirdkind;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** S4 (2.7.0, an earlier pass): the food webs' relationships, each a small behaviour of a WILD creature, checked every
 *  100 ticks from WildLife.WildGoal (cheap box queries; never for tame creatures). Returns true when it started a move or
 *  an action this check, so the wander step waits. The lab blobs keep Biomancy's own blob AI (scavenging Caustic Cultures,
 *  slowing Cryocytes are their native touch effects).
 *  2.6.18 (space sweep 7, lane herds, A12; WildConfig behaviour = false gives 2.6.17's habits): Bell fleets (e), the storm
 *  feast of the ice giants (b), the dusk chorus (c) and the living umbrella (d) of Venus, leapers and caravans of the
 *  Hollows (f), the Marrow Lantern's escort and the Pilgrims' walk to the cracks (g), convoys and salt licks (i). A herd
 *  shares a habit through its leader (lowest entity id): the leader keeps the anchor (CreatureEntity.habitAnchor), the
 *  others read it. Every habit runs in this same 5-second check. */
final class Ecology {
    private Ecology(){}
    /** A12 c: the Choir Spindle's chord, heard 96 blocks away (vanilla's chime with a fixed range; the clip's three pitches). */
    // X7 (lane voices): heard as far as it is sent, capped at 80 blocks (a fixed range on vanilla's chime was sent 96, heard 16)
    private static final SoundEvent CHORD=bons.spaceprogram.voices.Voices.chord(SoundEvent.m_262856_(new ResourceLocation("minecraft","block.note_block.chime"),96F));
    private static final float[] CHORD_PITCHES={1.0F,1.26F,1.5F};

    static boolean tick(CreatureEntity c,WildLife.WildGoal g){
        Level level=c.m_9236_();
        boolean life=WildConfig.behaviour();
        switch(c.species.id){          // the 2.7.0 new species, by id: their enum rows are generated as they are accepted
            case "spindrift":return life&&pour(c)||scatter(c);
            case "jovian_bell":return life&&fleet(c,g)||sieve(c,CreatureEntity.SPECIAL);   // its tendrils spread over the swarm
            case "haze_comb":return life&&feast(c,g)||bunch(c)||sieve(c,CreatureEntity.SPECIAL);   // its sieving pass
            case "tholin_kite":return hop(c)||graze(c,"bons_space_program:tholin_crust");   // Pluto: its tholin pasture (S5)
            case "lode_grazer":return life?lick(c,g):graze(c,"cosmos:raw_nickel_stone",CreatureEntity.SPECIAL);   // J-1900's ground: its rasping clip
            case "pavement_crawler":return life&&convoy(c,g)||crawl(c);
            default:break;
        }
        switch(c.species){
            case CATHEDRAL_RAY:return sieve(c,CreatureEntity.INTERACT);   // Saturn: sieves Spindrift with its tendrils
            case MARROW_LANTERN:{      // Europa: Marrow Lanterns heal wild Bellbacks in their pod
                // by entity id (2.5.0, when Bellback.class could not load without Ice and Fire; 2.6.10 it always can)
                for(LivingEntity b:level.m_6443_(LivingEntity.class,c.m_20191_().m_82400_(8),b->WildLife.is(b,XenoMod.ID+":bellback")&&b.m_6084_()&&b.m_21223_()<b.m_21233_())){
                    b.m_5634_(4);c.beginAction(CreatureEntity.SPECIAL,32);return true;
                }
                return life&&escort(c);
            }
            case BASTION_MAW:{         // Venus: Fumarole Boars shelter under a Bastion Maw in the acid rain
                if(!level.m_46471_())return false;
                for(Mob m:level.m_6443_(Mob.class,c.m_20191_().m_82400_(16),m->m.m_6084_()&&WildLife.is(m,"bons_space_program:fumarole_boar")&&m.m_20280_(c)>9))
                    m.m_21573_().m_5624_(c,1.1);
                return life&&umbrella(c,g);
            }
            case CHOIR_SPINDLE:{       // Venus: the Choir sings at dusk
                if(life)return chorus(c);
                long t=level.m_46468_()%24000;
                if(t>12000&&t<12100&&!c.isBusy()){c.beginAction(CreatureEntity.SPECIAL,40);return true;}
                return false;
            }
            case LOOMKEEPER:{          // Glacio: Loomkeepers hoard what is left lying about
                if(c.cargo.m_6643_()==0)return false;
                for(ItemEntity item:level.m_6443_(ItemEntity.class,c.m_20191_().m_82400_(6),i->i.m_6084_()&&!i.m_32063_())){
                    if(c.m_20280_(item)>2.5){c.m_21573_().m_5624_(item,1.0);return true;}
                    ItemStack rest=c.cargo.m_19173_(item.m_32055_().m_41777_());
                    if(rest.m_41619_())item.m_146870_();else item.m_32045_(rest);
                    c.beginAction(CreatureEntity.INTERACT,24);return true;
                }
                return false;
            }
            case THIMBLEMAW:{          // J-1900: Thimblemaws ride Lode Grazers
                // L6-01 (2.6.12): wild grazers only (a pet grazer with one aboard could neither follow nor be ridden), and
                // not again right after a ride (CreatureEntity ends each ride after 30-60 s and sets the wait)
                if(c.m_20159_()||c.rideCooldown>0)return false;
                for(LivingEntity gz:level.m_6443_(LivingEntity.class,c.m_20191_().m_82400_(6),gz->gz.m_6084_()&&gz instanceof CreatureEntity k&&k.isWild()&&WildLife.is(gz,"bons_space_program:lode_grazer")&&!gz.m_20160_())){
                    if(c.m_20280_(gz)>4){c.m_21573_().m_5624_(gz,1.1);return true;}
                    c.m_7998_(gz,true);return true;
                }
                return false;
            }
            case KNUCKLEBACK:{         // Mars vents: a Knuckleback curls up when a Needlejack comes close; licks the vent mats
                if(!c.isBusy()&&!level.m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(4),o->o.species==Species.NEEDLEJACK&&o.isWild()).isEmpty()){
                    c.beginAction(CreatureEntity.SPECIAL,40);return true;
                }
                return graze(c,"minecraft:ochre_froglight");
            }
            // Mars: grazes the aeronos caps no Strider reaches (2.6.18, A15 e: and eats the cathedrals' sporelings)
            case RIFT_HOPPER:return life&&leapGap(c)||life&&grazePlant(c,SPORELING)||graze(c,"ad_astra:aeronos_cap");
            case SUTURE_STRIDER:return life&&trek(c,g)||life&&grazePlant(c,SPORELING)||graze(c,"ad_astra:aeronos_cap");
            case CENSERLING:return life&&grazePlant(c,RIME_TUFT);   // Glacio (A15 e): the rime tufts
            case RAVEL_HOUND:return life&&shadow(c);
            case SILT_PILGRIM:return life&&pilgrimage(c,g);
            default:return false;
        }
    }

    /** A15 e (2.6.18): a grazer begins to graze the plant or block at pos (its clip starts now): the bite of the flora lane's
     *  LivingGrazing (a browsed plant shows it and grows back; any other block: nothing). Server thread, a loaded block. */
    static void grazed(CreatureEntity c,BlockPos pos,BlockState state){
        Grazing.bite(c.m_9236_(),pos);
    }
    /** The flora lane's browse plants each grazer eats (its NOTES, A15 e): rime tuft on Glacio, sporelings in the Hollows'
     *  cathedrals, ferro bloom on J-1900 (Venus' sulphur sprout has no grazer of ours). */
    private static final java.util.Set<String> RIME_TUFT=java.util.Set.of("rime_tuft"),SPORELING=java.util.Set.of("sporeling"),
            FERRO_BLOOM=java.util.Set.of("ferro_bloom");
    /** bons.spaceprogram.living.LivingGrazing (the flora lane, 2.6.18), looked up once by name: isFresh(BlockState) = a whole
     *  plant a grazer may eat, graze(Level, BlockPos) = the bite. Without those classes both are a no-op (no plant is ever
     *  fresh), so this file builds and runs with or without the flora lane. */
    static final class Grazing{
        private Grazing(){}
        private static java.lang.reflect.Method fresh,bite;private static boolean looked;
        private static void look(){
            if(looked)return;looked=true;
            try{Class<?> k=Class.forName("bons.spaceprogram.living.LivingGrazing");
                fresh=k.getMethod("isFresh",BlockState.class);bite=k.getMethod("graze",Level.class,BlockPos.class);}
            catch(Throwable absent){fresh=null;bite=null;}
        }
        static boolean fresh(BlockState s){look();if(fresh==null)return false;try{return Boolean.TRUE.equals(fresh.invoke(null,s));}catch(Throwable t){return false;}}
        static void bite(Level level,BlockPos pos){look();if(bite==null)return;try{bite.invoke(null,level,pos);}catch(Throwable ignored){}}
    }
    /** A15 e: walk to a whole browse plant of this grazer within 8 (24 samples) and eat it with the INTERACT clip; one check in
     *  three, as graze. */
    private static boolean grazePlant(CreatureEntity c,java.util.Set<String> plants){
        if(c.isBusy()||c.m_217043_().m_188503_(3)!=0)return false;
        Level level=c.m_9236_();BlockPos here=c.m_20183_();var rnd=c.m_217043_();
        for(int i=0;i<24;i++){
            BlockPos p=here.m_7918_(rnd.m_188503_(17)-8,rnd.m_188503_(9)-4,rnd.m_188503_(17)-8);
            if(!level.m_46749_(p))continue;
            BlockState s=level.m_8055_(p);
            var id=ForgeRegistries.BLOCKS.getKey(s.m_60734_());
            if(id==null||!XenoMod.ID.equals(id.m_135827_())||!plants.contains(id.m_135815_())||!Grazing.fresh(s))continue;
            if(marsSky(level,p))continue;   // T6: never out under Mars' sky to graze
            if(c.m_20275_(p.m_123341_()+.5,p.m_123342_()+.5,p.m_123343_()+.5)>4){c.m_21573_().m_26519_(p.m_123341_()+.5,p.m_123342_(),p.m_123343_()+.5,.9);return true;}
            c.m_21563_().m_24946_(p.m_123341_()+.5,p.m_123342_()+.5,p.m_123343_()+.5);c.beginAction(CreatureEntity.INTERACT,30);
            grazed(c,p,s);return true;
        }
        return false;
    }

    /** Walk to the nearest block of the given id within 8 (one sample of 24 positions) and browse it (INTERACT clip). */
    private static boolean graze(CreatureEntity c,String block){return graze(c,block,CreatureEntity.INTERACT);}
    /** The same with the species' own grazing clip. */
    private static boolean graze(CreatureEntity c,String block,int clip){
        if(c.isBusy()||c.m_217043_().m_188503_(3)!=0)return false;
        BlockPos p=find(c,block,8);
        if(p==null||marsSky(c.m_9236_(),p.m_7494_()))return false;   // T6: never out under Mars' sky to graze
        if(c.m_20275_(p.m_123341_()+.5,p.m_123342_()+.5,p.m_123343_()+.5)>4){c.m_21573_().m_26519_(p.m_123341_()+.5,p.m_123342_()+1,p.m_123343_()+.5,.9);return true;}
        c.m_21563_().m_24946_(p.m_123341_()+.5,p.m_123342_()+.5,p.m_123343_()+.5);c.beginAction(clip,clip==CreatureEntity.INTERACT?30:50);
        grazed(c,p,c.m_9236_().m_8055_(p));return true;
    }
    /** One sample of 24 random positions within r sideways and 4 up or down; loaded blocks only. */
    private static BlockPos find(CreatureEntity c,String block,int r){
        Level level=c.m_9236_();BlockPos here=c.m_20183_();var rnd=c.m_217043_();
        for(int i=0;i<24;i++){
            BlockPos p=here.m_7918_(rnd.m_188503_(2*r+1)-r,rnd.m_188503_(9)-4,rnd.m_188503_(2*r+1)-r);
            if(!level.m_46749_(p))continue;
            if(block.equals(bons.spaceprogram.standin.StandIns.key(level.m_8055_(p).m_60734_())))return p;   // 2.21.0: our stand-ins by Ad Astra's names
        }
        return null;
    }

    /** The nearest block of the id in the herd's ground layer: every column within r, from 2 below the feet to the feet
     *  (17 x 17 x 3 reads at r 8; a herd leader, once per 20 s at most). Loaded blocks only. (rig 1: the random 24-sample
     *  search found one stone in 20 minutes; on J-1900 nickel is common, but a single lick should be found too.) */
    private static BlockPos nearestBlock(CreatureEntity c,String block,int r){
        Level level=c.m_9236_();BlockPos here=c.m_20183_();BlockPos best=null;double bd=Double.MAX_VALUE;
        Block want=ForgeRegistries.BLOCKS.getValue(new ResourceLocation(block));
        if(want==null||want==net.minecraft.world.level.block.Blocks.f_50016_)return null;
        BlockPos.MutableBlockPos p=new BlockPos.MutableBlockPos();
        for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++)for(int dy=-2;dy<=0;dy++){
            p.m_122178_(here.m_123341_()+dx,here.m_123342_()+dy,here.m_123343_()+dz);
            if(!level.m_46749_(p)||!level.m_8055_(p).m_60713_(want))continue;
            double d=dx*dx+dz*dz+dy*dy;if(d<bd){bd=d;best=p.m_7949_();}
        }
        return best;
    }

    // ------------------------------------------------------------------ the gas giants and the hard worlds (2.7.0 N1-N6)
    /** Spindrift: the swarm scatters from anything moving fast close by (a running player, a ship's crew, a diving
     *  Harrier: over 0.2 blocks a tick, measured from the last tick's position, which works for players too). */
    private static boolean scatter(CreatureEntity c){
        for(Entity o:c.m_9236_().m_6249_(c,c.m_20191_().m_82400_(6),o->o.m_6084_()&&!(o instanceof CreatureEntity k&&k.species==c.species))){
            double dx=o.m_20185_()-o.f_19854_,dy=o.m_20186_()-o.f_19855_,dz=o.m_20189_()-o.f_19856_;
            if(dx*dx+dy*dy+dz*dz<.04)continue;
            Vec3 away=c.m_20182_().m_82546_(o.m_20182_()).m_82541_();
            c.m_21573_().m_26519_(c.m_20185_()+away.f_82479_*8,c.m_20186_()+away.f_82480_*4+1,c.m_20189_()+away.f_82481_*8,1.4);
            if(!c.isBusy())c.beginAction(CreatureEntity.STARTLE,20);
            return true;
        }
        return false;
    }
    /** Haze Comb, Jovian Bell, Cathedral Ray: drift to the nearest wild Spindrift swarm within 16 and feed on it with the
     *  given clip (the swarm is not hurt: it is the web's producer). */
    private static boolean sieve(CreatureEntity c,int clip){
        if(c.isBusy()||c.m_217043_().m_188503_(3)!=0)return false;
        CreatureEntity best=nearest(c,"spindrift",16);
        if(best==null)return false;
        if(c.m_20280_(best)>9){c.m_21573_().m_26519_(best.m_20185_(),best.m_20186_(),best.m_20189_(),.8);return true;}
        c.m_21563_().m_24960_(best,20,20);c.beginAction(clip,40);return true;
    }
    private static CreatureEntity nearest(CreatureEntity c,String species,double r){
        CreatureEntity best=null;double d=r*r;
        for(CreatureEntity o:c.m_9236_().m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(r),o->o!=c&&o.m_6084_()&&o.isWild()&&species.equals(o.species.id))){
            double od=c.m_20280_(o);if(od<d){best=o;d=od;}
        }
        return best;
    }
    /** Haze Comb: when a wild Glass Harrier is within 20 blocks, the herd bunches together (each moves to the others'
     *  centre). */
    private static boolean bunch(CreatureEntity c){
        Level level=c.m_9236_();
        if(level.m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(20),o->o.m_6084_()&&o.isWild()&&o.species==Species.GLASS_HARRIER).isEmpty())return false;
        double x=0,y=0,z=0;int n=0;
        for(CreatureEntity o:level.m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(24),o->o!=c&&o.m_6084_()&&o.isWild()&&o.species==c.species)){
            x+=o.m_20185_();y+=o.m_20186_();z+=o.m_20189_();n++;
        }
        if(n==0)return false;
        c.m_21573_().m_26519_(x/n,y/n,z/n,1.2);if(!c.isBusy())c.beginAction(CreatureEntity.STARTLE,20);
        return true;
    }
    /** Tholin Kite: from the ground it hops away from anything within 10 blocks (a sneaking player may come close to tame
     *  it), and one check in four hops off on its own; CreatureEntity's glide makes the hop an arc of 30-50 blocks at
     *  Pluto's 6 % gravity. */
    private static boolean hop(CreatureEntity c){
        if(!c.m_20096_()||c.isBusy())return false;
        Vec3 dir=null;
        for(LivingEntity o:c.m_9236_().m_6443_(LivingEntity.class,c.m_20191_().m_82400_(10),o->o!=c&&o.m_6084_()
                &&!(o instanceof CreatureEntity k&&k.species==c.species)&&!(o instanceof Player p&&(p.m_5833_()||p.m_7500_()||p.m_6144_())))){
            dir=c.m_20182_().m_82546_(o.m_20182_());break;
        }
        if(dir==null){
            if(c.m_217043_().m_188503_(4)!=0)return false;
            double a=c.m_217043_().m_188500_()*Math.PI*2;dir=new Vec3(Math.cos(a),0,Math.sin(a));
        }
        dir=new Vec3(dir.f_82479_,0,dir.f_82481_);
        if(dir.m_82556_()<1e-4)dir=new Vec3(1,0,0);
        dir=dir.m_82541_();
        float yaw=(float)Math.toDegrees(Math.atan2(-dir.f_82479_,dir.f_82481_));c.m_146922_(yaw);c.f_20883_=yaw;
        c.m_21573_().m_26573_();c.m_20334_(dir.f_82479_*.45,.5,dir.f_82481_*.45);c.beginAction(CreatureEntity.JUMP,12);
        return true;
    }
    /** Pavement Crawler: crawls the decks in straight lines, 12 blocks along its heading, turning a right angle (or about)
     *  only where the line would end over a gap or in a wall. */
    private static boolean crawl(CreatureEntity c){
        if(c.isBusy()||!c.m_21573_().m_26571_())return false;
        Level level=c.m_9236_();
        for(int turn:new int[]{0,90,-90,180}){
            double a=Math.toRadians(c.m_146908_()+turn),dx=-Math.sin(a),dz=Math.cos(a);
            BlockPos end=new BlockPos((int)Math.floor(c.m_20185_()+dx*12),(int)Math.floor(c.m_20186_()),(int)Math.floor(c.m_20189_()+dz*12));
            if(!level.m_46749_(end))continue;
            for(int dy=1;dy>=-2;dy--){
                BlockPos foot=end.m_7918_(0,dy,0),floor=foot.m_7495_();
                if(level.m_46859_(foot)&&level.m_8055_(floor).m_60783_(level,floor,Direction.UP)){
                    c.m_21573_().m_26519_(foot.m_123341_()+.5,foot.m_123342_(),foot.m_123343_()+.5,.7);return true;
                }
            }
        }
        return false;
    }
    /** Jovian Bell's attack (from CreatureEntity.impact at the attack clip's hit time, wild or tame): a lightning strike
     *  along a line of sparks from the tendril ring to the target, the species' damage as a mob attack, a thunder crack. */
    static void discharge(CreatureEntity c,LivingEntity target){
        if(!(c.m_9236_() instanceof ServerLevel level))return;
        arc(level,c,target,1.6F);
        target.m_6469_(c.m_269291_().m_269333_(c),(float)c.species.damage);
    }
    /** The spark line from the tendril ring to an entity and the thunder crack (volume: 1.6 strike, quieter for a charge). */
    private static void arc(ServerLevel level,CreatureEntity c,Entity target,float volume){
        Vec3 from=new Vec3(c.m_20185_(),c.m_20186_()+c.m_20206_()*.3,c.m_20189_());
        Vec3 to=new Vec3(target.m_20185_(),target.m_20186_()+target.m_20206_()*.5,target.m_20189_());
        Vec3 step=to.m_82546_(from);int n=Math.max(4,Math.min(48,(int)(step.m_82553_()*3)));
        for(int i=0;i<=n;i++){
            Vec3 p=from.m_82549_(step.m_82490_(i/(double)n));
            level.m_8767_(ParticleTypes.f_175830_,p.f_82479_,p.f_82480_,p.f_82481_,1,.06,.06,.06,0);
        }
        // X7 (2.6.18, lane voices): the strike (volume 1.6) cracks 80 blocks (trident thunder at 1.6 carried 26); the quiet charge stays vanilla
        level.m_6263_(null,target.m_20185_(),target.m_20186_(),target.m_20189_(),volume>=1F?bons.spaceprogram.voices.Voices.strike(SoundEvents.f_12521_):bons.spaceprogram.voices.Voices.own(c,SoundEvents.f_12521_),SoundSource.HOSTILE,Math.min(1F,volume),1.3f);
    }

    // ------------------------------------------------------------------ 2.6.18 (space sweep 7, lane herds): A12
    /** A spot under the open sky on Mars (owner decision: its surface has no life; the Hollows keep theirs).
     *  mars_all_mobs (lane herds): the same test, now in MarsSkyRule, which runs it for every mob's spawn attempt: the
     *  world compared by a cached key (no string built per call), then the sky light, as before. */
    static boolean marsSky(Level level,BlockPos pos){
        return MarsSkyRule.marsSky(level,pos);
    }
    /** 2.6.18 (lane herds, the owner's rule): the same test for a spawn check, whose world is the ServerLevel for natural
     *  spawning and a WorldGenRegion for chunk generation (its sky light is lit by then: SPAWN follows LIGHT). */
    static boolean marsSky(net.minecraft.world.level.LevelAccessor level,BlockPos pos){
        return MarsSkyRule.marsSky(level,pos);
    }
    /** A herd's leader (lowest entity id within 24), or this one when it has no herd. */
    private static CreatureEntity leader(CreatureEntity c,WildLife.WildGoal g){return g.leader!=null&&g.leader.m_6084_()?g.leader:c;}
    /** A horizontal unit vector stable for one creature (its line's direction). */
    private static Vec3 lineOf(CreatureEntity c){double a=Math.floorMod(c.m_20148_().hashCode(),3600)/3600.0*Math.PI*2;return new Vec3(Math.cos(a),0,Math.sin(a));}

    /** A12 e (FA-12): Bell fleets. Wild Bells within 24 of each other hang in a line 5 blocks apart along their leader's
     *  line (each takes its station by id and holds it); every 30 to 60 s a Bell sends a harmless arc into the nearest wild
     *  Spindrift within 12 (sparks and a quiet crack; the swarm is not hurt). Its strikes at what comes within 12 blocks
     *  are unchanged (CreatureEntity.impact, PreyGoal). Returns true while it moves to its station. */
    private static boolean fleet(CreatureEntity c,WildLife.WildGoal g){
        long now=g.now();
        if(now>=g.clock){
            g.clock=now+600+c.m_217043_().m_188503_(600);
            CreatureEntity swarm=nearest(c,"spindrift",12);
            if(swarm!=null&&c.m_9236_() instanceof ServerLevel level&&!c.isBusy()){arc(level,c,swarm,.6F);c.beginAction(CreatureEntity.SPECIAL,40);return true;}
        }
        if(g.mates.isEmpty())return false;
        // the leader drifts and sieves; the line forms on it. T6 (2.6.18): the others keep their stations every check
        // (station, called by WildLife's check), so here they only decline to sieve on their own.
        return leader(c,g)!=c;
    }
    /** T6 (2.6.18, A12 e): a Bell fleet keeps its line every check. (T6 rehearsal: the stations were re-taken once in 100
     *  ticks behind a leader that wandered at random and was pulled to the elder: a mean error of 2.1 blocks from the
     *  5-block spacing.) The leader holds its place and drifts 3 to 6 blocks at a slow pace every 30 to 60 s (or sieves a
     *  swarm on the habit check); each other Bell flies to its station, 5 x its rank along the leader's line, and holds it
     *  there. -1 = no fleet here or no room at the station (its wild life as before). */
    static int station(CreatureEntity c,WildLife.WildGoal g){
        if(g.mates.isEmpty())return -1;
        CreatureEntity lead=leader(c,g);long now=g.now();
        if(lead==c){
            // T6 follow-up: the line runs out on the side its Bells already hang (the mean of the others from the leader;
            // the Bell's own direction when they hang all round), fixed for 5 minutes. (T6-F loaded arm: the line ran the
            // other way, a Bell pressed against the leader on its way through and the line stood at 2.6 / 5.8 for 600
            // ticks.)
            if(c.habitAnchor==null||now>c.habitUntil){
                double sx=0,sz=0;for(CreatureEntity o:g.mates){sx+=o.m_20185_()-c.m_20185_();sz+=o.m_20189_()-c.m_20189_();}
                double len=Math.sqrt(sx*sx+sz*sz);
                c.habitAnchor=len>2*g.mates.size()?new Vec3(sx/len,0,sz/len):lineOf(c);c.habitUntil=now+6000;
            }
            if(now>=g.leadAt&&c.m_21573_().m_26571_()){
                g.leadAt=now+600+c.m_217043_().m_188503_(600);
                double a=c.m_217043_().m_188500_()*Math.PI*2,d=3+c.m_217043_().m_188500_()*3;
                Vec3 to=c.m_20182_().m_82520_(Math.cos(a)*d,0,Math.sin(a)*d);
                if(c.m_9236_().m_46859_(BlockPos.m_274561_(to.f_82479_,to.f_82480_,to.f_82481_)))c.m_21573_().m_26519_(to.f_82479_,to.f_82480_,to.f_82481_,.5);
            }
            return CreatureEntity.NONE;
        }
        Vec3 line=lead.habitAnchor!=null&&lead.habitAnchor.m_82556_()<1.01?lead.habitAnchor:lineOf(lead);
        Vec3 st=lead.m_20182_().m_82549_(line.m_82490_(5.0*g.rank));
        if(!c.m_9236_().m_46859_(BlockPos.m_274561_(st.f_82479_,st.f_82480_,st.f_82481_)))return -1;
        double d2=c.m_20238_(st);
        // T6 follow-up: far off it paths there; within 4 blocks it hovers onto the exact station, steered every tick
        // (WildLife's goal; a path ends a block or two short of its point, so T6-H's lines stood 1-3 blocks off)
        if(d2>16)c.m_21573_().m_26519_(st.f_82479_,st.f_82480_,st.f_82481_,.9);
        else{c.m_21573_().m_26573_();g.hoverLead=lead;g.hoverLine=line;}
        return CreatureEntity.NONE;
    }
    /** T6 (2.6.18, A12 f, g, i): a file's leader takes its next step as soon as its path is done (WildLife's file, every
     *  check; the habit check alone left it standing up to 4 s after each leg): the Strider's trek, the Pilgrims' crack,
     *  the Crawler's lines. */
    static void lead(CreatureEntity c,WildLife.WildGoal g){
        switch(c.species.id){
            case "suture_strider"->trek(c,g);
            case "silt_pilgrim"->pilgrimage(c,g);
            case "pavement_crawler"->crawl(c);
            default->{}
        }
    }

    /** A12 b (FA-10): the storm feast. While the diamond rain falls on Uranus or Neptune, a Haze Comb herd rises 10 blocks
     *  over where it was and opens into a wall: one line 3 blocks apart by id along the leader's line, each comb holding its
     *  sieving pass (FEASTING: the client loops the special clip). The Spindrift stops scattering and pours through
     *  (pour); the Harriers hunt three times as often (WildLife.PreyGoal). */
    private static boolean feast(CreatureEntity c,WildLife.WildGoal g){
        if(!WildLife.storm(c.m_9236_(),"cosmos:uranus_lands","cosmos:neptune_lands")){c.habitAnchor=null;return false;}
        long now=g.now();CreatureEntity lead=leader(c,g);
        // T6-K (2.6.18): the wall is placed once a storm (it is cleared when the storm ends) and holds there: 10 over where
        // the herd was. (Was: every 30 s a new anchor 10 over the herd's CURRENT height, so the wall climbed on all storm:
        // 7.5 blocks at 600 ticks, 25-37 at 1,800-3,000, and the check read whichever sample still had every comb feeding.)
        if(lead.habitAnchor==null){
            Vec3 base=g.herd!=null&&lead==c?g.herd:lead.m_20182_();
            lead.habitAnchor=wallAnchor(c.m_9236_(),base);lead.habitUntil=now+600;
        }
        int n=g.mates.size()+1;
        Vec3 spot=lead.habitAnchor.m_82549_(lineOf(lead).m_82490_(3.0*(g.rank-(n-1)/2.0)));
        // T6-K: a place in the wall that is not air: 1.5 over or under it, else the wall's clear centre (was: the comb fed
        // where it hung, up to 10 under the wall)
        if(!c.m_9236_().m_46859_(BlockPos.m_274561_(spot.f_82479_,spot.f_82480_,spot.f_82481_))){
            Vec3 up=spot.m_82520_(0,1.5,0),down=spot.m_82520_(0,-1.5,0);
            spot=c.m_9236_().m_46859_(BlockPos.m_274561_(up.f_82479_,up.f_82480_,up.f_82481_))?up
                :c.m_9236_().m_46859_(BlockPos.m_274561_(down.f_82479_,down.f_82480_,down.f_82481_))?down:lead.habitAnchor;
        }
        if(c.m_20238_(spot)>2.25){c.m_21573_().m_26519_(spot.f_82479_,spot.f_82480_,spot.f_82481_,1.0);g.holdMoving(100,CreatureEntity.FEASTING);return true;}
        g.hold(110,CreatureEntity.FEASTING);return true;
    }
    /** T6 follow-up (2.6.18): the storm wall's anchor: 10 blocks over base where the air above is clear for 12 there or up
     *  to 12 blocks to one side, else as high as the clearest of those columns allows (2 under its first block). (T6-F
     *  loaded arm: the wall never rose, 2.2 blocks: its place 10 up was not air, so every comb fed where it hung.) At most
     *  156 block reads, once a storm for a herd's leader (T6-K). */
    private static Vec3 wallAnchor(Level level,Vec3 base){
        // T6-K: 13 columns out to 12 blocks (was 5 out to 6; T6-K arm C found no clear column and its wall stood 6 up)
        int[][] off={{0,0},{6,0},{-6,0},{0,6},{0,-6},{6,6},{-6,6},{6,-6},{-6,-6},{12,0},{-12,0},{0,12},{0,-12}};
        Vec3 best=base;int bestUp=-1;int y0=(int)Math.floor(base.f_82480_);
        for(int[] o:off){
            int x=(int)Math.floor(base.f_82479_+o[0]),z=(int)Math.floor(base.f_82481_+o[1]),up=0;
            for(int k=1;k<=12;k++){BlockPos p=new BlockPos(x,y0+k,z);if(!level.m_46749_(p)||!level.m_46859_(p))break;up=k;}
            if(up>=12)return new Vec3(base.f_82479_+o[0],base.f_82480_+10,base.f_82481_+o[1]);
            if(up>bestUp){bestUp=up;best=new Vec3(base.f_82479_+o[0],base.f_82480_+Math.max(0,up-2),base.f_82481_+o[1]);}
        }
        return best;
    }
    /** A12 b: Spindrift in the ice giants' storm: no scattering; it drifts through the nearest feasting comb wall. */
    private static boolean pour(CreatureEntity c){
        if(!WildLife.storm(c.m_9236_(),"cosmos:uranus_lands","cosmos:neptune_lands"))return false;
        CreatureEntity comb=null;double d=576;
        for(CreatureEntity o:c.m_9236_().m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(24),o->o.m_6084_()&&o.isWild()&&o.species==Species.HAZE_COMB&&o.wildState()==CreatureEntity.FEASTING)){
            double od=c.m_20280_(o);if(od<d){d=od;comb=o;}
        }
        if(comb!=null){Vec3 past=comb.m_20182_().m_82549_(comb.m_20182_().m_82546_(c.m_20182_()).m_82490_(.6));c.m_21573_().m_26519_(past.f_82479_,past.f_82480_,past.f_82481_,.9);}
        return true;
    }

    /** A12 i (FA-35): salt licks. A Lode Grazer herd rings the raw nickel stone its leader found (radius 2.2, a place each
     *  by id) and rasps in turn, one every 2 s, in sparks (its special clip). Without a herd: grazing as before. */
    private static boolean lick(CreatureEntity c,WildLife.WildGoal g){
        CreatureEntity lead=leader(c,g);long now=g.now();
        if(lead==c&&(c.habitAnchor==null||now>c.habitUntil)){
            BlockPos p=c.m_217043_().m_188503_(2)==0?nearestBlock(c,"cosmos:raw_nickel_stone",8):null;
            c.habitAnchor=p==null?null:Vec3.m_82512_(p);c.habitUntil=now+400;
        }
        Vec3 lickAt=lead.habitAnchor;
        if(lickAt==null||g.mates.isEmpty())return grazePlant(c,FERRO_BLOOM)||graze(c,"cosmos:raw_nickel_stone",CreatureEntity.SPECIAL);   // A15 e: ferro bloom
        if(c.m_20238_(lickAt)>256)return false;
        int n=g.mates.size()+1;double a=(g.rank+.5)*Math.PI*2/n;
        Vec3 spot=new Vec3(lickAt.f_82479_+Math.cos(a)*2.2,c.m_20186_(),lickAt.f_82481_+Math.sin(a)*2.2);
        if(c.m_20238_(spot)>1.5){c.m_21573_().m_26519_(spot.f_82479_,spot.f_82480_,spot.f_82481_,.8);g.holdMoving(100,CreatureEntity.NONE);return true;}
        c.m_21563_().m_24946_(lickAt.f_82479_,lickAt.f_82480_,lickAt.f_82481_);
        if(!c.isBusy()&&(now/40)%n==g.rank){c.beginAction(CreatureEntity.SPECIAL,50);grazed(c,BlockPos.m_274446_(lickAt),c.m_9236_().m_8055_(BlockPos.m_274446_(lickAt)));}
        g.hold(100,CreatureEntity.NONE);return true;
    }

    /** A12 i (FA-21): convoys. Pavement Crawlers in a herd travel nose to tail (WildLife's file: each 3 blocks behind the
     *  one ahead); the leader keeps crawling its straight lines. Now and then a Crawler rasps the flourine it walks on
     *  (its special clip): the grazer of its card. */
    private static boolean convoy(CreatureEntity c,WildLife.WildGoal g){
        if(c.m_217043_().m_188503_(2)==0&&graze(c,"cosmos:flourine",CreatureEntity.SPECIAL))return true;
        return !g.mates.isEmpty()&&leader(c,g)!=c;   // followers: the file moves them; the leader crawls
    }

    /** A12 g (FA-25): a Marrow Lantern keeps beside the nearest wild Bellback within 24, 5 to 6 blocks off (the pod's
     *  healer). */
    private static boolean escort(CreatureEntity c){
        LivingEntity pod=null;double d=576;
        for(LivingEntity b:c.m_9236_().m_6443_(LivingEntity.class,c.m_20191_().m_82400_(24),b->WildLife.is(b,XenoMod.ID+":bellback")&&b.m_6084_()&&!(b instanceof net.minecraft.world.entity.TamableAnimal t&&t.m_21824_()))){
            double od=c.m_20280_(b);if(od<d){d=od;pod=b;}
        }
        if(pod==null||d<=42)return false;
        Vec3 side=c.m_20182_().m_82546_(pod.m_20182_()).m_82541_().m_82490_(5);
        Vec3 to=pod.m_20182_().m_82549_(side);
        c.m_21573_().m_26519_(to.f_82479_,to.f_82480_,to.f_82481_,1.0);return true;
    }

    /** A12 d (FA-22): the living umbrella. When Venus' acid storm starts, a wild Bastion Maw plants its feet, closes its
     *  shield (its special clip) and holds still, resting (idle_rest), until the storm ends; while it stands so, the acid
     *  spares a living thing within 2.5 blocks under its top (WildLife.Umbrella). */
    private static boolean umbrella(CreatureEntity c,WildLife.WildGoal g){
        if(!WildLife.storm(c.m_9236_(),"cosmos:venuslands"))return false;
        c.m_21573_().m_26573_();
        if(!(g.holding()&&g.holdState==CreatureEntity.RESTING)&&!c.isBusy())c.beginAction(CreatureEntity.SPECIAL,40);
        g.hold(110,CreatureEntity.RESTING);
        WildLife.Umbrella.open(c);
        return true;
    }

    /** A12 c (FA-11): the dusk chorus. Between day time 12000 and 13200 each Choir Spindle sings three to five phrases,
     *  spaced by its own hash: the special clip, a chord of three chimes (the clip's pitches 1, 1.26 and 1.5) heard 96
     *  blocks away, notes rising off its crown; horses (the Thornback herd) within 32 stop and turn to listen. */
    private static boolean chorus(CreatureEntity c){
        Level level=c.m_9236_();
        long t=level.m_46468_()%24000;
        if(t<12000||t>=13300||c.isBusy())return false;
        int h=Math.floorMod(c.m_20148_().hashCode(),9973);
        int phrases=3+h%3;long first=12000+h%200;
        boolean now=false;
        for(int k=0;k<phrases;k++){long at=first+k*(220+h%60);if(at<=13200&&at>t-100&&at<=t){now=true;break;}}
        if(!now||!(level instanceof ServerLevel server))return false;
        c.beginAction(CreatureEntity.SPECIAL,40);
        double top=c.m_20186_()+c.m_20206_();
        for(float pitch:CHORD_PITCHES)server.m_6263_(null,c.m_20185_(),top,c.m_20189_(),CHORD,SoundSource.NEUTRAL,1.0F,pitch);
        server.m_8767_(ParticleTypes.f_123758_,c.m_20185_(),top+.3,c.m_20189_(),6,.35,.3,.35,1.0);
        for(AbstractHorse horse:server.m_6443_(AbstractHorse.class,c.m_20191_().m_82400_(32),hz->hz.m_6084_()&&hz.m_20197_().isEmpty())){
            horse.m_21573_().m_26573_();horse.m_21563_().m_24960_(c,30,30);
        }
        return true;
    }

    /** A12 f (FA-13): Rift Hoppers leap the chasms. On the ground, one check in three, six tries 8 to 16 blocks away: a gap
     *  at the midpoint (air 4 blocks down under the line) and standing room on the far side within 4 up or down; then a leap
     *  along an arc 3 to 6 blocks high, 1 to 2 seconds long (CreatureEntity.leap: the arc is the path, no fall damage). Up
     *  to about 24 block reads in plain ground, a few dozen more where there are gaps. */
    private static boolean leapGap(CreatureEntity c){
        if(!c.m_20096_()||c.isBusy()||c.m_217043_().m_188503_(3)!=0)return false;
        Level level=c.m_9236_();var r=c.m_217043_();
        for(int i=0;i<6;i++){
            double a=r.m_188500_()*Math.PI*2,d=8+r.m_188500_()*8;
            double mx=c.m_20185_()+Math.cos(a)*d/2,mz=c.m_20189_()+Math.sin(a)*d/2;
            BlockPos mid=BlockPos.m_274561_(mx,c.m_20186_()-1,mz);
            if(!level.m_46749_(mid))continue;
            boolean gap=true;for(int dy=0;dy<4&&gap;dy++)gap=level.m_46859_(mid.m_6625_(dy));
            if(!gap)continue;
            BlockPos far=BlockPos.m_274561_(c.m_20185_()+Math.cos(a)*d,c.m_20186_(),c.m_20189_()+Math.sin(a)*d);
            if(!level.m_46749_(far))continue;
            for(int dy=4;dy>=-4;dy--){
                BlockPos foot=far.m_6630_(dy),floor=foot.m_7495_();
                if(level.m_46859_(foot)&&level.m_46859_(foot.m_7494_())&&level.m_8055_(floor).m_60783_(level,floor,Direction.UP)){
                    if(marsSky(level,foot))break;   // the Hollows' animals never leave the Hollows: no leap under Mars' sky
                    Vec3 to=new Vec3(foot.m_123341_()+.5,foot.m_123342_(),foot.m_123343_()+.5);
                    if(!clearArc(c,to,3+d/5))break;   // T6: never a leap into a wall, a rim or a ceiling
                    float yaw=(float)Math.toDegrees(Math.atan2(-(to.f_82479_-c.m_20185_()),to.f_82481_-c.m_20189_()));c.m_146922_(yaw);c.f_20883_=yaw;
                    c.leap(to,3+d/5,(int)(20+d*1.5));return true;
                }
            }
        }
        return false;
    }
    /** T6 (2.6.18): the whole arc of a leap is free for the creature's box, the landing included (samples every half
     *  block along CreatureEntity's arc). (T6 rehearsal, arm C: a Hopper aimed across the gap to the next platform, its arc
     *  met the side of that platform's wall, the leap ended against it and the Hopper fell into the gap.) At most about 32
     *  box checks, only for a leap already found over a gap. */
    static boolean clearArc(CreatureEntity c,Vec3 to,double arc){
        Level level=c.m_9236_();Vec3 from=c.m_20182_();net.minecraft.world.phys.AABB box=c.m_20191_();
        int n=Math.max(8,(int)Math.ceil(from.m_82554_(to)*2));
        for(int i=1;i<=n;i++){
            double t=i/(double)n;
            Vec3 p=from.m_165921_(to,t).m_82520_(0,4*arc*t*(1-t),0);
            if(!level.m_45756_(c,box.m_82383_(p.m_82546_(from))))return false;
        }
        return true;
    }

    /** A12 f (FA-14): Strider caravans. The herd's leader picks a heading every 50 s and walks 12 blocks along it whenever
     *  its path ends; three paths that cannot be found turn it. The others follow in file (WildLife's file, 3.5 blocks). */
    private static boolean trek(CreatureEntity c,WildLife.WildGoal g){
        if(g.mates.isEmpty())return false;
        if(leader(c,g)!=c)return true;   // in the file: no grazing on the march
        long now=g.now();var r=c.m_217043_();
        // T6 (2.6.18): the heading bends 30-90 degrees every 50 s, and 60-110 degrees toward the side with more open ground
        // at the first leg that cannot go on (was: a new random heading, or one after three failed paths: a file that
        // turned back on itself folded in two)
        if(c.habitAnchor==null){double a=r.m_188500_()*Math.PI*2;c.habitAnchor=new Vec3(Math.cos(a),0,Math.sin(a));c.habitUntil=now+1000;g.step=0;}
        if(now>c.habitUntil||g.step>0){
            boolean blocked=g.step>0;
            double old=Math.atan2(c.habitAnchor.f_82481_,c.habitAnchor.f_82479_);
            double turn=Math.toRadians(blocked?60+r.m_188503_(51):30+r.m_188503_(61));
            double a=blocked?(run(c,old+turn)>=run(c,old-turn)?old+turn:old-turn):(r.m_188499_()?old+turn:old-turn);
            c.habitAnchor=new Vec3(Math.cos(a),0,Math.sin(a));c.habitUntil=now+1000;g.step=0;
        }
        if(!c.m_21573_().m_26571_())return true;
        Vec3 to=c.m_20182_().m_82549_(c.habitAnchor.m_82490_(12));
        BlockPos t=BlockPos.m_274561_(to.f_82479_,to.f_82480_,to.f_82481_);
        if(!c.m_9236_().m_46749_(t)||marsSky(c.m_9236_(),t)){g.step++;return false;}   // never out under Mars' sky
        if(!c.m_21573_().m_26519_(to.f_82479_,to.f_82480_,to.f_82481_,.8)){g.step++;return true;}
        // a leg that ends within 5 blocks of here is blocked: the next check turns the heading
        net.minecraft.world.level.pathfinder.Path p=c.m_21573_().m_26570_();
        if(p==null||p.m_77395_()==null||p.m_77395_().m_164697_(c.m_20183_())<5)g.step++;
        return true;
    }
    /** T6: walkable ground along a heading from the creature, in blocks up to 12 (air at the feet and above, a sturdy
     *  floor, a block up or down a step); at most 36 columns, when a blocked leg turns a trek. */
    private static int run(CreatureEntity c,double a){
        Level level=c.m_9236_();double dx=Math.cos(a),dz=Math.sin(a);int y=c.m_146904_();
        for(int k=1;k<=12;k++){
            int x=(int)Math.floor(c.m_20185_()+dx*k),z=(int)Math.floor(c.m_20189_()+dz*k);
            boolean ok=false;
            for(int dy=1;dy>=-1&&!ok;dy--){
                BlockPos foot=new BlockPos(x,y+dy,z),floor=foot.m_7495_();
                if(level.m_46749_(foot)&&level.m_46859_(foot)&&level.m_46859_(foot.m_7494_())&&level.m_8055_(floor).m_60783_(level,floor,Direction.UP)){ok=true;y+=dy;}
            }
            if(!ok)return k-1;
        }
        return 12;
    }
    /** A12 f (FA-14): a Ravel Hound with nothing to hunt keeps 16 to 24 blocks from the nearest Strider herd's centre, pacing it
     *  (one 32-block query a check). */
    private static boolean shadow(CreatureEntity c){
        double x=0,y=0,z=0;int n=0;
        for(CreatureEntity o:c.m_9236_().m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(32),o->o.m_6084_()&&o.isWild()&&o.species==Species.SUTURE_STRIDER)){
            x+=o.m_20185_();y+=o.m_20186_();z+=o.m_20189_();n++;
        }
        if(n==0)return false;
        Vec3 herd=new Vec3(x/n,y/n,z/n);double d=Math.sqrt(c.m_20238_(herd));
        if(d>=16&&d<=24)return false;
        Vec3 dir=d<1e-3?new Vec3(1,0,0):c.m_20182_().m_82546_(herd).m_82490_(1/d);
        Vec3 to=herd.m_82549_(new Vec3(dir.f_82479_,0,dir.f_82481_).m_82490_(20));
        if(marsSky(c.m_9236_(),BlockPos.m_274561_(to.f_82479_,c.m_20186_(),to.f_82481_)))return false;   // T6: never out under Mars' sky
        c.m_21573_().m_26519_(to.f_82479_,c.m_20186_(),to.f_82481_,d>24?1.0:.9);return true;
    }

    /** A12 g (FA-20): the pilgrimage. A Silt Pilgrim herd's leader samples 16 points within 48 every 10 s for open water (a
     *  crack in Europa's ice: water under the open sky) and walks there, the others in file 2.5 blocks apart, sliding in one
     *  after another; after a minute in the water it climbs back onto the ice and rests two minutes before the next. */
    private static boolean pilgrimage(CreatureEntity c,WildLife.WildGoal g){
        if(g.mates.isEmpty())return false;
        if(leader(c,g)!=c)return true;   // in the file
        long now=g.now();Level level=c.m_9236_();
        if(c.m_20069_()){
            if(g.clock==0)g.clock=now;
            if(now-g.clock<1200)return true;
            BlockPos land=shore(c);
            if(land!=null){c.m_21573_().m_26519_(land.m_123341_()+.5,land.m_123342_(),land.m_123343_()+.5,.9);c.habitAnchor=null;c.habitUntil=now+2400;}
            return true;
        }
        g.clock=0;
        if(c.habitAnchor==null&&now<c.habitUntil)return false;   // resting between pilgrimages
        // T6 (2.6.18): the leader is asked every check now (Ecology.lead): it looks for a crack at most every 5 s
        if((c.habitAnchor==null||(now/200)%2==0&&!c.m_21573_().m_26572_())&&now>=g.leadAt){
            g.leadAt=now+100;
            BlockPos crack=crack(c);
            if(crack!=null){c.habitAnchor=Vec3.m_82512_(crack);c.habitUntil=now+2400;}
        }
        if(c.habitAnchor==null)return false;
        Vec3 to=c.habitAnchor;
        if(!c.m_21573_().m_26572_())c.m_21573_().m_26519_(to.f_82479_,to.f_82480_,to.f_82481_,.8);
        return true;
    }
    /** Open water near the creature: the nearest crack along 16 rays (every 3 blocks from 6 to 48 out, nearest first on
     *  each ray): a column whose top block is water with air above, within 12 blocks of its height. Loaded columns only;
     *  at most 240 heightmap reads, a leader's check every 10 s. */
    private static BlockPos crack(CreatureEntity c){
        Level level=c.m_9236_();double base=c.m_217043_().m_188500_()*Math.PI*2;
        BlockPos best=null;double bd=Double.MAX_VALUE;
        for(int i=0;i<16;i++){
            double a=base+i*Math.PI/8;
            for(int d=6;d<=48;d+=3){
                int x=(int)Math.floor(c.m_20185_()+Math.cos(a)*d),z=(int)Math.floor(c.m_20189_()+Math.sin(a)*d);
                BlockPos col=new BlockPos(x,c.m_146904_(),z);
                if(!level.m_46749_(col))break;
                int top=level.m_6924_(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,x,z);
                BlockPos w=new BlockPos(x,top-1,z);
                if(Math.abs(top-c.m_20186_())<12&&level.m_6425_(w).m_205070_(FluidTags.f_13131_)&&level.m_46859_(w.m_7494_())){
                    if(d<bd){bd=d;best=w;}
                    break;
                }
            }
        }
        return best;
    }
    /** Standing room on solid ground 4 to 12 blocks away (out of the water). */
    private static BlockPos shore(CreatureEntity c){
        Level level=c.m_9236_();var r=c.m_217043_();
        for(int i=0;i<16;i++){
            double a=r.m_188500_()*Math.PI*2,d=4+r.m_188500_()*8;
            BlockPos p=BlockPos.m_274561_(c.m_20185_()+Math.cos(a)*d,c.m_20186_()+2,c.m_20189_()+Math.sin(a)*d);
            if(!level.m_46749_(p))continue;
            for(int dy=0;dy>=-4;dy--){
                BlockPos foot=p.m_6630_(dy),floor=foot.m_7495_();
                if(level.m_46859_(foot)&&level.m_46859_(foot.m_7494_())&&level.m_6425_(floor).m_76178_()&&level.m_8055_(floor).m_60783_(level,floor,Direction.UP))return foot;
            }
        }
        return null;
    }

    /** A12 j (FA-24): a spot under a frost cap within 10 blocks (the cap 2 to 8 blocks over standing room), for a Veilkit in
     *  Glacio's ice fall; 12 samples. */
    static BlockPos underCap(CreatureEntity c){
        Level level=c.m_9236_();var r=c.m_217043_();BlockPos here=c.m_20183_();
        for(int i=0;i<12;i++){
            BlockPos p=here.m_7918_(r.m_188503_(21)-10,0,r.m_188503_(21)-10);
            if(!level.m_46749_(p))continue;
            for(int dy=2;dy>=-3;dy--){
                BlockPos foot=p.m_6630_(dy),floor=foot.m_7495_();
                if(!level.m_46859_(foot)||!level.m_8055_(floor).m_60783_(level,floor,Direction.UP))continue;
                for(int up=2;up<=8;up++)if("bons_space_program:frost_cap_cap".equals(String.valueOf(ForgeRegistries.BLOCKS.getKey(level.m_8055_(foot.m_6630_(up)).m_60734_()))))return foot;
                break;
            }
        }
        return null;
    }
}
