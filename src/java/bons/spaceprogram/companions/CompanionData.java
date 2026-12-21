package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A14 (2.6.18, space sweep 7, lane companions): what this lane keeps for a creature of the menagerie.
 *  <ul>
 *  <li>Saved: one compound, {@link #KEY}, in the entity's Forge persistent data (written as ForgeData in the save), so
 *      CreatureEntity's own save and load need no hook for it and an older jar simply carries the compound along (the
 *      trust count alone is saved in the creature's own data, XenoTrust, for the voices lane's Jade line).</li>
 *  <li>Synced: what the client draws: {@link #TRUST} (the hearts over a wild animal), {@link #LOAD} (how full a carrier
 *      is) and {@link #SHOW} (the three stacks it wears on its back, A14 d m7). They are CreatureEntity's own accessors
 *      (COMPANION_TRUST, COMPANION_LOAD, COMPANION_SHOW_0..2, numbered in its static data with its other ids and given
 *      their defaults in its defineSynchedData: the companions patch); these names only point at them. Until build S
 *      this class numbered them itself, which made vanilla log "defineId called for: CreatureEntity from CompanionData"
 *      five times at boot. Synced data is never saved: an entity saved by any older build loads unchanged (NBT only).</li>
 *  </ul> */
@Mod.EventBusSubscriber(modid=bons.spaceprogram.BonsSpaceProgram.MOD_ID)
public final class CompanionData {
    /** Hearts filled on a wild creature (Q13 b): 0 .. Trust.needed(species). */
    public static final EntityDataAccessor<Integer> TRUST=CreatureEntity.COMPANION_TRUST;
    /** The cargo stage a carrier shows: CompanionPolicy.cargoStage (0 none, 1 partly, 2 full). */
    public static final EntityDataAccessor<Integer> LOAD=CreatureEntity.COMPANION_LOAD;
    /** What a carrier shows on its back: one of each of its first three cargo stacks (client.CargoLayer draws them). */
    @SuppressWarnings("unchecked")
    public static final EntityDataAccessor<ItemStack>[] SHOW=new EntityDataAccessor[]{
        CreatureEntity.COMPANION_SHOW_0,CreatureEntity.COMPANION_SHOW_1,CreatureEntity.COMPANION_SHOW_2};
    /** The saved compound in the persistent data. Keys: Fed, Next, Done (products); HomeX/Y/Z, HomeDim, Spacing (orders);
     *  Work*, Route* (jobs). (The trust count is the creature's own XenoTrust: Trust.save / load.) */
    public static final String KEY="BspCompanion";
    private CompanionData(){}
    /** Server: what a carrier wears is shown as soon as it is in its world (the trust count is loaded with its own data). */
    @SubscribeEvent public static void joined(EntityJoinLevelEvent e){
        if(e.getLevel().m_5776_()||!(e.getEntity() instanceof CreatureEntity c)||c.species.slots<=0)return;
        syncCargo(c);
    }
    /** The saved compound, created on first use. */
    public static CompoundTag tag(CreatureEntity c){
        CompoundTag root=c.getPersistentData();
        if(!root.m_128425_(KEY,10))root.m_128365_(KEY,new CompoundTag());
        return root.m_128469_(KEY);
    }
    /** The saved compound, or null while this creature has none (most wild ones). */
    public static CompoundTag peek(CreatureEntity c){
        CompoundTag root=c.getPersistentData();
        return root.m_128425_(KEY,10)?root.m_128469_(KEY):null;
    }
    public static int cargoStage(CreatureEntity c){return c.m_20088_().m_135370_(LOAD);}
    /** The (up to) three stacks a carrier shows, empty ones included (both sides). */
    public static ItemStack[] shown(CreatureEntity c){
        ItemStack[] out=new ItemStack[SHOW.length];
        for(int i=0;i<SHOW.length;i++)out[i]=c.m_20088_().m_135370_(SHOW[i]);
        return out;
    }
    /** Server, once a second: how full the cargo is and what lies on top (m7: the carrier wears its load). A value is
     *  set only when it changed (an ItemStack has no equals: SynchedEntityData would resend it every second). */
    static void syncCargo(CreatureEntity c){
        int used=0,size=c.cargo.m_6643_(),shown=0;
        ItemStack[] top=new ItemStack[SHOW.length];
        for(int i=0;i<size;i++){
            ItemStack s=c.cargo.m_8020_(i);
            if(s.m_41619_())continue;
            used++;
            if(shown<top.length){ItemStack one=s.m_41777_();one.m_41764_(1);top[shown++]=one;}
        }
        var data=c.m_20088_();
        data.m_135381_(LOAD,CompanionPolicy.cargoStage(used,size));
        for(int i=0;i<SHOW.length;i++){
            ItemStack want=i<shown?top[i]:ItemStack.f_41583_;
            if(!ItemStack.m_41728_(data.m_135370_(SHOW[i]),want))data.m_135381_(SHOW[i],want);
        }
    }
}
