package bons.spaceprogram.thirdkind;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** 2.7.0 (an earlier pass): the creatures live wild on the Cosmic Horizons worlds. Wild populations (S2) spawn from the
 *  biome modifiers in data/bons_space_program/forge/biome_modifier/wild; a wild creature is tamed by feeding it its
 *  culture (S3 was not picked); a creature born on a home world wears that world's morph (S1); predators hunt their
 *  prey (part of S4). Hooks, agreed with an earlier pass: CreatureEntity's WILD/MORPH data, finalizeSpawn -> onSpawn,
 *  the end of configureGoals -> addGoals, the first line of mobInteract -> interact. Tables: WildTable (generated). */
@Mod.EventBusSubscriber(modid=XenoMod.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class WildLife {
    private WildLife(){}

    // ------------------------------------------------------------------ morphs (S1)
    /** 1 = the species' homeworld morph when this dimension is one of its homes, else 0. */
    static int morphFor(String speciesId,String dimension){Set<String> home=WildTable.HOME.get(speciesId);return home!=null&&home.contains(dimension)?1:0;}
    /** The morph texture in a texture folder ("textures/entity/menagerie/"), or null when the species has none. */
    static ResourceLocation morphTexture(String dir,String speciesId){return morphTexture(dir,speciesId,0);}
    /** Morph variant i, painted from base variant i: <id>_<morph>.png, <id>_<morph>_v1.png, ... (null without a morph). */
    static ResourceLocation morphTexture(String dir,String speciesId,int variant){
        String m=WildTable.MORPH.get(speciesId);if(m==null)return null;
        return XenoMod.id(dir+speciesId+"_"+m+(variant==0?"":"_v"+variant)+".png");
    }
    /** Legacy and lab creatures carry no morph flag: they wear the morph while they are on one of their home worlds. */
    static boolean atHome(String speciesId,Entity e){return morphFor(speciesId,e.m_9236_().m_46472_().m_135782_().toString())>0;}

    /** Venus species shrug off Cosmic Horizons' acid contact effect (cosmos:sulphuric_sensation applies cosmos:burning_skin damage, not heat, so
     *  fire immunity does not cover it); called from their canBeAffected. */
    public static boolean acidProof(String speciesId,net.minecraft.world.effect.MobEffectInstance effect){
        return WildTable.ACID_PROOF.contains(speciesId)&&"cosmos:sulphuric_sensation".equals(String.valueOf(ForgeRegistries.MOB_EFFECTS.getKey(effect.m_19544_())));
    }

    // ------------------------------------------------------------------ spawning (S2)
    static boolean wildReason(MobSpawnType reason){return reason==MobSpawnType.NATURAL||reason==MobSpawnType.CHUNK_GENERATION||reason==MobSpawnType.SPAWNER||reason==MobSpawnType.STRUCTURE;}
    /** 2.6.18 (lane herds): the reasons by which the world places a wild animal by itself (the natural spawner, chunk
     *  generation, and vanilla's reinforcements, patrols and events; the herd director spawns as NATURAL). */
    static boolean worldPlaced(MobSpawnType reason){return reason==MobSpawnType.NATURAL||reason==MobSpawnType.CHUNK_GENERATION||reason==MobSpawnType.REINFORCEMENT||reason==MobSpawnType.PATROL||reason==MobSpawnType.EVENT;}
    /** finalizeSpawn: an untamed spawn is wild (no owner, its species' temperament); any spawn on a home world wears its
     *  morph. L6-03 (2.6.12): every reason but a conversion, so spawn eggs, dispensers and /summon too (only natural,
     *  structure and spawner spawns were, and the rest were neither wild nor tame: no goals, flyers sank, never tameable).
     *  A Biomancy serum conversion is tamed right after it (PhenotypeSerum). */
    static void onSpawn(CreatureEntity e,ServerLevelAccessor level,MobSpawnType reason){
        if(reason!=MobSpawnType.CONVERSION&&!e.m_21824_()){e.setWild(true);e.setFuel(12);}
        if(e.morph()==0)e.setMorph(morphFor(e.species.id,level.m_6018_().m_46472_().m_135782_().toString()));
        // 2.6.18 (lane herds, A11 d, FA-32): a natural Veilkit or Thimblemaw is a colony, one animal drawn as four to six
        // (one of the 20 natural places, not four to eight); a spawn egg, a vat or a command still gives one
        if(WildConfig.colonies()&&COLONY.contains(e.species.id)&&!e.m_21824_()&&(reason==MobSpawnType.NATURAL||reason==MobSpawnType.CHUNK_GENERATION))
            e.setColony(4+e.m_217043_().m_188503_(3));
    }
    /** A11 d (2.6.18): the small species that live as colonies. */
    static final Set<String> COLONY=Set.of("veilkit","thimblemaw");
    /** Mod-bus setup (2.6.18, lane herds): A12 d's living umbrella answers Ad Astra's acid rain; 2.21.0: without Ad Astra
     *  OwnAir's acid rain asks {@link #umbrella} itself. */
    @SubscribeEvent public static void setup(net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent ev){
        if(bons.spaceprogram.lifesupport.Air.AD_ASTRA)ev.enqueueWork(()->{
            try{UmbrellaRain.register();}
            catch(Throwable t){org.apache.logging.log4j.LogManager.getLogger("Bons Space Program").warn("Bons Space Program [wildlife]: the Bastion Maw's shelter from acid rain is off ({})",t.toString());}
        });
    }
    /** This one stands under a Bastion Maw that has closed against the acid rain. */
    public static boolean umbrella(net.minecraft.server.level.ServerLevel level,LivingEntity e){return Umbrella.sheltered(level,e);}
    @SubscribeEvent public static void placements(SpawnPlacementRegisterEvent ev){
        Menagerie.TYPES.forEach((species,type)->register(ev,type.get(),species.id));
        register(ev,XenoMod.THORNBACK.get(),"thornback");
        // 2.6.10: the Bellback and Veilwing are ours (no Ice and Fire); Biomancy stays optional, its creatures only with it
        register(ev,MountContent.BELLBACK.get(),"bellback");register(ev,MountContent.VEILWING.get(),"veilwing");
        if(XenoMod.BIOMANCY)BiomancyContent.EXPERIMENTS.forEach((id,type)->register(ev,type.get(),id));
    }
    /** B1: natural spawns of this mob refused in its WildTable.REFUSE dimensions (spawners and eggs are never refused). */
    static boolean allowed(String id,ServerLevelAccessor level,MobSpawnType reason){
        Set<String> no=WildTable.REFUSE.get(id);
        return no==null||!wildReason(reason)||!no.contains(level.m_6018_().m_46472_().m_135782_().toString());
    }
    private static <T extends Mob> void register(SpawnPlacementRegisterEvent ev,EntityType<T> type,String id){
        String p=WildTable.PLACEMENT.get(id);if(p==null)return;
        SpawnPlacements.Type t=switch(p){case "IN_WATER"->SpawnPlacements.Type.IN_WATER;case "NO_RESTRICTIONS"->SpawnPlacements.Type.NO_RESTRICTIONS;default->SpawnPlacements.Type.ON_GROUND;};
        ev.register(type,t,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,(et,level,reason,pos,random)->canSpawn(id,p,level,reason,pos),SpawnPlacementRegisterEvent.Operation.REPLACE);
    }
    /** The whole spawn rule (the entities' own checkSpawnRules return true, so caves and daylight both work): water for
     *  swimmers, open air near terrain or a cloud deck for floaters, a sturdy floor (of the habitat's blocks, if any) for the rest. */
    static boolean canSpawn(String id,String placement,ServerLevelAccessor level,MobSpawnType reason,BlockPos pos){
        if(reason==MobSpawnType.SPAWNER)return true;
        // 2.6.18 (lane herds; the owner's standing rule "Mars' surface is lifeless, the Hollows keep their life", Q9): the
        // world places none of ours under Mars' open sky by itself (T6-Q's watch: four natural Suture Striders spawned on
        // open ground at y 119 where a Hollows biome reaches the sky, and stayed there); the director's own test (allowedHere).
        // Commands, eggs, breeding, structures, conversions and spawner blocks as before.
        if(worldPlaced(reason)&&Ecology.marsSky(level,pos))return false;
        switch(placement){
            case "IN_WATER":return level.m_6425_(pos).m_205070_(FluidTags.f_13131_)&&level.m_6425_(pos.m_7494_()).m_205070_(FluidTags.f_13131_);
            case "NO_RESTRICTIONS":{
                if(!level.m_8055_(pos).m_60795_())return false;
                BlockPos q=pos;for(int i=0;i<32;i++){q=q.m_7495_();if(!level.m_8055_(q).m_60795_())return true;}
                return false;
            }
            default:{
                if(WildTable.SKY.contains(id)&&!level.m_45527_(pos))return false;            // surface grazers: open sky only
                BlockPos below=pos.m_7495_();BlockState floor=level.m_8055_(below);
                if(!floor.m_60783_(level,below,Direction.UP)&&!Flora.is(floor))return false;   // S5 covers count as floor
                String[] want=WildTable.FLOOR.get(id);if(want==null)return true;
                String key=bons.spaceprogram.standin.StandIns.key(floor.m_60734_());   // 2.21.0: our stand-ins by Ad Astra's names
                for(String w:want)if(w.equals(key))return true;
                return false;
            }
        }
    }

    // ------------------------------------------------------------------ taming (S3 not picked: feed its culture)
    /** First line of CreatureEntity.mobInteract: a wild creature fed its culture fills one heart of its trust (2.6.18, lane
     *  companions, A14 c / Q13 b: companions.Trust) and accepts the feeder at the last heart, after at most 3 / 5 / 8 feeds by
     *  tier, or sooner on the old 1 in 3 / 5 / 8 roll; returns null for every other case so the normal interaction runs. */
    static InteractionResult interact(CreatureEntity e,Player player,InteractionHand hand){
        if(!e.isWild()||e.m_21824_())return null;
        ItemStack held=player.m_21120_(hand);
        var culture=XenoMod.CONTENT.get(e.species.culture+"_culture");
        if(culture==null||held.m_41720_()!=culture.get())return null;
        if(e.m_9236_().m_5776_())return InteractionResult.SUCCESS;
        if(!player.m_7500_())held.m_41774_(1);
        int odds=e.species.tier==1?3:e.species.tier==2?5:8;
        if(bons.spaceprogram.companions.Trust.accepts(e,player,odds)&&!ForgeEventFactory.onAnimalTame(e,player)){
            e.m_21828_(player);e.setWild(false);e.m_21573_().m_26573_();e.m_6710_(null);e.setMode(CreatureEntity.FOLLOW);
            e.m_9236_().m_7605_(e,(byte)7);e.beginAction(CreatureEntity.HAPPY,32);
        }else bons.spaceprogram.companions.Trust.refused(e,player);   // 2.6.18: a heart rises and the feeder reads the count (was a smoke puff)
        return InteractionResult.CONSUME;
    }

    // ------------------------------------------------------------------ wild behaviour
    static void addGoals(CreatureEntity e,GoalSelector goals,GoalSelector targets){
        goals.m_25352_(2,new WildGoal(e));
        if(e.species.fighter())targets.m_25352_(4,new PreyGoal(e));
    }
    /** Predators of the food webs (S4): who hunts whom, keyed by the hunter's species id (the new species' enum rows are
     *  generated as they are accepted, so nothing here names them as constants). */
    private static final Map<String,Predicate<LivingEntity>> PREY=new HashMap<>();
    static {
        PREY.put("ravel_hound",o->is(o,"bons_space_program:scarlet_cleaver")||o instanceof CreatureEntity c&&c.species==Species.SUTURE_STRIDER&&c.m_6162_());
        PREY.put("needlejack",o->o instanceof CreatureEntity c&&c.species==Species.KNUCKLEBACK&&c.isWild());
        PREY.put("choir_spindle",o->is(o,"bons_space_program:fumarole_boar"));
        PREY.put("glass_harrier",o->is(o,"bons_space_program:haze_comb")&&o instanceof CreatureEntity c&&c.isWild());
        // Jupiter's apex: discharges at anything that comes within 12 blocks (players, their pets, other mobs), never at the wild web it feeds on
        PREY.put("jovian_bell",o->(o instanceof Player||o instanceof Mob)&&!(o instanceof CreatureEntity c&&c.isWild()));
    }
    /** How far a wild predator looks for prey: the Jovian Bell's discharge reach is 12 blocks, the hunters' 16. */
    static double preyRange(CreatureEntity c){return bell(c)?12:16;}
    static boolean bell(CreatureEntity c){return "jovian_bell".equals(c.species.id);}
    static boolean is(Entity o,String id){return id.equals(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(o.m_6095_())));}

    /** 2.6.18 (lane herds): whether o hunts c: a hostile (Enemy) or a wild predator whose prey c is. */
    static boolean hunts(LivingEntity o,CreatureEntity c){
        if(o instanceof net.minecraft.world.entity.monster.Enemy)return o.m_6084_();
        if(o instanceof CreatureEntity k&&k!=c&&k.isWild()&&k.m_6084_()){Predicate<LivingEntity> p=PREY.get(k.species.id);return p!=null&&p.test(c);}
        return false;
    }
    /** FA-23 (2.6.18): night on a world with a day cycle, day time 13000..23000; a world with a fixed time has no night routine. */
    static boolean night(net.minecraft.world.level.Level level){
        if(level.m_6042_().m_63967_())return false;
        long t=level.m_46468_()%24000;return t>=13000&&t<23000;
    }
    /** Dusk and night (day time 12000..23000) on a world with a day cycle: when the roosting Veilwing hunts more. */
    static boolean duskOrNight(net.minecraft.world.level.Level level){
        if(level.m_6042_().m_63967_())return false;
        long t=level.m_46468_()%24000;return t>=12000&&t<23000;
    }
    static String dim(net.minecraft.world.level.Level level){return level.m_46472_().m_135782_().toString();}
    /** A planet storm (Cosmic Horizons' weather through compat/PlanetWeather) on one of the named worlds. */
    static boolean storm(net.minecraft.world.level.Level level,String... worlds){
        if(!level.m_46471_())return false;String d=dim(level);for(String w:worlds)if(w.equals(d))return true;return false;
    }
    /** FA-23: hunters awake at night (their prey check twice as often then). */
    static final Set<String> NOCTURNAL=Set.of("ravel_hound","needlejack");
    /** A12 f, g, i (2.6.18): species that travel in single file, and the gap to the one ahead. */
    static final Map<String,Double> FILE=Map.of("suture_strider",3.5,"silt_pilgrim",2.5,"pavement_crawler",3.0);

    /** Wild life for wild creatures only: fight (fighters) or flee (the rest), keep with the herd, wander; refills the
     *  ranged creatures' ammunition slowly. One check every 20 ticks unless fighting; never runs for tame ones.
     *  2.6.18 (space sweep 7, lane herds; WildConfig behaviour = false gives 2.6.17's): the herd follows its elder and
     *  guards its calves, calves keep to an adult, herds rest in a ring at night and huddle in Glacio's ice fall, files
     *  (Strider caravans, Pilgrim lines, Crawler convoys) follow the one ahead, wild flyers soar (A12 a) instead of
     *  sinking to the deck, and a creature can hold still for a habit (Ecology: a fleet station, the comb wall, the
     *  living umbrella). Cost: the same one herd query every 3 s (now also elder, leader, calves), one hunter query near a
     *  calf every 3 s for herds with calves, a few block reads for a soaring anchor every 15 to 30 s; soaring steers every
     *  tick from numbers alone (a probe of two blocks every 10 ticks). */
    static final class WildGoal extends Goal{
        final CreatureEntity c;int next,herdAge,ecologyAge;Vec3 herd;
        /** The herd at the last herd check (same species, wild, within 24, without this one), its elder, its leader (lowest
         *  entity id, this one included), a calf in it, and this one's rank by id. */
        List<CreatureEntity> mates=List.of();CreatureEntity elder,leader,calf;int rank;
        /** Game time until which this creature holds still for a habit, and the state its client shows meanwhile. */
        long holdUntil;int holdState;
        /** A12 c: the calf the adults close around, while a hunter is near it. */
        CreatureEntity guardCalf;long guardUntil;
        /** A habit's own clock and counter (Ecology: a Bell's next charge, a Pilgrim's time in the water, a trek's blocked
         *  paths); one species per creature, so one pair is enough. */
        long clock;int step;
        WildGoal(CreatureEntity c){this.c=c;next=Math.floorMod(c.m_19879_(),20);m_7021_(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean m_8036_(){return c.isWild()&&!c.m_21824_()&&!c.m_20159_()&&carriesOnlyCreatures();}
        @Override public boolean m_8045_(){return m_8036_();}
        @Override public boolean m_183429_(){return true;}
        @Override public void m_8041_(){c.m_21573_().m_26573_();c.soaring=false;c.setWildState(CreatureEntity.NONE);holdUntil=0;fileAhead=null;hoverLead=null;guardR=0;asleep=false;restTries=0;huddled=false;huddleTries=0;}
        /** L6-01 (2.6.12): a wild creature carrying wild ones (a Lode Grazer under a Thimblemaw) keeps its wild life; only
         *  a player aboard stops it, as before (it stood still for good under its rider). */
        private boolean carriesOnlyCreatures(){for(Entity p:c.m_20197_())if(!(p instanceof CreatureEntity))return false;return true;}
        long now(){return c.m_9236_().m_46467_();}
        /** Ecology: hold still for this many ticks, the client showing state. */
        void hold(int ticks,int state){holdUntil=now()+ticks;holdState=state;holdMoves=false;}
        /** The same while a move of the habit's own goes on (to a fleet station, the comb wall): nothing else moves it. */
        void holdMoving(int ticks,int state){holdUntil=now()+ticks;holdState=state;holdMoves=true;}
        boolean holdMoves;
        boolean holding(){return now()<holdUntil;}
        /** A12 j: the frost cap a Veilkit hides under in Glacio's ice fall (found once, kept while it is near). */
        BlockPos hideAt;
        /** T6 (2.6.18): the one ahead in a file (set by the check, followed every 5 ticks), the gap, the last place aimed at. */
        CreatureEntity fileAhead;double fileGap;Vec3 fileTarget;
        /** T6: lying down for the night (a sleeper stays down while the ring settles) and the checks spent walking to it. */
        boolean asleep;int restTries;
        /** T6-K: lying in a Glacio ice-fall huddle, and the checks spent walking to its centre. */
        boolean huddled;int huddleTries;
        /** T6: a formation leader's next slow drift (the Bell fleet's leader holds its place between drifts) or next search
         *  (the Pilgrims' leader looks for a crack at most every 5 s). */
        long leadAt;
        /** T6: a fleet Bell hovering onto its station: its leader and the line (set by Ecology.station each check). */
        CreatureEntity hoverLead;Vec3 hoverLine;
        /** T6: this adult's place in the ring round a guarded calf (angle and radius; 0 = none). */
        double guardA,guardR;
        @Override public void m_8037_(){
            LivingEntity target=c.m_5448_();boolean bell=bell(c);
            // the Bell holds its place over the decks: it lets go of what leaves 16 blocks and never gives chase
            if(target!=null&&(!c.validEnemy(target)||c.m_20280_(target)>(bell?256:1024))){c.m_6710_(null);target=null;}
            if(c.isBusy()&&c.action()!=CreatureEntity.HURT){c.m_21573_().m_26573_();if(target!=null)c.m_21563_().m_24960_(target,25,25);return;}
            if(target!=null&&c.species.fighter()){
                c.soaring=false;holdUntil=0;
                c.m_21563_().m_24960_(target,25,25);double d=c.m_20280_(target);
                if(d<Math.pow(c.species.ranged()?18:c.species.reach(),2)&&c.m_142582_(target))c.startAttack(target);
                // 2.6.18 (lane herds, the owner's rule): no chase toward a target that stands under Mars' open sky: the
                // refusal of go() (every other wild move's target) for the one move that follows an entity, not a place.
                // The hunter keeps its target and still strikes it within reach; it only does not path out under the sky.
                if(--next<=0){next=10;if(Ecology.marsSky(c.m_9236_(),target.m_20183_()))c.m_21573_().m_26573_();
                    else if(!bell&&(!c.species.ranged()||d>100))c.m_21573_().m_5624_(target,1.15);else c.m_21573_().m_26573_();}
                return;
            }
            if(c.leaping())return;                                   // A12 f: a leap runs to its end
            boolean life=WildConfig.behaviour();
            if(life&&c.soaring)Soar.steer(c);                        // A12 a: soaring steers every tick (no path)
            if(life&&fileAhead!=null&&(c.f_19797_+c.m_19879_())%5==0)follow();   // T6: a file follows the one ahead every 5 ticks
            // T6: the calf guard re-aims every 5 ticks too (the ring trailed a running calf by a second), and an adult within 3
            // blocks of its place in the ring walks onto it steered every tick (a path ends a block short of its point)
            if(life&&guardCalf!=null&&now()<guardUntil&&guardCalf.m_6084_()){
                if((c.f_19797_+c.m_19879_())%5==0)guard(guardCalf);
                if(guardCalf!=c&&guardR>0){Vec3 to=guardCalf.m_20182_().m_82520_(Math.cos(guardA)*guardR,0,Math.sin(guardA)*guardR);
                    if(c.m_20238_(to)<9){c.m_21573_().m_26573_();c.m_21566_().m_6849_(to.f_82479_,to.f_82480_,to.f_82481_,1.0);}}
            }
            // T6: a Bell near its station hovers onto it, steered every tick (a path stops a block or two short)
            if(life&&hoverLead!=null){
                if(!hoverLead.m_6084_()||hoverLead.m_9236_()!=c.m_9236_())hoverLead=null;
                else{Vec3 st=hoverLead.m_20182_().m_82549_(hoverLine.m_82490_(5.0*rank));c.m_21566_().m_6849_(st.f_82479_,st.f_82480_,st.f_82481_,.5);}
            }
            if(--next>0)return;
            next=20;
            if(c.f_19797_%200<20&&c.species.ranged()&&c.fuel()<12)c.setFuel(c.fuel()+1);
            c.setWildState(check(life));
        }
        /** One check a second: what to do, and the state the client shows. */
        private int check(boolean life){
            boolean wasSoaring=c.soaring;c.soaring=false;
            if(!life){   // 2.6.17's wild life, in its order
                if(++ecologyAge>=5){ecologyAge=0;if(Ecology.tick(c,this))return CreatureEntity.NONE;}   // S4, every 100 ticks
                if(!c.species.fighter()){LivingEntity threat=threat();if(threat!=null){flee(threat);return CreatureEntity.NONE;}}
                if(++herdAge>=3){herdAge=0;herd=herdCentre();}
                if(herd!=null&&c.m_20182_().m_82557_(herd)>144){go(herd.f_82479_,herd.f_82480_,herd.f_82481_,1.0);return CreatureEntity.NONE;}
                if(c.m_21573_().m_26571_()&&c.m_217043_().m_188503_(4)==0&&!"pavement_crawler".equals(c.species.id))wander();
                return CreatureEntity.NONE;
            }
            boolean ecology=++ecologyAge>=5;if(ecology)ecologyAge=0;
            fileAhead=null;hoverLead=null;   // T6: set again by file() / Ecology.station while this one still walks a file / holds a station
            // a threat first (a sleeping herd wakes and runs), then the herd check, the calf guard and the night: habits wait
            if(!c.species.fighter()){LivingEntity threat=threat();if(threat!=null){holdUntil=0;hideAt=null;asleep=false;restTries=0;huddled=false;huddleTries=0;
                if(!(c.m_6162_()&&toAdults(threat)))flee(threat);return CreatureEntity.NONE;}}   // T6: a calf runs in among its adults
            if(++herdAge>=3){herdAge=0;herd=herdCentre();if(WildConfig.calves())guardCalves();}
            else if((calf!=null||c.m_6162_())&&WildConfig.calves())guardCalves();   // T6: a herd with a calf looks for its hunters every check (was every 3)
            if(guardCalf!=null&&now()<guardUntil&&guardCalf.m_6084_()){holdUntil=0;asleep=false;restTries=0;guard(guardCalf);return CreatureEntity.NONE;}
            guardCalf=null;guardR=0;
            int s=restAtNight();if(s>=0){holdUntil=0;return s;}
            if(ecology&&Ecology.tick(c,this)){   // S4, every 100 ticks
                if(FILE.containsKey(c.species.id)&&!mates.isEmpty()&&leader!=c)file();   // T6: a follower keeps following then too
                if(bell(c)&&!mates.isEmpty())Ecology.station(c,this);                    // and a fleet Bell its station
                return holding()?holdState:CreatureEntity.NONE;
            }
            if(bell(c)){s=Ecology.station(c,this);if(s>=0)return s;}   // T6: a fleet keeps its stations every check
            if(holding()){if(!holdMoves&&holdState!=CreatureEntity.SOARING)c.m_21573_().m_26573_();else c.soaring=wasSoaring&&holdState==CreatureEntity.SOARING;return holdState;}
            if(c.m_6162_()&&!FILE.containsKey(c.species.id)&&keepToAdult())return CreatureEntity.NONE;   // in a file a calf keeps its place in the line
            s=huddle();if(s>=0)return s;
            if(file())return CreatureEntity.NONE;
            if(Soar.flies(c)&&Soar.update(c,this))return CreatureEntity.SOARING;   // a flock keeps together on its leader's circle
            if(herd!=null&&c.m_20182_().m_82557_(herd)>(elder!=null?64:144)){go(herd.f_82479_,herd.f_82480_,herd.f_82481_,1.0);return CreatureEntity.NONE;}
            // the Pavement Crawler keeps to its straight lines (Ecology.crawl); everything else wanders at random
            if(c.m_21573_().m_26571_()&&c.m_217043_().m_188503_(4)==0&&!"pavement_crawler".equals(c.species.id))wander();
            return CreatureEntity.NONE;
        }
        /** A close player who is not sneaking (sneak up to tame), a monster, or whoever just hurt it. */
        private LivingEntity threat(){
            var box=c.m_20191_().m_82400_(c.species.tier==1?5:7);
            for(Player p:c.m_9236_().m_6443_(Player.class,box,p->p.m_6084_()&&!p.m_5833_()&&!p.m_7500_()&&!p.m_6144_()))if(c.m_142582_(p))return p;
            // 2.6.17 (bug sweep, sweep 7's creature lane): any hostile (Enemy), not only Monster subclasses: Europa's Hollow
            // Lurker is a WaterAnimal that implements Enemy, so the natives never fled their own ocean's predator
            for(LivingEntity m:c.m_9236_().m_6443_(LivingEntity.class,box,m->m instanceof net.minecraft.world.entity.monster.Enemy&&m.m_6084_()))if(c.m_142582_(m))return m;
            LivingEntity hurt=c.m_21188_();
            return hurt!=null&&c.f_19797_-c.m_21213_()<100?hurt:null;
        }
        private void flee(LivingEntity threat){
            Vec3 away=c.m_20182_().m_82546_(threat.m_20182_()).m_82541_();
            go(c.m_20185_()+away.f_82479_*10,c.m_20186_()+(c.species.aerial()?3:0),c.m_20189_()+away.f_82481_*10,1.3);
            if(!c.isBusy())c.beginAction(CreatureEntity.STARTLE,20);
        }
        /** T6 (2.6.18, A12 c): a threatened or hunted calf runs in behind the nearest adult of its herd within 16 (the side away
         *  from the threat) instead of away on its own; false when it has no adult near (it flees as before). */
        private boolean toAdults(LivingEntity threat){
            CreatureEntity best=null;double d=256;
            for(CreatureEntity o:mates)if(!o.m_6162_()&&o.m_6084_()){double od=c.m_20280_(o);if(od<d){d=od;best=o;}}
            if(best==null)return false;
            Vec3 behind=best.m_20182_().m_82546_(threat.m_20182_());behind=new Vec3(behind.f_82479_,0,behind.f_82481_);
            behind=behind.m_82556_()<1e-4?Vec3.f_82478_:behind.m_82541_().m_82490_(.6+best.m_20205_()*.5+c.m_20205_()*.5);
            Vec3 to=best.m_20182_().m_82549_(behind);
            if(c.m_20238_(to)>1.0){go(to.f_82479_,to.f_82480_,to.f_82481_,1.3);if(!c.isBusy())c.beginAction(CreatureEntity.STARTLE,20);}
            else c.m_21573_().m_26573_();   // sheltered: it stays (T6-H: a calf that kept running drew its ring after it)
            return true;
        }
        /** T6 (A12 c): the herd closes around its hunted calf: each adult takes its own place in a ring just outside the calf
         *  (by rank, 0.6 blocks between bodies) instead of all walking at its middle; the calf itself runs in to its adults. */
        private void guard(CreatureEntity young){
            if(young==c){LivingEntity h=hunter(young);if(h!=null&&toAdults(h))return;go(young.m_20185_(),young.m_20186_(),young.m_20189_(),1.25);return;}
            int n=0,k=0;for(CreatureEntity o:mates)if(!o.m_6162_()){n++;if(o.m_19879_()<c.m_19879_())k++;}
            double a=(k+.5)*Math.PI*2/(n+1),r=.6+c.m_20205_()*.5+young.m_20205_()*.5;
            guardA=a;guardR=r;
            Vec3 to=young.m_20182_().m_82520_(Math.cos(a)*r,0,Math.sin(a)*r);
            if(c.m_20238_(to)>9)go(to.f_82479_,to.f_82480_,to.f_82481_,1.25);else c.m_21573_().m_26573_();   // near: steered every tick
        }
        /** The hunter nearest a calf within 12 that is hunting it (its target is the calf) or is within 6 of it (or null).
         *  T6-K (2.6.18): a hunter that only passes within 12 no longer counts (T6-K arm BL: Glass Harriers circling a Haze
         *  Comb herd in the storm held all four combs in the calf guard for the whole storm, none fed). */
        private LivingEntity hunter(CreatureEntity young){
            LivingEntity best=null;double d=Double.MAX_VALUE;
            for(LivingEntity o:c.m_9236_().m_6443_(LivingEntity.class,young.m_20191_().m_82400_(12),o->o!=c&&o!=young&&hunts(o,young))){
                double od=o.m_20280_(young);
                if(od>36&&!(o instanceof net.minecraft.world.entity.Mob m&&m.m_5448_()==young))continue;
                if(od<d){d=od;best=o;}
            }
            return best;
        }
        /** The herd: its centre (2.6.18: its elder's place when it has one, A11 b: the herd follows the elder), its members,
         *  leader, rank and a calf. The elder itself leads (no centre to return to). */
        private Vec3 herdCentre(){
            double x=0,y=0,z=0;int n=0;CreatureEntity old=null,low=c,young=null;int below=0;
            List<CreatureEntity> all=new ArrayList<>();
            for(CreatureEntity o:c.m_9236_().m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(24),o->o!=c&&o.species==c.species&&o.isWild()&&o.m_6084_())){
                x+=o.m_20185_();y+=o.m_20186_();z+=o.m_20189_();n++;all.add(o);
                if(o.elder()&&(old==null||o.scale()>old.scale()))old=o;
                if(o.m_19879_()<low.m_19879_())low=o;
                if(o.m_19879_()<c.m_19879_())below++;
                if(o.m_6162_()&&young==null)young=o;   // a calf of the herd (guardCalves looks at every one of them)
            }
            mates=all;leader=low;rank=below;calf=young;
            elder=WildConfig.elders()&&!c.elder()?old:null;
            if(n==0||c.elder()&&WildConfig.elders())return null;
            if(elder!=null)return elder.m_20182_();
            return new Vec3(x/n,y/n,z/n);
        }
        /** A12 c (FA-15): a hunter within 12 of one of the herd's calves: fighters take it on, the others close around the calf
         *  for 3 s (a check of their own threat comes first: one within 5 or 7 blocks is fled as before). */
        private void guardCalves(){
            if(!HerdDirector.CALF_SPECIES.contains(c.species.id))return;
            // T6: a hunted calf runs in to its adults itself (it fled on its own, and the herd trailed it)
            if(c.m_6162_()){if(!mates.isEmpty()&&hunter(c)!=null){guardCalf=c;guardUntil=now()+60;}return;}
            if(calf==null)return;
            // T6: the hunted calf, of every calf in the herd (it guarded only the first one found, so a herd with two calves
            // could stand still while a hunter took the other)
            for(CreatureEntity young:mates){
                if(!young.m_6162_())continue;
                LivingEntity h=hunter(young);
                if(h==null)continue;
                if(c.species.fighter()){if(c.validEnemy(h))c.m_6710_(h);return;}
                guardCalf=young;guardUntil=now()+60;return;
            }
        }
        /** A12 c (FA-15): a calf keeps within 3 blocks of the nearest adult of its herd. */
        private boolean keepToAdult(){
            CreatureEntity best=null;double d=256;
            for(CreatureEntity o:mates)if(!o.m_6162_()){double od=c.m_20280_(o);if(od<d){d=od;best=o;}}
            if(best==null||d<=9)return false;
            go(best.m_20185_(),best.m_20186_(),best.m_20189_(),1.1);return true;
        }
        /** A12 j (FA-23): at night a grazing herd lies down in a ring around its centre (fighters, flyers and floaters keep
         *  their night as before). -1 = not resting, NONE = walking to its place, RESTING = lying there. */
        private int restAtNight(){
            if(c.species.fighter()||c.species.aerial()||!night(c.m_9236_())){asleep=false;restTries=0;return -1;}
            if(mates.isEmpty())return restHere(c.m_20182_(),0);
            // the ring's centre: the mean of the whole herd, this one included (rig 1: around the elder's own place, the
            // elder chased its own ring spot all night and nobody lay down)
            double x=c.m_20185_(),y=c.m_20186_(),z=c.m_20189_();
            for(CreatureEntity o:mates){x+=o.m_20185_();y+=o.m_20186_();z+=o.m_20189_();}
            int n=mates.size()+1;Vec3 centre=new Vec3(x/n,y/n,z/n);
            double r=1.5+.4*mates.size(),a=(rank+.5)*Math.PI*2/(mates.size()+1);
            Vec3 spot=centre.m_82520_(Math.cos(a)*r,0,Math.sin(a)*r);
            // T6 (2.6.18): a sleeper stays down while the ring settles (its place moves as the others come in) unless it ends
            // 4 blocks off; one that cannot reach its place in 10 checks lies down where it stands (a wall or a body in the way).
            // (T6 rehearsal: at most 2 of 5 lay down at once, the others kept getting up for a place that had moved.)
            double d2=c.m_20238_(spot);
            if(asleep&&d2<16){c.m_21573_().m_26573_();return CreatureEntity.RESTING;}
            if(d2>2.75&&restTries<10){restTries++;asleep=false;go(spot.f_82479_,spot.f_82480_,spot.f_82481_,.8);return CreatureEntity.NONE;}
            asleep=true;c.m_21573_().m_26573_();return CreatureEntity.RESTING;
        }
        private int restHere(Vec3 spot,double slack){
            if(c.m_20238_(spot)>slack+.5&&slack>0){go(spot.f_82479_,spot.f_82480_,spot.f_82481_,.8);return CreatureEntity.NONE;}
            c.m_21573_().m_26573_();return CreatureEntity.RESTING;
        }
        /** A12 j (FA-24): Glacio's ice fall: the Veilkits creep under the frost caps, the other grazers pack together at the
         *  herd centre and wait it out. Veilwings stay on the ground (Veilwing). */
        private int huddle(){
            if(c.species.fighter()||c.species.aerial()||!storm(c.m_9236_(),"cosmos:glacio_lands")){huddled=false;huddleTries=0;return -1;}
            if(c.species==Species.VEILKIT){
                if(hideAt==null||c.m_20275_(hideAt.m_123341_()+.5,hideAt.m_123342_(),hideAt.m_123343_()+.5)>144)hideAt=Ecology.underCap(c);
                BlockPos under=hideAt;
                if(under!=null){Vec3 v=Vec3.m_82539_(under);if(c.m_20238_(v)>1){go(v.f_82479_,v.f_82480_,v.f_82481_,1.0);return CreatureEntity.NONE;}c.m_21573_().m_26573_();return CreatureEntity.RESTING;}
            }
            if(herd==null)return restHere(c.m_20182_(),0);
            // T6-K (2.6.18): as at night, one lying in the huddle stays down while the pack settles (its centre moves as the
            // others come in) unless it ends 4 blocks off, and one that cannot get within 2 of the centre in 10 checks lies
            // where it stands (T6-J arm C: 2 of 3 lying at the check's one sample; the night rest had the same fault)
            double d2=c.m_20238_(herd);
            if(huddled&&d2<16){c.m_21573_().m_26573_();return CreatureEntity.RESTING;}
            if(d2>4.5&&huddleTries<10){huddleTries++;huddled=false;go(herd.f_82479_,herd.f_82480_,herd.f_82481_,.8);return CreatureEntity.NONE;}
            huddled=true;c.m_21573_().m_26573_();return CreatureEntity.RESTING;
        }
        /** A12 f, g, i (FA-14, FA-20, FA-21): in a file each member follows the one with the next lower entity id, spacing
         *  blocks behind it; the first (lowest id) leads (Ecology: the trek, the crack, the deck edge). */
        private boolean file(){
            Double gap=FILE.get(c.species.id);
            if(gap==null||mates.isEmpty())return false;
            if(leader==c){
                // T6 (2.6.18): the leader leads. It waits while the last of its file trails by more than the file's length,
                // else it takes its next leg as soon as a path ends (Ecology.lead, every check). It is never pulled back to
                // the elder in the middle of its line nor sent on a random wander between legs: both folded the line
                // (T6 rehearsal: an intact line drawn out in 7 and 20 of 120 samples).
                double tail=0;for(CreatureEntity o:mates)tail=Math.max(tail,c.m_20280_(o));
                double reach=gap*mates.size()+6;
                if(tail>reach*reach){c.m_21573_().m_26573_();return true;}
                if(c.m_21573_().m_26571_())Ecology.lead(c,this);
                return true;
            }
            CreatureEntity ahead=null;
            for(CreatureEntity o:mates)if(o.m_19879_()<c.m_19879_()&&(ahead==null||o.m_19879_()>ahead.m_19879_()))ahead=o;
            if(ahead==null)return false;
            fileAhead=ahead;fileGap=gap;
            follow();
            return true;
        }
        /** A12 f, g, i: a follower's step, at the check and every 5 ticks between (T6: a follower that went to its place
         *  once a second stood while the one ahead walked on, so the links stretched past 6 blocks at every leg). The
         *  place is gap blocks from the one ahead on the line between them (rig 1: a place behind its body wandered round
         *  it whenever it stood and turned), so a moving leader draws the herd out into a line; closer than the gap it
         *  waits; a new path only when the place moved a block or the old path ended. */
        private void follow(){
            CreatureEntity ahead=fileAhead;
            if(ahead==null||!ahead.m_6084_()||ahead.m_9236_()!=c.m_9236_()){fileAhead=null;return;}
            // the one ahead slid into the water: follow it in (rig 2: the chain held its gap at the edge of the crack)
            if(ahead.m_20069_()&&!c.m_20069_()){go(ahead.m_20185_(),ahead.m_20186_(),ahead.m_20189_(),1.0);fileTarget=null;return;}
            Vec3 link=c.m_20182_().m_82546_(ahead.m_20182_());double len=link.m_82553_();
            if(len<fileGap-.5){c.m_21573_().m_26573_();fileTarget=null;return;}
            Vec3 spot=len<1e-3?ahead.m_20182_():ahead.m_20182_().m_82549_(link.m_82490_(fileGap/len));
            if(c.m_20238_(spot)<=1.0){fileTarget=null;return;}
            if(fileTarget!=null&&fileTarget.m_82557_(spot)<1.0&&!c.m_21573_().m_26571_())return;
            fileTarget=spot;go(spot.f_82479_,spot.f_82480_,spot.f_82481_,len>fileGap+1.5?1.25:.95);
        }
        private void wander(){
            var r=c.m_217043_();var level=c.m_9236_();BlockPos here=c.m_20183_();
            for(int attempt=0;attempt<6;attempt++){
                BlockPos t=here.m_7918_(r.m_188503_(21)-10,r.m_188503_(7)-3,r.m_188503_(21)-10);
                if(c.species.aerial()){if(level.m_46859_(t)){go(t.m_123341_()+.5,t.m_123342_()+.5,t.m_123343_()+.5,1.0);return;}continue;}
                if("IN_WATER".equals(WildTable.PLACEMENT.get(c.species.id))||c.species.amphibious()&&c.m_20069_()){
                    if(level.m_6425_(t).m_205070_(FluidTags.f_13131_)){go(t.m_123341_()+.5,t.m_123342_()+.5,t.m_123343_()+.5,1.0);return;}continue;
                }
                for(int dy=3;dy>=-4;dy--){
                    BlockPos foot=t.m_7918_(0,dy,0);BlockPos floor=foot.m_7495_();
                    if(level.m_46859_(foot)&&level.m_46859_(foot.m_7494_())&&level.m_8055_(floor).m_60783_(level,floor,Direction.UP)){
                        go(foot.m_123341_()+.5,foot.m_123342_(),foot.m_123343_()+.5,.8);return;
                    }
                }
            }
        }
        void go(double x,double y,double z,double speed){
            // T6 follow-up: on Mars no wild creature walks to a place under the open sky (owner decision: its surface has no
            // life; T6-H arm B: a director Hopper wandered into a skylight pit and stood there between two passes)
            if(Ecology.marsSky(c.m_9236_(),BlockPos.m_274561_(x,y,z)))return;
            c.m_21573_().m_26519_(x,y,z,speed);
        }
    }

    /** A12 a (2.6.18, space sweep 7 lane herds, FA-09): wild flyers soar. Today a wild Cathedral Ray or Glass Harrier gets a
     *  sink whenever it has no path and picks a new point within 10 blocks one check in four, so it sits on the deck. By day
     *  it now circles an anchor in wide slow loops: the Tidewing's steering (an anchor, a radius, a turn rate, no
     *  pathfinding): the anchor over its herd's centre, 24 to 40 blocks over the ground below for a Ray (16 to 32 wide), 14 to
     *  22 for a Harrier (10 to 16), kept 6 blocks under a deck above, a new anchor every 15 to 30 s; a flock follows its
     *  leader's circle, spaced along it, so it turns as one. At night (or when a habit or a threat moves it) it settles as
     *  before. FlyingMoveControl turns it toward a point half a radian ahead on the circle, so it banks (CreatureEntity's
     *  client roll from the yaw rate). Unloaded ground counts as no room (nothing is ever loaded). */
    static final class Soar{
        private Soar(){}
        static boolean flies(CreatureEntity c){return c.species.locomotion==Species.Locomotion.FLIGHT&&c.isWild()&&!night(c.m_9236_());}
        static boolean ray(CreatureEntity c){return c.species==Species.CATHEDRAL_RAY;}
        static boolean update(CreatureEntity c,WildGoal g){
            long now=g.now();
            CreatureEntity lead=g.leader!=null&&g.leader!=c&&g.leader.soaring&&g.leader.soarAnchor!=null?g.leader:null;
            if(lead!=null){
                c.soarAnchor=lead.soarAnchor;c.soarRadius=lead.soarRadius;c.soarClockwise=lead.soarClockwise;c.soarUntil=lead.soarUntil;c.soarBaseY=lead.soarBaseY;
                c.soarAngle=lead.soarAngle-(lead.soarClockwise?1:-1)*.32*g.rank;
            }else if(c.soarAnchor==null||now>=c.soarUntil){if(!anchor(c,g))return false;}
            c.soaring=true;return true;
        }
        private static boolean anchor(CreatureEntity c,WildGoal g){
            Level level=c.m_9236_();var r=c.m_217043_();
            Vec3 centre=g.herd!=null?g.herd:c.m_20182_();
            // T6 follow-up (2.6.18): a flight keeps circling where it circled while its herd is still about that circle. (The
            // herd centre of a flock spread along its circle lies ON the circle, so each new anchor moved the circle a radius
            // on: every 15-30 s a step of 16-32 blocks, until the flight had wandered off its deck, over the void, and out of
            // the director's 128 blocks.)
            if(c.soarAnchor!=null){double dx=centre.f_82479_-c.soarAnchor.f_82479_,dz=centre.f_82481_-c.soarAnchor.f_82481_;
                if(dx*dx+dz*dz<=(c.soarRadius+16)*(c.soarRadius+16))centre=new Vec3(c.soarAnchor.f_82479_,centre.f_82480_,c.soarAnchor.f_82481_);}
            BlockPos col=BlockPos.m_274561_(centre.f_82479_,c.m_20186_(),centre.f_82481_);
            if(!level.m_46749_(col))return false;
            int ground=groundBelow(level,col);
            if(ground==Integer.MIN_VALUE){
                // T6 follow-up (2.6.18): over open void the flight makes for the nearest deck within 48 blocks (8 ways at 16,
                // 32 and 48, the heightmap) and circles over it (T6-F arm C: 168 of 269 Ray samples hung over the void beside
                // Saturn's deck); with no deck near it keeps about this height, as before
                BlockPos deck=nearestDeck(level,centre,c.m_146904_());
                if(deck!=null){centre=new Vec3(deck.m_123341_()+.5,centre.f_82480_,deck.m_123343_()+.5);col=BlockPos.m_274561_(centre.f_82479_,c.m_20186_(),centre.f_82481_);ground=deck.m_123342_();}
                else ground=col.m_123342_()-30;   // over open void: keep about this height
            }
            int want=ground+(ray(c)?24+r.m_188503_(17):14+r.m_188503_(9));
            int top=Math.min(level.m_151558_()-8,want+6);
            for(int y=ground+2;y<=top;y++)if(!level.m_46859_(new BlockPos(col.m_123341_(),y,col.m_123343_()))){want=Math.min(want,y-7);break;}
            if(want<ground+8)return false;   // a deck too close above: no room to soar here
            c.soarAnchor=new Vec3(centre.f_82479_,want+.5,centre.f_82481_);c.soarBaseY=want+.5;
            c.soarRadius=ray(c)?16+r.m_188503_(17):10+r.m_188503_(7);
            // T6 follow-up: a circle that would hang mostly over the void beside a deck is drawn in (4 points on it, at least
            // 3 over ground within 64 below, never under 8 wide): the flight stays over its deck
            while(c.soarRadius>8&&overGround(level,centre,c.soarRadius,want)<3)c.soarRadius=Math.max(8,c.soarRadius-4);
            c.soarClockwise=r.m_188499_();
            c.soarAngle=Math.atan2(c.m_20189_()-centre.f_82481_,c.m_20185_()-centre.f_82479_);
            c.soarUntil=g.now()+300+r.m_188503_(300);
            return true;
        }
        /** The first solid block under col within 64 (its y), or MIN_VALUE over open void. */
        private static int groundBelow(Level level,BlockPos col){
            for(int y=col.m_123342_();y>Math.max(level.m_141937_(),col.m_123342_()-64);y--)if(!level.m_46859_(new BlockPos(col.m_123341_(),y,col.m_123343_())))return y;
            return Integer.MIN_VALUE;
        }
        /** T6: a column's top (the heightmap) when it lies within 64 under y: ground under a flyer there. */
        private static int topUnder(Level level,int x,int z,int y){
            BlockPos p=new BlockPos(x,y,z);if(!level.m_46749_(p))return Integer.MIN_VALUE;
            int top=level.m_6924_(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            return top>level.m_141937_()&&top<=y&&top>y-64?top:Integer.MIN_VALUE;
        }
        /** T6: the nearest deck under a flyer's height, 8 ways at 16, 32 and 48 blocks from centre (24 heightmap reads). */
        private static BlockPos nearestDeck(Level level,Vec3 centre,int y){
            for(int d=16;d<=48;d+=16)for(int k=0;k<8;k++){
                double a=k*Math.PI/4;int x=(int)Math.floor(centre.f_82479_+Math.cos(a)*d),z=(int)Math.floor(centre.f_82481_+Math.sin(a)*d);
                int top=topUnder(level,x,z,y);
                if(top!=Integer.MIN_VALUE)return new BlockPos(x,top,z);
            }
            return null;
        }
        /** T6: of 4 points on a circle of radius r round centre, how many have ground within 64 under height y. */
        private static int overGround(Level level,Vec3 centre,double r,int y){
            int n=0;
            for(int k=0;k<4;k++){double a=k*Math.PI/2;if(topUnder(level,(int)Math.floor(centre.f_82479_+Math.cos(a)*r),(int)Math.floor(centre.f_82481_+Math.sin(a)*r),y)!=Integer.MIN_VALUE)n++;}
            return n;
        }
        /** Every tick while soaring: the angle moves on at about 0.2 blocks a tick along the circle; the target is half a
         *  radian ahead; every 10 ticks a two-block probe at the target lifts the circle and tightens it when it is blocked. */
        static void steer(CreatureEntity c){
            Vec3 a=c.soarAnchor;if(a==null){c.soaring=false;return;}
            double dir=c.soarClockwise?1:-1;
            c.soarAngle+=dir*.2/Math.max(6,c.soarRadius);
            double ahead=c.soarAngle+dir*.5;
            double tx=a.f_82479_+Math.cos(ahead)*c.soarRadius,tz=a.f_82481_+Math.sin(ahead)*c.soarRadius,ty=a.f_82480_;
            if((c.f_19797_+c.m_19879_())%10==0){
                BlockPos p=BlockPos.m_274561_(tx,ty,tz);Level level=c.m_9236_();
                // unloaded ahead: a tighter circle; a block ahead: also 3 higher, at most 12 over where the circle began
                if(!level.m_46749_(p))c.soarRadius=Math.max(8,c.soarRadius-2);
                else if(!level.m_46859_(p)||!level.m_46859_(p.m_7494_())){
                    c.soarRadius=Math.max(8,c.soarRadius-2);
                    if(a.f_82480_+3<=c.soarBaseY+12)c.soarAnchor=a.m_82520_(0,3,0);
                }
            }
            c.m_21566_().m_6849_(tx,ty,tz,1.0);
        }
    }

    /** A12 d (2.6.18, FA-22): the living umbrella. A wild Bastion Maw closed under Venus' acid storm (Ecology) registers its
     *  shelter for 12 s, renewed every 5 s; Ad Astra's acid rain (AcidRainTickEvent, before each hit of 3 every 10 ticks;
     *  false = no damage) spares a living thing within 2.5 blocks of its centre whose feet are under its top. It takes a
     *  hazard away while you shelter; it adds none. Cost: one list of at most a few Maws per world, read per acid tick. */
    static final class Umbrella{
        private Umbrella(){}
        private static final Map<net.minecraft.server.level.ServerLevel,List<double[]>> SHELTERS=new java.util.WeakHashMap<>();
        static void open(CreatureEntity maw){
            if(!(maw.m_9236_() instanceof net.minecraft.server.level.ServerLevel level))return;
            long now=level.m_46467_();
            List<double[]> list=SHELTERS.computeIfAbsent(level,k->new ArrayList<>());
            list.removeIf(s->s[4]<now||s[5]==maw.m_19879_());
            // 12 s, renewed every 5 s: a busy clip delays a renewal (rig 1: 6 s let a sheltered stand lapse between two)
            list.add(new double[]{maw.m_20185_(),maw.m_20186_(),maw.m_20189_(),maw.m_20191_().f_82292_,now+240,maw.m_19879_()});
        }
        /** Ad Astra's acid rain tick: true = it deals the damage. */
        static boolean acid(net.minecraft.server.level.ServerLevel level,LivingEntity e){
            return !sheltered(level,e);
        }
        static boolean sheltered(net.minecraft.server.level.ServerLevel level,LivingEntity e){
            List<double[]> list=SHELTERS.get(level);if(list==null||list.isEmpty())return false;
            long now=level.m_46467_();
            for(double[] s:list){
                if(s[4]<now)continue;
                double dx=e.m_20185_()-s[0],dz=e.m_20189_()-s[2];
                if(dx*dx+dz*dz<=6.25&&e.m_20186_()>=s[1]-1.5&&e.m_20186_()<s[3])return true;
            }
            return false;
        }
    }

    /** Hunting (S4): a wild predator picks the nearest prey it can see within 16 blocks, now and then (one check in ten;
     *  2.6.18: one in five at night for the night hunters, FA-23; one in three for a Glass Harrier in the ice giants' storm,
     *  FA-10). */
    static final class PreyGoal extends Goal{
        final CreatureEntity c;final Predicate<LivingEntity> prey;
        PreyGoal(CreatureEntity c){this.c=c;this.prey=PREY.get(c.species.id);m_7021_(EnumSet.of(Flag.TARGET));}
        private int odds(){
            if(!WildConfig.behaviour())return 10;
            if(NOCTURNAL.contains(c.species.id)&&night(c.m_9236_()))return 5;
            if(c.species==Species.GLASS_HARRIER&&storm(c.m_9236_(),"cosmos:uranus_lands","cosmos:neptune_lands"))return 3;
            return 10;
        }
        @Override public boolean m_8036_(){
            if(prey==null||!c.isWild()||c.m_21824_()||c.m_5448_()!=null||c.m_217043_().m_188503_(odds())!=0)return false;
            double range=preyRange(c);LivingEntity best=null;double d=range*range;
            for(LivingEntity o:c.m_9236_().m_6443_(LivingEntity.class,c.m_20191_().m_82400_(range),o->o!=c&&o.m_6084_()&&prey.test(o)&&c.validEnemy(o))){
                double od=c.m_20280_(o);if(od<d&&c.m_142582_(o)){best=o;d=od;}
            }
            if(best==null)return false;
            c.m_6710_(best);return true;
        }
        @Override public boolean m_8045_(){return false;}
    }
}
