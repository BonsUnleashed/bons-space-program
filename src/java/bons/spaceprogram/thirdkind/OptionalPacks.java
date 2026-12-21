package bons.spaceprogram.thirdkind;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.*;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.resource.PathPackResources;

/** Original template integrations are only exposed when their owner is installed. */
@Mod.EventBusSubscriber(modid=XenoMod.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class OptionalPacks {
    @SubscribeEvent public static void packs(AddPackFindersEvent event){
        if(event.getPackType()!=PackType.SERVER_DATA)return;
        for(String owner:new String[]{"bloblings","bloblings_genesis"}){
            if(!ModList.get().isLoaded(owner))continue;
            var path=ModList.get().getModFileById(XenoMod.ID).getFile().findResource("compat",owner);
            if(!java.nio.file.Files.exists(path.resolve("pack.mcmeta")))continue; // the public edition ships no compat packs
            event.addRepositorySource(consumer->{
                String id=XenoMod.ID+"/"+owner;
                var pack=Pack.m_245429_(id,Component.m_237113_("Xenobiology: "+owner+" compatibility"),true,name->new PathPackResources(name,true,path),PackType.SERVER_DATA,Pack.Position.TOP,PackSource.f_10527_);
                if(pack!=null)consumer.accept(pack);
            });
        }
    }
}
