package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A14 d M3 (2.6.18, lane companions; ported from the companion expansion's CompanionWork): a Loomkeeper told to work
 *  sweeps one kind of item (the one in its owner's hand when told) lying within 8 blocks of the spot where it was told,
 *  into its cabinet, while its owner is within 32 blocks; never an item another player owns or threw. Saved in
 *  CompanionData's compound: WorkX/Y/Z, WorkDim, WorkFilter. */
public final class CompanionWork {
    private CompanionWork(){}

    static boolean assign(CreatureEntity c,Player owner){
        if(!c.m_21830_(owner)||c.species!=Species.LOOMKEEPER)return false;
        ItemStack held=owner.m_21120_(InteractionHand.MAIN_HAND);
        if(held.m_41619_())return false;
        CompoundTag t=CompanionData.tag(c);Vec3 p=CompanionNav.spot(c);   // 2.14.0: aboard a ship, a place of the ship
        t.m_128347_("WorkX",p.f_82479_);t.m_128347_("WorkY",p.f_82480_);t.m_128347_("WorkZ",p.f_82481_);
        t.m_128359_("WorkDim",c.m_9236_().m_46472_().m_135782_().toString());
        ItemStack filter=held.m_41777_();filter.m_41764_(1);t.m_128365_("WorkFilter",filter.m_41739_(new CompoundTag()));
        c.setMode(CompanionPolicy.WORK);return true;
    }
    /** Once a second (Companions.second). */
    static void tick(CreatureEntity c){
        if(c.mode()!=CompanionPolicy.WORK||c.species!=Species.LOOMKEEPER||c.isBusy())return;
        CompoundTag t=CompanionData.peek(c);
        if(t==null||!t.m_128441_("WorkX")||!t.m_128441_("WorkDim"))return;
        double x=t.m_128459_("WorkX"),y=t.m_128459_("WorkY"),z=t.m_128459_("WorkZ");
        if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z))return;
        Vec3 origin=CompanionNav.world(c.m_9236_(),new Vec3(x,y,z),t.m_128461_("WorkDim"));
        if(origin==null)return;
        ItemStack filter=ItemStack.m_41712_(t.m_128469_("WorkFilter"));
        if(filter.m_41619_())return;
        if(!(c.m_269323_() instanceof Player owner)||!owner.m_6084_()||c.m_20280_(owner)>1024)return;
        if(c.m_20182_().m_82557_(origin)>144){CompanionNav.moveLoaded(c,origin,.8);return;}
        for(ItemEntity item:c.m_9236_().m_6443_(ItemEntity.class,c.m_20191_().m_82400_(8),i->i.m_6084_()&&!i.m_32063_())){
            if(item.m_20182_().m_82557_(origin)>64||!ItemStack.m_150942_(filter,item.m_32055_())||!c.m_142582_(item))continue;
            CompoundTag tag=new CompoundTag();item.m_7380_(tag);
            if(!CompanionPolicy.canCollect(c.m_21805_(),tag.m_128403_("Owner")?tag.m_128342_("Owner"):null,tag.m_128403_("Thrower")?tag.m_128342_("Thrower"):null))continue;
            if(c.m_20280_(item)>2){CompanionNav.moveLoaded(c,item.m_20182_(),.8);return;}
            ItemStack original=item.m_32055_();ItemStack left=c.cargo.m_19173_(original.m_41777_());
            if(left.m_41613_()==original.m_41613_()){c.m_21573_().m_26573_();return;}   // cabinet full: wait
            if(left.m_41619_())item.m_146870_();else item.m_32045_(left);
            c.beginAction(CreatureEntity.INTERACT,30);return;
        }
        c.m_21573_().m_26573_();
    }
}
