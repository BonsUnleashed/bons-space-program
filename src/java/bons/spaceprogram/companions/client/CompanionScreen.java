package bons.spaceprogram.companions.client;

import bons.spaceprogram.companions.CompanionData;
import bons.spaceprogram.thirdkind.CreatureEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A14 d M2 (2.6.18, lane companions; ported from the companion expansion's CompanionScreen), client: the order panel.
 *  Look at your own pet and press the companions key (unbound until you bind it): follow, stay, guard, set home, go
 *  home, three spacings, a Thimblemaw's route ends, work, its ability; one pet or all your pets within 32 blocks. Each
 *  button sends the /companion command, which the server checks (ownership, distance). */
@Mod.EventBusSubscriber(modid=bons.spaceprogram.BonsSpaceProgram.MOD_ID,value=Dist.CLIENT)
public final class CompanionScreen extends Screen {
    private static final String[] ROWS={"follow","stay","guard","sethome","home","usual","close","comfortable","loose","source","destination","work","ability","status"};
    private final CreatureEntity creature;
    private boolean group;

    CompanionScreen(CreatureEntity creature){super(Component.m_237115_("screen.bons_space_program.companion"));this.creature=creature;}

    @SubscribeEvent public static void keys(InputEvent.Key event){
        var mc=Minecraft.m_91087_();
        if(mc.f_91080_!=null||mc.f_91074_==null||!CompanionKeys.OPEN.m_90859_())return;
        cancel();
        if(mc.f_91077_ instanceof EntityHitResult hit&&hit.m_82443_() instanceof CreatureEntity c&&c.m_21830_(mc.f_91074_))mc.m_91152_(new CompanionScreen(c));
    }
    private static String pending;
    private static net.minecraft.world.item.ItemStack sample;
    private static long timeout;
    private int top;
    private final java.util.Map<String,String> reasons=new java.util.HashMap<>();
    private final java.util.Map<String,Button> controls=new java.util.LinkedHashMap<>();

    private static void cancel(){
        pending=null;
        sample=null;
    }
    @SubscribeEvent public static void leave(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e){cancel();}

    // Defer the ordinary, permission-checked server ray cast until Use on the intended face.
    @SubscribeEvent public static void aim(InputEvent.InteractionKeyMappingTriggered e){
        if(pending==null || e.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND || !e.isUseItem())return;
        Minecraft mc=Minecraft.m_91087_();
        if(mc.f_91074_==null || System.nanoTime()>timeout){cancel();return;}
        e.setCanceled(true);
        var p=mc.f_91074_;
        if(p.m_6144_() || !net.minecraft.world.item.ItemStack.m_150942_(sample,p.m_21205_())){
            cancel();
            p.m_5661_(Component.m_237115_("bsp8.route.cancel"),true);
            return;
        }
        if(!(mc.f_91077_ instanceof net.minecraft.world.phys.BlockHitResult hit)
            ||hit.m_6662_()!=net.minecraft.world.phys.HitResult.Type.BLOCK){
            p.m_5661_(Component.m_237115_("bsp8.route.aim"),true);
            return;
        }
        var link=mc.m_91403_();
        if(link!=null)link.m_246623_(pending);
        cancel();
    }
    private static String reason(CreatureEntity pet,String action,net.minecraft.world.entity.player.Player owner){
        if(pet.species==null || !pet.m_6084_() || pet.m_20280_(owner)>1024)return "range";
        if(action.equals("source")||action.equals("destination")){
            if(pet.species!=bons.spaceprogram.thirdkind.Species.THIMBLEMAW)return "courier";
            if(owner.m_21205_().m_41619_())return "sample";
        }
        if(action.equals("work"))return switch(pet.species){
            case THIMBLEMAW,LOOMKEEPER,VEILKIT,MARROW_LANTERN,BASTION_MAW,CRADLEBACK,SILT_PILGRIM->null;
            default->"job";
        };
        if(!action.equals("ability"))return null;
        switch(pet.species.role){
            case HEALER->{if(owner.m_21223_()>=owner.m_21233_())return "healthy";}
            case BREATHER,BUFFER->{}
            default->{return "skill";}
        }
        if(pet.m_20280_(owner)>36)return "close";
        if(pet.fuel()<=0)return "fuel";
        return pet.supportResting()?"rest":null;
    }
    private void update(){
        var owner=Minecraft.m_91087_().f_91074_;
        if(owner==null)return;
        var pets=group?owner.m_9236_().m_6443_(CreatureEntity.class,owner.m_20191_().m_82400_(32),c->c.m_21830_(owner)):java.util.List.of(creature);
        controls.forEach((action,button)->{
            String issue="range";
            for(var c:pets){issue=reason(c,action,owner);if(issue==null)break;}
            if(reasons.containsKey(action)&&java.util.Objects.equals(issue,reasons.get(action)))return;
            reasons.put(action,issue);
            button.f_93623_=issue==null;
            button.m_257544_(issue==null?null:net.minecraft.client.gui.components.Tooltip.m_257550_(Component.m_237115_("bsp8.need."+issue)));
        });
    }
    @Override public void m_86600_(){ if(Minecraft.m_91087_().f_91074_==null||!creature.m_6084_())m_7379_();else update(); }
    @Override protected void m_7856_(){
        controls.clear();
        reasons.clear();
        int step=Math.max(15,Math.min(24,(f_96544_-24)/9)),h=Math.min(20,step-2);
        int width=Math.min(308,f_96543_-10),x=(f_96543_-width)/2;
        top=Math.max(1,(f_96544_-(9*step+18))/2);
        int y=top+17;
        for(int i=0;i<ROWS.length;i++){
            final String action=ROWS[i];
            Button button=Button.m_253074_(Component.m_237115_("message.bons_space_program.companion.action."+action),b->send(action))
                .m_252987_(x+(i%2)*(width/2+2),y+(i/2)*step,width/2-2,h).m_253136_();
            controls.put(action,button);
            m_142416_(button);
        }
        int below=y+7*step;
        m_142416_(Button.m_253074_(Component.m_237115_(group?"screen.bons_space_program.companion.all":"screen.bons_space_program.companion.one"),b->{group=!group;
            b.m_93666_(Component.m_237115_(group?"screen.bons_space_program.companion.all":"screen.bons_space_program.companion.one"));update();}).m_252987_(x,below,width,h).m_253136_());
        m_142416_(Button.m_253074_(Component.m_237115_("gui.done"),b->m_7379_()).m_252987_(x,below+step,width,h).m_253136_());
        update();
    }
    private void send(String action){
        var mc=Minecraft.m_91087_();
        var connection=mc.m_91403_();
        if(connection==null||mc.f_91074_==null)return;
        String cmd="companion "+action+" "+(group?"nearby":creature.m_20148_().toString());
        cancel();
        if(action.equals("source")||action.equals("destination")){
            sample=mc.f_91074_.m_21205_().m_41777_();
            pending=cmd;
            timeout=System.nanoTime()+30000000000L;
            m_7379_();
            mc.f_91074_.m_5661_(Component.m_237110_("bsp8.route."+action,sample.m_41786_()),false);
        }else{
            connection.m_246623_(cmd);
            if(action.equals("status")||action.equals("home"))m_7379_();
        }
    }
    @Override public void m_88315_(GuiGraphics graphics,int mouseX,int mouseY,float delta){
        m_280273_(graphics);
        var line=Component.m_237110_("screen.bons_space_program.companion.line",creature.m_5446_(),Math.round(creature.m_21223_()),
            Component.m_237115_("screen.bons_space_program.companion.cargo."+CompanionData.cargoStage(creature)));
        graphics.m_280653_(f_96547_,Component.m_237113_(f_96547_.m_92834_(line.getString(),f_96543_-8)),f_96543_/2,top+3,0xffffff);
        super.m_88315_(graphics,mouseX,mouseY,delta);
    }
    @Override public boolean m_7043_(){return false;}
}
