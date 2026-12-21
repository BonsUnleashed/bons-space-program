package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A14 c / Q13 b (2.6.18, space sweep 7, lane companions; the owner's pick b): taming you can count. Each culture fed to a
 *  wild creature fills one heart over its head; it accepts the feeder at the last heart, after at most 3, 5 or 8 feeds by
 *  tier (the old roll's 1 in 3 / 5 / 8), and the old roll's luck still applies to every feed, so at every feed the chance
 *  of a tame animal is at least what it was in 2.6.17 (the average falls from 3 / 5 / 8 feeds to 2.1 / 3.4 / 5.3).
 *  The count is synced (CompanionData.TRUST; the client draws it, client.TrustHearts) and saved as XenoTrust in the
 *  creature's own data (the patch calls {@link #save} / {@link #load}). The voices lane's Jade line reads XenoTrust and
 *  the flag Voices.tamingCount, which CompanionItems sets at common setup (their contract).
 *  A wild animal with hearts filled is never despawned (Respawning Animals in the pack discards wild animals 128 blocks
 *  from every player): the cultures fed to it are not lost. */
@Mod.EventBusSubscriber(modid=bons.spaceprogram.BonsSpaceProgram.MOD_ID)
public final class Trust {
    private Trust(){}

    /** Feeds a wild creature of this species needs at most: 3 / 5 / 8 by tier. */
    public static int needed(Species s){return s.tier==1?3:s.tier==2?5:8;}
    /** Hearts filled so far (both sides: the synced value). */
    public static int feeds(CreatureEntity c){return c.m_20088_().m_135370_(CompanionData.TRUST);}

    /** WildLife.interact (patched), server, one culture fed to a wild creature: one more heart. True when it accepts the
     *  feeder now: the last heart, or the old 1 in {@code odds} roll. */
    public static boolean accepts(CreatureEntity c,Player player,int odds){
        int need=needed(c.species),n=Math.min(need,feeds(c)+1);
        set(c,n);
        boolean lucky=c.m_217043_().m_188503_(Math.max(1,odds))==0;
        return n>=need||lucky;
    }
    /** WildLife.interact (patched), server: a feed that did not complete the count. A heart rises, the feeder reads how far
     *  it has come (in place of 2.6.17's smoke puff). */
    public static void refused(CreatureEntity c,Player player){
        int n=feeds(c),need=needed(c.species);
        if(c.m_9236_() instanceof ServerLevel level){
            level.m_8767_(ParticleTypes.f_123750_,c.m_20185_(),c.m_20186_()+c.m_20206_()+.3,c.m_20189_(),1,.15,.05,.15,0);
            level.m_6263_(null,c.m_20185_(),c.m_20186_(),c.m_20189_(),bons.spaceprogram.voices.Voices.own(c,SoundEvents.f_11912_),SoundSource.NEUTRAL,.5f,1.1f+.1f*n);
        }
        player.m_5661_(Component.m_237110_(n>=need-1?"message.bons_space_program.trust.next":"message.bons_space_program.trust",
            c.m_5446_(),n,need),true);
    }
    /** Server: the count goes when the creature is tame (by any path); Companions.second calls it. */
    static void clear(CreatureEntity c){set(c,0);}
    static void set(CreatureEntity c,int n){c.m_20088_().m_135381_(CompanionData.TRUST,Math.max(0,Math.min(needed(c.species),n)));}
    /** The save key, next to XenoWild and XenoMorph in the creature's own data (the voices lane's Jade line reads it from
     *  addAdditionalSaveData: their contract). */
    public static final String KEY="XenoTrust";
    /** CreatureEntity.addAdditionalSaveData (patched): a wild creature's hearts. */
    public static void save(CreatureEntity c,CompoundTag tag){int n=feeds(c);if(n>0&&c.isWild())tag.m_128405_(KEY,n);}
    /** CreatureEntity.readAdditionalSaveData (patched): back into the synced value (both sides read the same save). */
    public static void load(CreatureEntity c,CompoundTag tag){set(c,tag.m_128441_(KEY)&&c.isWild()?tag.m_128451_(KEY):0);}
    /** A half-trusting wild creature stays (runs last, after any mod that allows the despawn). 2.8.7 (bug sweep B4): so
     *  does a wild one holding items, a Loomkeeper's hoard (what it picked up, a player's death drops too, went with it). */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void despawn(MobSpawnEvent.AllowDespawn e){
        if(e.getEntity() instanceof CreatureEntity c&&c.isWild()&&(feeds(c)>0||!c.cargo.m_7983_()))e.setResult(Event.Result.DENY);
    }
}
