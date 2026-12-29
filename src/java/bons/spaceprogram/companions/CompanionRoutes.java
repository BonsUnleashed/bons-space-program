package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;

/** A14 d M3 (2.6.18, lane companions; ported from the companion expansion's CompanionRoutes): a Thimblemaw runs one
 *  stack at a time between two containers its owner chose while standing at them (looking at the face, the item kind in
 *  hand), while the owner is within 32 blocks. Every trip rechecks the owner's right to use the container (Forge's
 *  right-click event, so a claim mod may refuse), never loads a chunk and keeps every item it cannot place. Saved in
 *  CompanionData's compound: RouteSource / RouteTarget (block positions), their faces, RouteDim, RouteFilter. */
public final class CompanionRoutes {
    private CompanionRoutes(){}

    static boolean assign(CreatureEntity c,Player p,boolean from){
        if(c.species!=Species.THIMBLEMAW||!c.m_21830_(p))return false;
        var hit=p.m_19907_(5,1,false);
        if(!(hit instanceof BlockHitResult block) || block.m_6662_()!=net.minecraft.world.phys.HitResult.Type.BLOCK)return false;
        BlockPos pos=block.m_82425_();
        if(!allowed(c,p,pos,block.m_82434_())||p.m_21120_(InteractionHand.MAIN_HAND).m_41619_())return false;
        CompoundTag t=CompanionData.tag(c);
        String dim=c.m_9236_().m_46472_().m_135782_().toString();
        if(!dim.equals(t.m_128461_("RouteDim"))){t.m_128473_("RouteSource");t.m_128473_("RouteTarget");t.m_128359_("RouteDim",dim);}
        if(from){
            t.m_128365_("RouteSource",NbtUtils.m_129224_(pos));t.m_128359_("RouteSourceFace",block.m_82434_().name());
            ItemStack filter=p.m_21120_(InteractionHand.MAIN_HAND).m_41777_();filter.m_41764_(1);t.m_128365_("RouteFilter",filter.m_41739_(new CompoundTag()));
        }else{t.m_128365_("RouteTarget",NbtUtils.m_129224_(pos));t.m_128359_("RouteTargetFace",block.m_82434_().name());}
        return true;
    }
    static boolean start(CreatureEntity c){
        CompoundTag t=CompanionData.peek(c);if(t==null)return false;
        BlockPos source=pos(t,"RouteSource"),target=pos(t,"RouteTarget");
        if(source==null||target==null||source.equals(target)||filter(t).m_41619_())return false;
        // as they lie in the world now: a chest in a ship's hold is kept as a place of the ship, millions of blocks from the pad's
        Vec3 a=world(c,t,source),b=world(c,t,target);
        if(a==null||b==null||a.m_82557_(b)>1024)return false;
        c.setMode(CompanionPolicy.WORK);return true;
    }
    /** Where the courier has to stand for {@code pos}, in the world as it is now; null in another world. */
    private static Vec3 world(CreatureEntity c,CompoundTag t,BlockPos pos){return CompanionNav.world(c.m_9236_(),new Vec3(pos.m_123341_()+.5,pos.m_123342_(),pos.m_123343_()+.5),t.m_128461_("RouteDim"));}
    private static BlockPos pos(CompoundTag t,String key){return t.m_128441_(key)?NbtUtils.m_129239_(t.m_128469_(key)):null;}
    private static Direction face(CompoundTag t,String key){try{return Direction.valueOf(t.m_128461_(key));}catch(IllegalArgumentException e){return Direction.UP;}}
    private static ItemStack filter(CompoundTag t){ItemStack f=ItemStack.m_41712_(t.m_128469_("RouteFilter"));if(!f.m_41619_())f.m_41764_(1);return f;}
    /** The owner may use this container now: same world, loaded, may interact and use the face, not locked, and no mod
     *  cancels or denies the right-click there. Never loads the chunk. */
    static boolean allowed(CreatureEntity c,Player p,BlockPos pos,Direction face){
        return usable(c,p,pos,face)&&claimed(p,pos,face);
    }
    /** Vanilla's checks of {@link #allowed}: same world, loaded, may interact and use the face, not locked. Posts no
     *  event; never loads the chunk. */
    private static boolean usable(CreatureEntity c,Player p,BlockPos pos,Direction face){
        var level=c.m_9236_();
        if(p.m_9236_()!=level||!p.m_6084_()||!level.m_46805_(pos)||!level.m_7966_(p,pos)||!p.m_36204_(pos,face,ItemStack.f_41583_))return false;
        if(!(level.m_7702_(pos) instanceof BaseContainerBlockEntity box))return false;
        return box.m_7525_(p);
    }
    /** Forge's right-click event at the container's face, so a claim mod may refuse: true = nobody cancelled or denied. */
    private static boolean claimed(Player p,BlockPos pos,Direction face){
        var hit=new BlockHitResult(new Vec3(pos.m_123341_()+.5,pos.m_123342_()+.5,pos.m_123343_()+.5),face,pos,false);
        var event=new PlayerInteractEvent.RightClickBlock(p,InteractionHand.MAIN_HAND,pos,hit);
        MinecraftForge.EVENT_BUS.post(event);
        return !event.isCanceled()&&event.getUseBlock()!=Event.Result.DENY;
    }
    /** 2.8.7 (bug sweep B1): the last claim verdict per working courier, [0] source and [1] target (true = refused). */
    private static final java.util.Map<CreatureEntity,boolean[]> REFUSED=new java.util.WeakHashMap<>();
    /** Once a second (Companions.second). */
    static void tick(CreatureEntity c){
        if(c.mode()!=CompanionPolicy.WORK||c.species!=Species.THIMBLEMAW||c.isBusy())return;
        CompoundTag t=CompanionData.peek(c);if(t==null)return;
        BlockPos source=pos(t,"RouteSource"),target=pos(t,"RouteTarget");
        if(source==null||target==null||world(c,t,source)==null||world(c,t,target)==null)return;
        if(!(c.m_269323_() instanceof Player owner)||c.m_20280_(owner)>1024)return;
        boolean empty=c.cargo.m_7983_();
        BlockPos pos=empty?source:target;
        Direction face=face(t,empty?"RouteSourceFace":"RouteTargetFace");
        if(!usable(c,owner,pos,face)){c.m_21573_().m_26573_();return;}
        // 2.8.7 (bug sweep B1): every trip used to post the claim check's right-click event for the owner with whatever
        // the owner held, once a second, and other mods took it for a real click (a Supplementaries wrench in the
        // owner's hand turned the route's chest and wore out; a block-carrying mod would lift the chest while the
        // owner sneaks). The event now goes out only while the owner's hands are empty and the owner is not sneaking;
        // otherwise the courier keeps the last verdict (the assignment's own check passed).
        boolean[] refused=REFUSED.computeIfAbsent(c,k->new boolean[2]);
        int end=empty?0:1;
        if(owner.m_21205_().m_41619_()&&owner.m_21206_().m_41619_()&&!owner.m_6144_())refused[end]=!claimed(owner,pos,face);
        if(refused[end]){c.m_21573_().m_26573_();return;}
        // 2.14.0: a container aboard a ship is in its shipyard, the courier in the world: they never met and nothing was moved
        Vec3 at=world(c,t,pos);
        if(c.m_20182_().m_82557_(at)>6){CompanionNav.moveLoaded(c,at,.8);return;}
        var block=c.m_9236_().m_7702_(pos);
        if(block==null)return;
        var handler=((ICapabilityProvider)block).getCapability(ForgeCapabilities.ITEM_HANDLER,face).orElse(null);
        if(handler==null)return;
        boolean moved=empty?CompanionInventory.collect(handler,c.cargo,filter(t)):CompanionInventory.deposit(handler,c.cargo);
        if(moved) t.m_128379_("Shipment",!c.cargo.m_7983_());
        if(moved)c.beginAction(CreatureEntity.INTERACT,24);
    }
}
