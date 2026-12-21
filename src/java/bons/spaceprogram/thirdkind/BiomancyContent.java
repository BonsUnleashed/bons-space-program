package bons.spaceprogram.thirdkind;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;
import com.github.elenterius.biomancy.api.serum.Serum;
import com.github.elenterius.biomancy.item.SerumItem;

/** Third Kind's Biomancy line (2.5.0: Biomancy is optional): the serums Biomancy's Bio-Injector uses (three strains, the
 *  three legacy germlines, one genesis serum per species) and the three lab experiments with their own BSP bodies.
 *  Only XenoMod.BIOMANCY code paths touch this class, so it never loads without Biomancy; its content is 2.7.3's, in the
 *  same registration order. 2.6.10: the Bellback and Veilwing germlines no longer need Ice and Fire (their creatures are
 *  ours now). */
final class BiomancyContent {
    static final DeferredRegister<Serum> SERUMS=DeferredRegister.create(new ResourceLocation("biomancy","serum"),XenoMod.ID);
    static final Map<String,RegistryObject<EntityType<ExperimentBlob>>> EXPERIMENTS=new LinkedHashMap<>();
    private BiomancyContent(){}

    static void registerExperiments(){
        for(String experiment:new String[]{"hemophage", "cryocyte", "caustic_culture"})
            EXPERIMENTS.put(experiment,XenoMod.ENTITIES.register(experiment,()->{
                var b=EntityType.Builder.<ExperimentBlob>m_20704_(ExperimentBlob::new,MobCategory.MONSTER).m_20699_(1.1F,1.1F).m_20702_(8).m_20717_(3);
                if(WildTable.FIRE_IMMUNE.contains(experiment))b=b.m_20719_();   // 2.7.0: the Venus shore culture
                return b.m_20712_(XenoMod.ID+":"+experiment);}));
    }
    static void registerSerums(){
        for(String strain:new String[]{"carapace","tendon","vital"}){
            var serum=SERUMS.register(strain+"_strain",()->new StrainSerum(strain));
            XenoMod.CONTENT.put(strain+"_serum",XenoMod.ITEMS.register(strain+"_serum",()->new SerumItem(new Item.Properties(),serum)));
        }
        for(String species:new String[]{"thornback","bellback","veilwing"}){
            var serum=SERUMS.register(species+"_genesis",()->new GenesisSerum(species));
            XenoMod.CONTENT.put(species+"_serum",XenoMod.ITEMS.register(species+"_serum",()->new SerumItem(new Item.Properties(),serum)));
        }
    }
    static void registerSpeciesSerum(Species species){
        var serum=SERUMS.register(species.id+"_genesis",()->new PhenotypeSerum(species));
        XenoMod.CONTENT.put(species.id+"_serum",XenoMod.ITEMS.register(species.id+"_serum",()->new SerumItem(new Item.Properties(),serum)));
    }
    static void init(IEventBus bus){
        SERUMS.register(bus);
        bus.addListener(BiomancyContent::attributes);
    }
    private static void attributes(EntityAttributeCreationEvent e){
        EXPERIMENTS.forEach((name,type)->e.put(type.get(),bons.spaceprogram.wildlife.NativeLife.attributes(bons.spaceprogram.wildlife.Kind.valueOf(name.toUpperCase(java.util.Locale.ROOT))).m_22265_()));
    }
}
