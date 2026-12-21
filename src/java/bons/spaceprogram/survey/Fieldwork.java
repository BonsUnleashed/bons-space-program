package bons.spaceprogram.survey;

import bons.spaceprogram.BonsSpaceProgram;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.ArrayList;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid=BonsSpaceProgram.MOD_ID)
public final class Fieldwork {
    private static final String NS=BonsSpaceProgram.MOD_ID;
    private static final String DIVE="survey/dive", DISC="survey/disc", HOME="coming_home";
    private static final WeakHashMap<ServerPlayer,Integer> listening=new WeakHashMap<>();
    private static final DeferredRegister<Item> items=DeferredRegister.create(ForgeRegistries.ITEMS,NS);
    private static final DeferredRegister<SoundEvent> sounds=DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,NS);
    private static final DeferredRegister<PaintingVariant> paintings=DeferredRegister.create(ForgeRegistries.PAINTING_VARIANTS,NS);
    private static final ResourceLocation VENT=new ResourceLocation(NS,"smoker_vent");
    private static final ResourceLocation DARK=new ResourceLocation(NS,"dark_earth");

    public static void register(IEventBus mod){
        var music=sounds.register("music_disc.last_dive",()->SoundEvent.m_262824_(new ResourceLocation(NS,"music_disc.last_dive")));
        items.register("last_dive",()->new RecordItem(9,music,new Item.Properties().m_41487_(1),32*20));
        paintings.register("disc_panorama",()->new PaintingVariant(64,32));
        sounds.register(mod);
        items.register(mod);
        paintings.register(mod);
    }
    private static Advancement entry(ServerPlayer p,String path){
        return p.m_9236_().m_7654_().m_129889_().m_136041_(new ResourceLocation(NS,path));
    }
    public static boolean done(ServerPlayer p,String path){
        var a=entry(p,path);
        return a!=null && p.m_8960_().m_135996_(a).m_8193_();
    }
    private static boolean has(ServerPlayer p,String path,String key){
        var a=entry(p,path);
        if(a!=null)for(String name:p.m_8960_().m_135996_(a).m_8220_())if(key.equals(name))return true;
        return false;
    }
    private static void give(ServerPlayer p,String path,String criterion){
        var a=entry(p,path);
        if(a!=null && !done(p,path) && p.m_8960_().m_135988_(a,criterion) && (path.equals(DIVE)||path.equals(DISC)))
            p.m_5661_(Component.m_237115_("bsp8.note."+criterion),false);
    }
    @SubscribeEvent public static void travel(PlayerEvent.PlayerChangedDimensionEvent e){
        if(e.getEntity() instanceof ServerPlayer p){
            listening.remove(p);
            transition(p,e.getFrom().m_135782_(),e.getTo().m_135782_());
        }
    }

    /** Keep every old criterion name. A return recorded before the first visit is stale on an incomplete award. */
    public static void transition(ServerPlayer p,ResourceLocation from,ResourceLocation to){
        var a=entry(p,HOME);
        if(a==null || done(p,HOME))return;
        boolean landed=false;
        var stale=new ArrayList<String>();
        for(String name:p.m_8960_().m_135996_(a).m_8220_()){
            if(name.startsWith("landed_"))landed=true;
            if(name.startsWith("home_from_"))stale.add(name);
        }
        if(!landed)for(String name:stale)p.m_8960_().m_135998_(a,name);
        if(to.equals(Level.f_46428_.m_135782_())){
            if(landed && (from.m_135827_().equals("cosmos")||from.equals(DARK)))
                creditKnown(p,a,"home_from_"+from.m_135815_());
        }else if(to.m_135827_().equals("cosmos")||to.equals(DARK)){
            creditKnown(p,a,"landed_"+to.m_135815_());
        }
    }
    private static void creditKnown(ServerPlayer p,Advancement a,String id){
        if(p.m_8960_().m_135996_(a).m_8214_(id)!=null)p.m_8960_().m_135988_(a,id);
    }

    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.f_19797_%20!=0 || p.m_5833_())return;
        var level=p.m_9236_();
        var key=level.m_46472_().m_135782_();
        if(key.equals(DARK))observe(p);
        if(key.toString().equals("cosmos:europa_lands"))listen(p);
    }
    private static void observe(ServerPlayer p){
        if(done(p,DISC) || !p.m_6117_() || !p.m_21211_().m_150930_(net.minecraft.world.item.Items.f_151059_))return;
        var level=p.m_9236_();
        var here=level.m_204166_(p.m_20183_()).m_203543_();
        if(here.isEmpty())return;
        String biome=here.get().m_135782_().m_135815_();
        var look=p.m_20154_();
        if(biome.equals("dark_earth_mirror_fens") && look.f_82481_>.55 && look.f_82480_<-.08)
            give(p,DISC,"reflection");
        if(biome.equals("dark_earth_shardback") && look.f_82481_<-.75)
            give(p,DISC,"watcher");
        // An alternate bearing if a ring is gone or the camp has been dismantled.
        if(biome.equals("dark_earth_lantern_wood") && look.f_82479_>.8)
            give(p,DISC,"wood");
    }

    private static void listen(ServerPlayer p){
        if(done(p,DIVE)||has(p,DIVE,"signal"))return;
        var level=p.m_9236_();
        var origin=p.m_20183_();
        boolean close=false;
        if(p.m_20069_() && has(p,DIVE,"lab")){
            for(var at:BlockPos.m_121940_(origin.m_7918_(-3,-4,-3),origin.m_7918_(3,2,3))){
                if(!level.m_46805_(at))continue;
                if(VENT.equals(ForgeRegistries.BLOCKS.getKey(level.m_8055_(at).m_60734_()))){
                    close=true;break;
                }
            }
        }
        if(!close){listening.remove(p);return;}
        int n=listening.merge(p,1,Integer::sum);
        if(n>=5){give(p,DIVE,"signal");listening.remove(p);}
        else p.m_5661_(Component.m_237110_("bsp8.note.record",n),true);
    }
    public static int journal(ServerPlayer p){
        for(String path:new String[]{DIVE,DISC}){
            p.m_5661_(Component.m_237115_("bsp8."+path.substring(7)),false);
            for(String key:path.equals(DIVE)?new String[]{"probe","station","lab","signal"}:new String[]{"reflection","ring","watcher"}){
                boolean got=has(p,path,key) || key.equals("ring")&&has(p,path,"wood") || key.equals("station")&&has(p,path,"shaft");
                p.m_5661_(Component.m_237113_(got?"[+] ":"[ ] ").m_7220_(Component.m_237115_("bsp8."+(got?"note.":"hint.")+key)),false);
            }
        }
        return 1;
    }
}
