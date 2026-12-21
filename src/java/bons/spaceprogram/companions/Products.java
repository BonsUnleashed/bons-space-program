package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

/** A14 a (2.6.18, space sweep 7, lane companions): products without killing. A fed, tame creature that has done what its
 *  kind does leaves its product once a day, into its own cargo (when it has room) or at its feet.
 *  <ul>
 *  <li>Fed: one plant feed by hand (#bons_space_program:plant_feed: the flora lane's Ember Resin, Aurora Sap and the two
 *      pods), or its own culture (Breeding.feedCulture); a carrier with plant feed in its cargo eats one by itself.</li>
 *  <li>What its kind does: per species ({@link #RULES}); instant (a hoard in its cabinet, a bell garden near, its
 *      habit's clip, dusk) or counted in seconds (wet, swimming, aloft, ridden, perched, guarding).</li>
 *  <li>Once a day: 24,000 ticks of game time after its last product (not the day clock: some worlds hold the time).</li>
 *  </ul>
 *  Cost: it runs inside CreatureEntity's existing once-a-second check, only for tame creatures, and does work only while
 *  one is fed and off its timer: a few comparisons, at most 16 block reads (NEAR) or 5 (WET, ON, ALOFT). Nothing ticks
 *  that did not tick in 2.6.17. Wild creatures, NoAI copies and vat displays are left out (Companions.second). */
public final class Products {
    public static final TagKey<Item> PLANT_FEED=TagKey.m_203882_(Registries.f_256913_,new ResourceLocation(bons.spaceprogram.BonsSpaceProgram.MOD_ID,"plant_feed"));
    public static final long DAY=24000L;
    /** The conditions: HOARD its cargo holds something; NEAR one of the blocks within 6; ON it stands on one of them;
     *  ACTION its clip of that kind is playing; DUSK day time 12000-13200; WET in water, rain or beside water; SWIM in
     *  water; ALOFT off the ground with 3 free blocks below; RIDDEN a player rides it; PERCHED it rides a player (the
     *  Veilkit's shoulder); GUARD ordered to guard. Counted ones need {@link Rule#seconds} seconds (one a check). */
    public enum Need{HOARD,NEAR,ON,ACTION,DUSK,WET,SWIM,ALOFT,RIDDEN,PERCHED,GUARD}
    public record Rule(String item,int count,int seconds,int action,String[] blocks,Need... needs){}
    public static final Map<String,Rule> RULES=new HashMap<>();
    private static final Map<String,Set<Block>> BLOCKS=new HashMap<>();
    private static final String NS=bons.spaceprogram.BonsSpaceProgram.MOD_ID+":";
    static{
        String[] none={};
        int atk=CreatureEntity.ATTACK,spc=CreatureEntity.SPECIAL,jump=CreatureEntity.JUMP;
        // the five the spec names, each a new item of ours
        RULES.put("loomkeeper",new Rule(NS+"silk_skein",1,0,-1,none,Need.HOARD));                        // keeps a hoard in its cabinet
        RULES.put("censerling",new Rule(NS+"censer_resin",1,0,-1,new String[]{NS+"aurora_bell"},Need.NEAR)); // near aurora bells
        RULES.put("haze_comb",new Rule(NS+"haze_jelly",1,30,-1,none,Need.ALOFT,Need.WET));               // floats aloft / in the rain
        RULES.put("glass_harrier",new Rule(NS+"shed_glass",2,30,atk,none,Need.ALOFT,Need.ACTION));        // on the wing / hunting
        RULES.put("cradleback",new Rule(NS+"brine_salt",2,30,-1,none,Need.WET));                         // wades the brine shore
        // the others, in the spec's spirit: the family's food or a vanilla material that fits the animal
        RULES.put("silt_pilgrim",new Rule(NS+"brine_salt",1,30,-1,new String[]{"minecraft:ice","minecraft:packed_ice","minecraft:blue_ice"},Need.WET,Need.ON));
        RULES.put("marrow_lantern",new Rule(NS+"pearl_roe",1,30,spc,none,Need.ACTION,Need.SWIM));         // healed / floated in water
        RULES.put("brine_button",new Rule(NS+"pearl_roe",1,30,spc,none,Need.SWIM,Need.ACTION));           // swam / gave water breathing
        RULES.put("cathedral_ray",new Rule("minecraft:phantom_membrane",1,60,-1,none,Need.RIDDEN,Need.ALOFT));   // a shed strip of sail
        RULES.put("spindrift",new Rule("minecraft:glowstone_dust",2,30,-1,none,Need.ALOFT));                  // its glowing motes
        RULES.put("jovian_bell",new Rule("minecraft:glowstone_dust",3,30,atk,none,Need.ALOFT,Need.ACTION));
        RULES.put("choir_spindle",new Rule("minecraft:amethyst_shard",2,0,-1,none,Need.DUSK));                 // it sang at dusk
        RULES.put("veilkit",new Rule(NS+"aroma_culture",1,60,spc,none,Need.PERCHED,Need.ACTION));         // rode your shoulder / warned you
        RULES.put("tholin_kite",new Rule(NS+"aroma_culture",1,60,-1,none,Need.RIDDEN));
        RULES.put("suture_strider",new Rule(NS+"cultured_protein",1,60,-1,none,Need.RIDDEN));
        RULES.put("rift_hopper",new Rule(NS+"cultured_protein",1,60,jump,none,Need.RIDDEN,Need.ACTION));
        RULES.put("ravel_hound",new Rule(NS+"cultured_protein",1,120,atk,none,Need.ACTION,Need.GUARD));
        RULES.put("needlejack",new Rule("minecraft:arrow",3,120,atk,none,Need.ACTION,Need.GUARD));            // shed quills
        RULES.put("knuckleback",new Rule("minecraft:bone_meal",3,120,-1,new String[]{"minecraft:ochre_froglight"},Need.NEAR,Need.GUARD));   // licked the vent lights
        RULES.put("bastion_maw",new Rule("minecraft:scute",1,120,atk,none,Need.GUARD,Need.ACTION));           // a shed shield plate
        RULES.put("ossuary_duelist",new Rule("minecraft:bone",2,120,atk,none,Need.ACTION,Need.GUARD));
        RULES.put("thimblemaw",new Rule(NS+"cultured_protein",1,0,-1,none,Need.HOARD));                   // its pouch carries something
        RULES.put("lode_grazer",new Rule(NS+"cultured_protein",1,0,-1,new String[]{"cosmos:raw_nickel_stone",NS+"ferro_bloom"},Need.NEAR,Need.HOARD));
        RULES.put("pavement_crawler",new Rule(NS+"cultured_protein",1,120,atk,none,Need.GUARD,Need.ACTION));
    }
    private Products(){}

