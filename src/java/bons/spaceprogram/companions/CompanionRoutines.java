package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import java.util.Objects;
import net.minecraft.world.entity.monster.Monster;

/** A14 d M1 (2.6.18, lane companions; ported from the companion expansion's CompanionRoutines): small social moments
 *  between pets, every 5 s, staggered by entity id, one in four checks: a Ravel Hound greets a pack-mate, the small ones
 *  play, a Loomkeeper with a hoard rummages in it, a Jovian Bell answers a thunderstorm; a wary individual (its
 *  personality) startles at a monster in sight instead. Never in STAY, HOME or WORK; never a cost, a hunger or a penalty. */
public final class CompanionRoutines {
    private CompanionRoutines(){}

    /** Once a second (Companions.second); acts every fifth second. */
    static void tick(CreatureEntity c){
        if((c.f_19797_+c.m_19879_())%100!=0||c.isBusy()||c.m_5448_()!=null||c.m_20159_()||c.m_20160_())return;
        int mode=c.mode();
        if(mode==CreatureEntity.STAY||mode==CompanionPolicy.HOME||mode==CompanionPolicy.WORK)return;
        var peers=c.m_9236_().m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(6),
            o->o!=c&&o.m_6084_()&&o.isWild()==c.isWild()&&Objects.equals(o.m_21805_(),c.m_21805_())&&c.m_142582_(o));
        if(c.personality()[1]>.55&&!c.m_9236_().m_6443_(Monster.class,c.m_20191_().m_82400_(6),m->m.m_6084_()&&c.m_142582_(m)).isEmpty()){
            if(!c.species.fighter())c.beginAction(CreatureEntity.STARTLE,20);
            return;
        }
        if(c.m_217043_().m_188503_(4)!=0)return;
        switch(c.species){
            case LOOMKEEPER->{if(!c.cargo.m_7983_())c.beginAction(CreatureEntity.INTERACT,40);}
            case RAVEL_HOUND->{if(!peers.isEmpty()){c.m_21563_().m_24960_(peers.get(0),20,20);c.beginAction(CreatureEntity.GREET,40);}}
            case VEILKIT,THIMBLEMAW,BRINE_BUTTON,CENSERLING->{if(!peers.isEmpty()){c.m_21563_().m_24960_(peers.get(0),20,20);c.beginAction(CreatureEntity.HAPPY,32);}}
            case JOVIAN_BELL->{if(c.m_9236_().m_46470_())c.beginAction(CreatureEntity.SPECIAL,50);}
            default->{if(!peers.isEmpty()&&c.personality()[2]>.7)c.m_21563_().m_24960_(peers.get(0),15,15);}
        }
    }
}
