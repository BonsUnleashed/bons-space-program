package bons.spaceprogram.thirdkind;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.*;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.effect.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;

/** the creature module, merged into Bons Space Program 2.5.0 (the owner 2026-10-25: one mod, one namespace): the
 *  creatures of the Cosmic Horizons worlds, their samples, cultures and cuisine, the lab line and the meteors. Was its own
 *  @Mod (bloblings_biomancy) through 2.7.3; BonsSpaceProgram calls init() now.
 *  2.5.0 makes Biomancy optional: BiomancyContent (serums, the three lab experiments) registers only when it is loaded,
 *  and no class that loads without it names its types. 2.6.10: Ice and Fire is no dependency at all any more (the Bellback
 *  and Veilwing are our own mounts, MountContent; they were IceAndFireContent's). Registration order is 2.7.3's, so with
 *  both mods present every registry lists the same entries in the same order as 2.6.8 (new entries come after them). */
@Mod.EventBusSubscriber(modid=XenoMod.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class XenoMod {
    public static final String ID=bons.spaceprogram.BonsSpaceProgram.MOD_ID;   // 2.5.0: one namespace
    static final boolean BIOMANCY=ModList.get().isLoaded("biomancy");
    public static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,ID);
    public static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(ForgeRegistries.ENTITY_TYPES,ID);
    public static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURES=DeferredRegister.create(net.minecraft.core.registries.Registries.f_256938_,ID);
    public static final RegistryObject<net.minecraft.world.level.levelgen.structure.StructureType<SmallMeteorStructure>> SMALL_METEOR=STRUCTURES.register("small_meteor",()->()->SmallMeteorStructure.CODEC);
    public static final Map<String,RegistryObject<Item>> CONTENT=new LinkedHashMap<>();
    public static final RegistryObject<EntityType<Thornback>> THORNBACK=ENTITIES.register("thornback",()->EntityType.Builder.<Thornback>m_20704_(Thornback::new,MobCategory.CREATURE).m_20699_(1.6F,2.5F).m_20702_(8).m_20717_(3).m_20719_().m_20712_(ID+":thornback"));   // fire-immune since 2.7.0 (Venus)
    private static boolean registered;

    /** Everything Third Kind registers, in 2.7.3's order (its static fields, static block, then the constructor). */
    public static void init(IEventBus bus){
        if(registered)throw new IllegalStateException("Creature content registered twice");
        registered=true;
        MountContent.registerEntities();                           // bellback, veilwing (2.6.10: always; were Ice and Fire's)
        if(BIOMANCY)BiomancyContent.registerExperiments();        // hemophage, cryocyte, caustic_culture
        var resonator=BLOCKS.register("lab_resonator",()->new LabResonator(BlockBehaviour.Properties.m_284310_().m_60913_(3F,6F).m_60953_(state->3)));
        CONTENT.put("lab_resonator",ITEMS.register("lab_resonator",()->new BlockItem(resonator.get(),new Item.Properties())));
        for(String family:new String[]{"cinder","pelagic","aetheric"}){
            var block=BLOCKS.register(family+"_nodule",()->new Block(BlockBehaviour.Properties.m_284310_().m_60913_(3F,6F).m_60918_(SoundType.f_56742_)));
            CONTENT.put(family+"_nodule",ITEMS.register(family+"_nodule",()->new BlockItem(block.get(),new Item.Properties())));
            plain(family+"_sample");plain(family+"_culture");plain(family+"_matrix");
        }
        for(String item:new String[]{"sterile_carrier","precision_lattice","stabilizer","archive_fragment","ark_memory","ancestral_medium","cultured_protein","marbled_cut","pearl_roe","aroma_culture"})plain(item);
        if(BIOMANCY)BiomancyContent.registerSerums();             // strains, then the three legacy germlines
        food("cinder_broth",10,.8F,"minecraft:fire_resistance",2400,0);
        food("pelagic_terrine",12,.8F,"minecraft:water_breathing",2400,0);
        food("aetheric_parfait",8,.7F,"minecraft:slow_falling",1200,0);
        food("astral_bento",14,.9F,"minecraft:night_vision",2400,0);
        food("marbled_roast",16,.85F,"minecraft:absorption",1200,0);
        food("pearl_caviar",6,.7F,"minecraft:dolphins_grace",1200,0);
        Menagerie.register();Flora.register();
        MountContent.registerItems();                              // 2.6.10: the three legacy mounts' spawn eggs, after everything else
        ITEMS.register(bus);BLOCKS.register(bus);ENTITIES.register(bus);STRUCTURES.register(bus);StructureSpawns.SERIALIZERS.register(bus);
        if(BIOMANCY)BiomancyContent.init(bus);
        MountContent.init(bus);                                    // the mounts' attributes, menu and sounds
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->SpecimenMeshFactory::register);
        if(BIOMANCY)DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->BiomancyClient.init(bus));
    }
    static void plain(String id){CONTENT.put(id,ITEMS.register(id,()->new XenoItem(id)));}
    static void food(String id,int nutrition,float saturation,String effect,int time,int amplifier){CONTENT.put(id,ITEMS.register(id,()->new Item(new Item.Properties().m_41489_(new FoodProperties.Builder().m_38760_(nutrition).m_38758_(saturation).m_38762_(new MobEffectInstance(Objects.requireNonNull(ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(effect))),time,amplifier),1F).m_38767_()))));}
    public static ResourceLocation id(String path){return new ResourceLocation(ID,path);}
    /** One of Third Kind's own entity types (2.5.0: the namespace also holds the rest of Bons Space Program's mobs). */
    static boolean owns(EntityType<?> type){for(var entry:ENTITIES.getEntries())if(entry.isPresent()&&entry.get()==type)return true;return false;}
    /** Bons Space Program's creative tab (2.5.0; Third Kind's items sat in Biomancy's tab, which may now be absent). */
    public static void tabItems(CreativeModeTab.Output out){CONTENT.values().forEach(item->out.m_246326_(item.get()));}
    @SubscribeEvent public static void attributes(EntityAttributeCreationEvent e){
        Menagerie.TYPES.forEach((species,type)->e.put(type.get(),Menagerie.attributes(species).m_22265_()));
        e.put(THORNBACK.get(),AbstractHorse.m_30627_().m_22268_(Attributes.f_22276_,80).m_22268_(Attributes.f_22279_,.30).m_22268_(Attributes.f_22284_,10).m_22268_(Attributes.f_22285_,4).m_22268_(Attributes.f_22278_,.6).m_22268_(Attributes.f_22288_,.95).m_22265_());
    }
    private XenoMod(){}
}
