package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;

/** A14 d M3 (2.6.18, lane companions; ported from the companion expansion's CompanionRoles): jobs a pet does only when
 *  told to work (the panel, /companion work), every 2 s, within 32 blocks of its owner, seeing only what is near:
 *  a Veilkit scouts 5 blocks ahead and calls out monsters; a Marrow Lantern heals the most hurt of its owner's pets within
 *  8 blocks (one culture each, every 12 s); a Bastion Maw keeps between its owner and the nearest monster and strikes it;
 *  Cradlebacks and Silt Pilgrims walk as a caravan behind the first of them and wait for stragglers. */
public final class CompanionRoles {
    private CompanionRoles(){}
    private static final Map<CreatureEntity,Integer> HEAL=new WeakHashMap<>();   // the Lantern's next peer heal (tick)

    static boolean threat(CreatureEntity c,net.minecraft.world.entity.LivingEntity other){
        return other instanceof net.minecraft.world.entity.monster.Enemy && c.validEnemy(other) && c.m_142582_(other);
    }
    static boolean assign(CreatureEntity c){
        switch(c.species){
            case VEILKIT,MARROW_LANTERN,BASTION_MAW,CRADLEBACK,SILT_PILGRIM->{// These jobs follow the owner and need no stationary anchor. Preserve even a home on another planet.
                // 2.8.7 (bug sweep B5): and give none either (it set Home where the pet stood when it had none; nothing in
                // WORK reads it, the status line then showed a home the player never set)
                c.setMode(CompanionPolicy.WORK);return true;}
            default->{return false;}
        }
    }
    /** Once a second (Companions.second); acts every other second. */
    static void tick(CreatureEntity c){
        if(c.mode()!=CompanionPolicy.WORK||(c.f_19797_+c.m_19879_())%40!=0||c.isBusy()||c.m_20159_()||c.m_20160_())return;
        if(!(c.m_269323_() instanceof Player owner)||!owner.m_6084_()||c.m_20280_(owner)>1024)return;
        switch(c.species){
            case VEILKIT->{
                var threats=c.m_9236_().m_6443_(net.minecraft.world.entity.LivingEntity.class,c.m_20191_().m_82400_(12),e->threat(c,e));
                if(!threats.isEmpty()){
                    c.m_21563_().m_24960_(threats.get(0),30,30);
                    if((c.f_19797_+c.m_19879_())%160==0){c.beginAction(CreatureEntity.SPECIAL,30);owner.m_5661_(Component.m_237115_("message.bons_space_program.companion.scout"),true);}
                }else{var look=owner.m_20154_();CompanionNav.moveLoaded(c,owner.m_20185_()+look.f_82479_*5,owner.m_20186_(),owner.m_20189_()+look.f_82481_*5,.8);}
            }
            case MARROW_LANTERN->{
                CreatureEntity hurt=null;double fraction=1;
                for(CreatureEntity peer:c.m_9236_().m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(8),e->e!=c&&e.m_6084_()&&Objects.equals(c.m_21805_(),e.m_21805_())&&c.m_142582_(e))){
                    double f=peer.m_21223_()/peer.m_21233_();if(f<fraction){hurt=peer;fraction=f;}
                }
                Integer next=HEAL.get(c);
                if(hurt!=null&&c.fuel()>0&&(next==null||c.f_19797_>=next)){
                    hurt.m_5634_(4);c.setFuel(c.fuel()-1);HEAL.put(c,c.f_19797_+240);c.beginAction(CreatureEntity.SPECIAL,32);
                }else if(c.m_20280_(owner)>16)CompanionNav.moveLoaded(c,owner.m_20185_(),owner.m_20186_()+1.7,owner.m_20189_(),.8);
            }
            case BASTION_MAW->{
                var threats=c.m_9236_().m_6443_(Monster.class,c.m_20191_().m_82400_(12),e->c.validEnemy(e)&&c.m_142582_(e));
                if(!threats.isEmpty()){
                    var threat=threats.get(0);var toward=threat.m_20182_().m_82546_(owner.m_20182_()).m_82541_();
                    c.m_21563_().m_24960_(threat,40,40);
                    CompanionNav.moveLoaded(c,owner.m_20185_()+toward.f_82479_*3,owner.m_20186_(),owner.m_20189_()+toward.f_82481_*3,.8);
                    if(c.m_20280_(threat)<9)c.startAttack(threat);
                }else if(c.m_20280_(owner)>25)CompanionNav.moveLoaded(c,owner.m_20185_(),owner.m_20186_(),owner.m_20189_(),.8);
            }
            case CRADLEBACK,SILT_PILGRIM->{
                var peers=c.m_9236_().m_6443_(CreatureEntity.class,c.m_20191_().m_82400_(24),e->e!=c&&e.mode()==CompanionPolicy.WORK
                    &&(e.species==Species.CRADLEBACK||e.species==Species.SILT_PILGRIM)&&Objects.equals(c.m_21805_(),e.m_21805_()));
                peers.sort(Comparator.comparingInt(CreatureEntity::m_19879_));   // stable order: not all aim at one point
                CreatureEntity leader=null;for(var peer:peers)if(peer.m_19879_()<c.m_19879_())leader=peer;
                if(leader!=null){if(c.m_20280_(leader)>16)CompanionNav.moveLoaded(c,leader.m_20185_(),leader.m_20186_(),leader.m_20189_(),.8);else c.m_21573_().m_26573_();}
                else{
                    boolean straggler=peers.stream().anyMatch(e->c.m_20280_(e)>144&&e.m_20184_().m_82556_()<.002);
                    if(straggler)c.m_21573_().m_26573_();else if(c.m_20280_(owner)>25)CompanionNav.moveLoaded(c,owner.m_20185_(),owner.m_20186_(),owner.m_20189_(),.8);
                }
            }
            default->{}
        }
    }
}
