package bons.spaceprogram.companions;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

/** A14 a (2.6.18, space sweep 7, lane companions): the five products of our own, plain items (the mod's XenoItem: a
 *  tooltip line from the lang) with our own icons (tools/companions_art.py). Registered from this class's own RegisterEvent listener, at the lowest priority, so they
 *  come after every entry the mod registered in 2.6.17 (the registries keep 2.6.17's order, new entries after it);
 *  no other class needs a hook. Shown in the mod's creative tab after its own items. */
@Mod.EventBusSubscriber(modid=bons.spaceprogram.BonsSpaceProgram.MOD_ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class CompanionItems {
    /** id -> item, in tab order. */
    public static final Map<String,Item> ITEMS=new LinkedHashMap<>();
    public static final String[] IDS={"silk_skein","censer_resin","haze_jelly","shed_glass","brine_salt"};
    private CompanionItems(){}

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void register(RegisterEvent e){
        e.register(Registries.f_256913_,helper->{
            for(String id:IDS){Item item=new bons.spaceprogram.thirdkind.XenoItem(id);ITEMS.put(id,item);   // its tooltip: item.<id>.tooltip
                helper.register(new ResourceLocation(bons.spaceprogram.BonsSpaceProgram.MOD_ID,id),item);}
        });
    }
    @SubscribeEvent public static void tab(BuildCreativeModeTabContentsEvent e){
        if(e.getTabKey()==bons.spaceprogram.SpaceTab.TAB.getKey())for(Item item:ITEMS.values())e.m_246326_(item);
    }
    /** The voices lane's contract (X5 Jade line, their NOTES): taming is a count now, so its line reads "Tamed with
     *  <culture>, <n> feeds". Set on both sides at common setup; by name, so neither lane needs the other to compile
     *  (without the voices lane there is no such class and nothing happens). */
    @SubscribeEvent public static void setup(net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e){
        try{Class.forName("bons.spaceprogram.voices.Voices").getField("tamingCount").setBoolean(null,true);}
        catch(ReflectiveOperationException|LinkageError absent){/* the voices lane is not in this build */}
    }
}