    /** Once a second (Companions.second), server, tame creatures only. */
    static void tick(CreatureEntity c){
        Rule r=RULES.get(c.species.id);if(r==null)return;
        CompoundTag t=CompanionData.peek(c);
        long now=c.m_9236_().m_46467_();
        if(t!=null&&t.m_128454_("Next")>now)return;
        if(t==null||!t.m_128471_("Fed")){
            if(!eatFromCargo(c))return;
            t=CompanionData.tag(c);t.m_128379_("Fed",true);
        }
        if(!done(c,r,t))return;
        give(c,r);
        t.m_128473_("Fed");t.m_128473_("Done");t.m_128356_("Next",now+DAY);
    }
    /** Mobinteract (Companions.interact), server: a plant feed by hand. True = handled (eaten, or already fed today). */
    static boolean feed(CreatureEntity c,Player player,ItemStack held){
        CompoundTag t=CompanionData.tag(c);
        if(t.m_128471_("Fed")){player.m_5661_(Component.m_237110_("message.bons_space_program.product.fed",c.m_5446_()),true);return true;}
        ItemStack eaten=held.m_41777_();
        if(!player.m_7500_())held.m_41774_(1);
        t.m_128379_("Fed",true);
        eat(c,eaten);
        long wait=t.m_128454_("Next")-c.m_9236_().m_46467_();
        Component hint=Component.m_237110_("message.bons_space_program.product.hint."+c.species.id,c.m_5446_());
        player.m_5661_(wait>0?Component.m_237110_("message.bons_space_program.product.later",hint,(wait+1199)/1200):hint,true);
        return true;
    }
    /** Its own culture counts as a meal (Breeding.feedCulture). */
    static void meal(CreatureEntity c){CompanionData.tag(c).m_128379_("Fed",true);}
    public static boolean fed(CreatureEntity c){CompoundTag t=CompanionData.peek(c);return t!=null&&t.m_128471_("Fed");}

