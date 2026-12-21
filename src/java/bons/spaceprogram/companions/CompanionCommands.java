package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A14 d M2 (2.6.18, lane companions; ported from the companion expansion's CompanionCommands): orders by command, for
 *  every player (no operator level: an order reaches only one's own pets, within 32 blocks).
 *  /companion &lt;action&gt; &lt;nearby | the pet's UUID&gt;; the panel (client.CompanionScreen) sends the same commands.
 *  Actions: follow, stay, guard, sethome, home, close, comfortable, loose, usual (spacing as before any order), source,
 *  destination (a Thimblemaw's route ends: look at the container, the item kind in hand), work, ability, status. */
@Mod.EventBusSubscriber(modid=bons.spaceprogram.BonsSpaceProgram.MOD_ID)
public final class CompanionCommands {
    static final String[] ACTIONS={"follow","stay","guard","sethome","home","close","comfortable","loose","usual","source","destination","work","ability","status"};
    private CompanionCommands(){}

    @SubscribeEvent public static void register(RegisterCommandsEvent event){
        var root=Commands.m_82127_("companion");
        for(String action:ACTIONS){
            root.then(Commands.m_82127_(action).then(Commands.m_82129_("target",StringArgumentType.word())
                .executes(ctx->{var player=ctx.getSource().m_81375_();String target=StringArgumentType.getString(ctx,"target");int done=0,matched=0;
                    for(CreatureEntity c:player.m_9236_().m_6443_(CreatureEntity.class,player.m_20191_().m_82400_(32),c->c.m_21830_(player))){
                        if(!target.equals("nearby")&&!target.equals(c.m_20148_().toString()))continue;
                        matched++;
                    if(apply(player,c,action))done++;
                    }
                    if(target.equals("nearby") && done>0)
                    player.m_5661_(Component.m_237110_("bsp8.group",done),false);
                if(done==0 && (matched==0 || !action.equals("home")))player.m_5661_(Component.m_237115_("message.bons_space_program.companion.none"),false);
                    return done;
                })));
        }
        event.getDispatcher().register(root);
    }
    /** One order to one pet; false (and nothing changed) unless its owner gives it within 32 blocks and it can do it. */
    static boolean apply(Player player,CreatureEntity c,String action){
        if(!CompanionPolicy.canCommand(c.m_21805_(),player.m_20148_(),c.m_6084_(),c.m_20280_(player)))return false;
        switch(action){
            case "follow"->c.setMode(CompanionPolicy.FOLLOW);
            case "stay"->c.setMode(CompanionPolicy.STAY);
            case "guard"->c.setMode(CompanionPolicy.GUARD);
            case "sethome"->CompanionHome.assign(c);
            case "home"->{
                String why=CompanionHome.problem(c);
                if(why!=null)player.m_5661_(Component.m_237110_("bsp8.home."+why,c.m_5446_()),false);
                if(!CompanionHome.returnHome(c))return false;
            }
            case "close"->CompanionHome.setSpacing(c,0);
            case "comfortable"->CompanionHome.setSpacing(c,1);
            case "loose"->CompanionHome.setSpacing(c,2);
            case "usual"->CompanionHome.setSpacing(c,CompanionPolicy.AS_TODAY);
            case "ability"->{if(!c.activateSupport(player))return false;}
            case "source"->{if(!CompanionRoutes.assign(c,player,true))return false;}
            case "destination"->{if(!CompanionRoutes.assign(c,player,false))return false;}
            case "work"->{
                if(c.species==Species.THIMBLEMAW){if(!CompanionRoutes.start(c))return false;}
                else if(c.species==Species.LOOMKEEPER){if(!CompanionWork.assign(c,player))return false;}
                else if(!CompanionRoles.assign(c))return false;
            }
            case "status"->{panel(player,c);return true;}
            default->{return false;}
        }
        if(!c.isBusy())c.beginAction(CreatureEntity.INTERACT,20);
        player.m_5661_(Component.m_237110_("message.bons_space_program.companion.accepted",c.m_5446_(),
            Component.m_237115_("message.bons_space_program.companion.action."+action)),true);
        return true;
    }
    /** status: a line of what it is doing, then one clickable line per order. */
    static void panel(Player player,CreatureEntity c){
        int used=0;for(int i=0;i<c.cargo.m_6643_();i++)if(!c.cargo.m_8020_(i).m_41619_())used++;
        player.m_5661_(Component.m_237110_("message.bons_space_program.companion.status",c.m_5446_(),Math.round(c.m_21223_()),Math.round(c.m_21233_()),
            Component.m_237115_("message.bons_space_program.mode."+CompanionPolicy.mode(c.mode())),used,c.cargo.m_6643_()),false);
        String why=CompanionHome.problem(c);
        if(why!=null)player.m_5661_(Component.m_237110_("bsp8.home."+why,c.m_5446_()),false);
        else {
            var h=CompanionHome.here(c);
            player.m_5661_(Component.m_237110_("bsp8.home.ok",(int)Math.floor(h.f_82479_),(int)Math.floor(h.f_82480_),(int)Math.floor(h.f_82481_)),false);
        }
        for(String action:ACTIONS)if(!action.equals("status")){
            String command="/companion "+action+" "+c.m_20148_();
            player.m_5661_(Component.m_237113_("[").m_7220_(Component.m_237115_("message.bons_space_program.companion.action."+action)).m_130946_("]")
                .m_130938_(style->style.m_131142_(new ClickEvent(ClickEvent.Action.RUN_COMMAND,command))),false);
        }
    }
}
