package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.XenoMod;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A14 (2.6.18, space sweep 7, lane companions): the four calls CreatureEntity makes into this lane (the patch in
 *  build/lanes/companions/work/patches). Everything else lives in this package.
 *  <ul>
 *  <li>{@link #interact}: second line of mobInteract, after WildLife.interact: plant feed (A14 a) and the owner's culture
 *      (A14 b) for tame creatures.</li>
 *  <li>{@link #second}: CreatureEntity's existing once-a-second check: the trust count tidied, cargo shown, products,
 *      the expansion's routines, jobs and roles.</li>
 *  <li>{@link #react}: beginAction: the expansion's reaction voices (m5).</li>
 *  <li>{@link #dismount}: getDismountLocationForPassenger: safe ground for a rider (m8).</li>
 *  </ul> */
public final class Companions {
    private Companions(){}

    public static InteractionResult interact(CreatureEntity c,Player player,InteractionHand hand){
        if(!c.m_21824_()||c.isWild())return null;
        ItemStack held=player.m_21120_(hand);
        if(held.m_41619_())return null;
        boolean client=c.m_9236_().m_5776_();
        if(held.m_204117_(Products.PLANT_FEED)){
            if(client)return InteractionResult.SUCCESS;
            return Products.feed(c,player,held)?InteractionResult.CONSUME:null;
        }
        var culture=XenoMod.CONTENT.get(c.species.culture+"_culture");
        if(culture!=null&&held.m_41720_()==culture.get()&&c.m_21830_(player)){
            if(client)return InteractionResult.SUCCESS;
            return Breeding.feedCulture(c,player,held);
        }
        return null;
    }

    /** Once a second, server, every live creature (the check 2.6.17 already runs: reactions, courier, scout, guard). */
    public static void second(CreatureEntity c,LivingEntity owner){
        if(c.species.slots>0)CompanionData.syncCargo(c);
        if(!c.m_21824_()||c.isWild()||c.m_21525_()||c.m_19880_().contains("bons_vat_display"))return;
        if(Trust.feeds(c)>0)Trust.clear(c);
        if(c.species==bons.spaceprogram.thirdkind.Species.THIMBLEMAW && c.cargo.m_7983_()){
            var route=CompanionData.peek(c);
            if(route!=null)route.m_128473_("Shipment");
        }
        Products.tick(c);
        CompanionRoutines.tick(c);
        CompanionWork.tick(c);
        CompanionRoutes.tick(c);
        CompanionRoles.tick(c);
    }

    private static final Map<CreatureEntity,Integer> VOICE=new WeakHashMap<>();
    /** m5: greeting, happiness and fright are voiced, quietly, by family, at most every 10 s (the candidate's sounds). */
    public static void react(CreatureEntity c,int action){
        if(action!=CreatureEntity.GREET&&action!=CreatureEntity.HAPPY&&action!=CreatureEntity.STARTLE)return;
        Integer until=VOICE.get(c);
        if(until!=null&&c.f_19797_<until)return;
        VOICE.put(c,c.f_19797_+200);
        SoundEvent sound=action==CreatureEntity.STARTLE?SoundEvents.f_11949_:switch(c.species.culture){
            case "pelagic"->SoundEvents.f_144065_;case "aetheric"->SoundEvents.f_144243_;default->SoundEvents.f_11944_;};
        c.m_5496_(bons.spaceprogram.voices.Voices.own(c,sound),.18f,(float)(.7+c.personality()[4]*.45+(c.m_217043_().m_188500_()-.5)*.1));
    }

    /** m8: the first safe floor within 4 blocks of the mount; null = vanilla's place (on top), with a word to the rider. */
    public static Vec3 dismount(CreatureEntity mount,LivingEntity rider){
        Vec3 safe=CompanionSafety.dismount(mount,rider);
        if(safe==null&&rider instanceof Player p&&!mount.m_9236_().m_5776_())
            p.m_5661_(Component.m_237115_("message.bons_space_program.companion.no_landing"),true);
        return safe;
    }
}