    private static void eat(CreatureEntity c,ItemStack food){
        if(c.m_9236_() instanceof ServerLevel level){
            level.m_8767_(new ItemParticleOption(ParticleTypes.f_123752_,food),c.m_20185_(),c.m_20186_()+c.m_20206_()*.6,c.m_20189_(),6,c.m_20205_()*.4,c.m_20206_()*.25,c.m_20205_()*.4,.04);
            level.m_6263_(null,c.m_20185_(),c.m_20186_(),c.m_20189_(),bons.spaceprogram.voices.Voices.own(c,SoundEvents.f_11912_),SoundSource.NEUTRAL,.6f,1.2f);
        }
        if(!c.isBusy())c.beginAction(CreatureEntity.HAPPY,32);
    }
    /** A carrier with plant feed among its cargo eats one when it is hungry. */
    private static boolean eatFromCargo(CreatureEntity c){
        // A shipment remains reserved across a pause, restart or partially full receiver.
        if (c.species == bons.spaceprogram.thirdkind.Species.THIMBLEMAW) {
            CompoundTag t = CompanionData.peek(c);
            if (c.mode() == CompanionPolicy.WORK || t != null && t.m_128471_("Shipment")) return false;
        }
        for(int i=0;i<c.cargo.m_6643_();i++){
            ItemStack s=c.cargo.m_8020_(i);
            if(!s.m_41619_()&&s.m_204117_(PLANT_FEED)){ItemStack one=s.m_41777_();s.m_41774_(1);c.cargo.m_6596_();eat(c,one);return true;}
        }
        return false;
    }
    private static boolean done(CreatureEntity c,Rule r,CompoundTag t){
        boolean counting=false;
        for(Need n:r.needs()){
            switch(n){
                case HOARD->{if(!c.cargo.m_7983_())return true;}
                case NEAR->{if(near(c,blocks(r.blocks()),6))return true;}
                case ON->{if(on(c,blocks(r.blocks())))counting=true;}
                case ACTION->{if(r.action()>=0&&c.action()==r.action())return true;}
                case DUSK->{long d=c.m_9236_().m_46468_()%DAY;if(d>=12000&&d<13200)return true;}
                case WET->{if(c.m_20070_()||wetBeside(c))counting=true;}
                case SWIM->{if(c.m_20069_())counting=true;}
                case ALOFT->{if(!c.m_20096_()&&clearBelow(c,3))counting=true;}
                case RIDDEN->{if(c.m_146895_() instanceof Player)counting=true;}
                case PERCHED->{if(c.m_20202_() instanceof Player)counting=true;}
                case GUARD->{if(c.mode()==CreatureEntity.GUARD)counting=true;}
            }
        }
        if(!counting)return false;
        int s=t.m_128451_("Done")+1;t.m_128405_("Done",s);
        return s>=r.seconds();
    }
    private static void give(CreatureEntity c,Rule r){
        Item item=ForgeRegistries.ITEMS.getValue(new ResourceLocation(r.item()));
        if(item==null)return;
        ItemStack stack=new ItemStack(item,r.count());
        if(stack.m_41619_())return;   // an id that is not registered maps to air
        // a carrier (9 slots or more) keeps it in its cargo; the one-slot courier's pouch is for its job: at its feet
        ItemStack rest=c.cargo.m_6643_()>=9?c.cargo.m_19173_(stack):stack;
        if(!rest.m_41619_())c.m_19983_(rest);
        if(c.m_9236_() instanceof ServerLevel level){
            level.m_8767_(ParticleTypes.f_123748_,c.m_20185_(),c.m_20186_()+c.m_20206_()*.7,c.m_20189_(),7,c.m_20205_()*.5,c.m_20206_()*.3,c.m_20205_()*.5,0);
            level.m_6263_(null,c.m_20185_(),c.m_20186_(),c.m_20189_(),bons.spaceprogram.voices.Voices.own(c,SoundEvents.f_11752_),SoundSource.NEUTRAL,.7f,.9f+.2f*(float)c.personality()[4]);
        }
        if(!c.isBusy())c.beginAction(CreatureEntity.HAPPY,32);
        if(c.m_269323_() instanceof Player owner&&owner.m_20280_(c)<256)
            owner.m_5661_(Component.m_237110_("message.bons_space_program.product.left",c.m_5446_(),stack.m_41613_(),stack.m_41786_()),true);
    }
    private static Set<Block> blocks(String[] ids){
        return BLOCKS.computeIfAbsent(String.join(",",ids),k->{
            Set<Block> out=new HashSet<>();
            for(String id:ids){ResourceLocation rl=ResourceLocation.m_135820_(id);if(rl==null||!ForgeRegistries.BLOCKS.containsKey(rl))continue;out.add(ForgeRegistries.BLOCKS.getValue(rl));}
            return out;});
    }
    private static boolean near(CreatureEntity c,Set<Block> blocks,int r){
        if(blocks.isEmpty())return false;
        Level level=c.m_9236_();BlockPos here=c.m_20183_();var rnd=c.m_217043_();
        for(int i=0;i<16;i++){
            BlockPos p=here.m_7918_(rnd.m_188503_(2*r+1)-r,rnd.m_188503_(7)-3,rnd.m_188503_(2*r+1)-r);
            if(level.m_46805_(p)&&blocks.contains(level.m_8055_(p).m_60734_()))return true;
        }
        return false;
    }
    private static boolean on(CreatureEntity c,Set<Block> blocks){
        BlockPos below=c.m_20183_().m_7495_();
        return !blocks.isEmpty()&&c.m_9236_().m_46805_(below)&&blocks.contains(c.m_9236_().m_8055_(below).m_60734_());
    }
    /** Standing beside water: the four sides at its feet or the block under them. */
    private static boolean wetBeside(CreatureEntity c){
        Level level=c.m_9236_();BlockPos f=c.m_20183_();
        for(BlockPos p:new BlockPos[]{f.m_122012_(),f.m_122019_(),f.m_122024_(),f.m_122029_(),f.m_7495_()})
            if(level.m_46805_(p)&&level.m_6425_(p).m_205070_(FluidTags.f_13131_))return true;
        return false;
    }
    private static boolean clearBelow(CreatureEntity c,int n){
        Level level=c.m_9236_();BlockPos p=c.m_20183_();
        for(int i=1;i<=n;i++){BlockPos q=p.m_6625_(i);if(!level.m_46805_(q)||!level.m_46859_(q))return false;}
        return true;
    }
}
