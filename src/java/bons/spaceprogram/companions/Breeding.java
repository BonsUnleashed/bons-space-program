package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Menagerie;
import bons.spaceprogram.thirdkind.Strains;
import bons.spaceprogram.thirdkind.XenoMod;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** A14 b (2.6.18, space sweep 7, lane companions): breeding, switched on where CreatureEntity returned nothing (no
 *  offspring, no food). Two tame adults of one species and one owner, each fed its culture by the owner, nuzzle (vanilla's
 *  BreedGoal, the wolf's), and a calf appears: tame to that owner, following, wearing one parent's pattern (the C6
 *  variant roll, picked as a fox picks its kit's coat) and the colours of the world it was born on (the homeworld morph
 *  when that world is one of its species' homes: the spawn rule's own, WildLife.onSpawn through finalizeSpawn BREEDING),
 *  inheriting a strain as the Thornback, Bellback and Veilwing do (Strains.inherit). Parents rest 5 minutes after (vanilla).
 *  A calf grows up in 20 minutes; its culture speeds that as food speeds any calf. */
public final class Breeding {
    private Breeding(){}

    /** CreatureEntity.configureGoals (patched): priority 0, above following, so two in love walk to each other. Its check
     *  is one field read (in love?) whenever the goal selector looks for a goal to start. */
    public static Goal goal(CreatureEntity c){return new BreedGoal(c,1.0);}
    /** CreatureEntity.isFood (patched): its own culture. */
    public static boolean food(CreatureEntity c,ItemStack stack){
        var culture=XenoMod.CONTENT.get(c.species.culture+"_culture");
        return culture!=null&&!stack.m_41619_()&&stack.m_41720_()==culture.get();
    }
    /** CreatureEntity.canMate (patched, AND'd with vanilla's both-in-love): one species, both tame, one owner, neither ridden. */
    public static boolean canMate(CreatureEntity c,Animal other){
        return other instanceof CreatureEntity o&&o!=c&&o.species==c.species&&c.m_21824_()&&o.m_21824_()&&!c.isWild()&&!o.isWild()
            &&c.m_21805_()!=null&&Objects.equals(c.m_21805_(),o.m_21805_())&&!c.m_20160_()&&!o.m_20160_()&&!c.m_20159_()&&!o.m_20159_();
    }
    /** CreatureEntity.getBreedOffspring (patched). */
    public static AgeableMob offspring(CreatureEntity c,ServerLevel level,AgeableMob mate){
        var type=Menagerie.TYPES.get(c.species);if(type==null)return null;
        CreatureEntity child=type.get().m_20615_(level);if(child==null)return null;
        UUID owner=c.m_21805_();
        if(owner!=null){child.m_21816_(owner);child.m_7105_(true);}
        int pattern=mate instanceof CreatureEntity m&&c.m_217043_().m_188499_()?m.xenoVariant():c.xenoVariant();
        if(pattern>=0)child.setXenoVariant(pattern);
        child.m_6518_(level,level.m_6436_(c.m_20183_()),MobSpawnType.BREEDING,null,null);   // tame already: not wild; the morph of this world
        child.setMode(CompanionPolicy.FOLLOW);
        child.setFuel(6);   // half a culture reserve to start with
        Strains.inherit(c,mate,child);
        return child;
    }
    /** The owner feeds a tame creature its culture (Companions.interact): it refuels and heals as in 2.6.17, an adult that
     *  may breed falls in love, a calf grows a little; it is a meal for its product. Null when there is nothing to do (the
     *  old path then runs, which does nothing either). */
    static InteractionResult feedCulture(CreatureEntity c,Player player,ItemStack held){
        boolean needs=c.fuel()<12||c.m_21223_()<c.m_21233_();
        boolean adult=!c.m_6162_()&&c.m_146764_()==0&&c.m_5957_();
        boolean calf=c.m_6162_();
        if(!needs&&!adult&&!calf&&Products.fed(c))return null;
        if(!player.m_7500_())held.m_41774_(1);
        if(needs){c.setFuel(c.fuel()+3);c.m_5634_(c.species.tier*3);}
        Products.meal(c);
        if(calf)c.m_146740_(AgeableMob.m_216967_(-c.m_146764_()),true);
        if(adult)c.m_27595_(player);   // in love: hearts, and the BreedGoal finds its mate
        if(!c.isBusy())c.beginAction(CreatureEntity.HAPPY,32);
        player.m_5661_(adult?Component.m_237110_("message.bons_space_program.breed.ready",c.m_5446_(),c.fuel())
            :Component.m_237110_("message.bons_space_program.fuel",c.fuel()),true);
        return InteractionResult.CONSUME;
    }
}
