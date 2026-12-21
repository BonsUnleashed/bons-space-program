package bons.spaceprogram.thirdkind;
import java.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.common.ForgeSpawnEggItem;

public final class Menagerie {
    public static final Map<Species,RegistryObject<EntityType<CreatureEntity>>> TYPES=new EnumMap<>(Species.class);
    public static RegistryObject<EntityType<MarrowDart>> DART;
    public static void register(){
        DART=XenoMod.ENTITIES.register("marrow_dart",()->EntityType.Builder.<MarrowDart>m_20704_(MarrowDart::new,MobCategory.MISC).m_20699_(.15f,.15f).m_20702_(6).m_20717_(2).m_20712_(XenoMod.ID+":marrow_dart"));
        for(Species species:Species.values()){
            var type=XenoMod.ENTITIES.register(species.id,()->{
                var b=EntityType.Builder.<CreatureEntity>m_20704_((t,l)->new CreatureEntity(t,l,species),MobCategory.CREATURE)
                    .m_20699_(species.width,species.height).m_20702_(species.tier==1?6:10).m_20717_(3);
                if(WildTable.FIRE_IMMUNE.contains(species.id))b=b.m_20719_();   // 2.7.0: Venus and Vent Gardens species (Ad Astra's heat is fire damage)
                return b.m_20712_(XenoMod.ID+":"+species.id);});
            TYPES.put(species,type);
            if(XenoMod.BIOMANCY)BiomancyContent.registerSpeciesSerum(species);   // <id>_genesis serum + <id>_serum (2.5.0: Biomancy optional)
            XenoMod.CONTENT.put(species.id+"_spawn_egg",XenoMod.ITEMS.register(species.id+"_spawn_egg",()->new ForgeSpawnEggItem(type,0x681e35,0xe7d7ad,new Item.Properties())));
        }
    }
    public static AttributeSupplier.Builder attributes(Species s){return Mob.m_21552_().m_22268_(Attributes.f_22276_,s.health)
        .m_22268_(Attributes.f_22279_,s.speed).m_22268_(Attributes.f_22281_,s.damage).m_22268_(Attributes.f_22284_,s.armor)
        .m_22268_(Attributes.f_22277_,24).m_22268_(Attributes.f_22278_,s.role==Species.Role.DEFENDER?.8:.15).m_22268_(Attributes.f_22280_,.35);}
    private Menagerie(){}
}
