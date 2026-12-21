package bons.spaceprogram.thirdkind;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraftforge.registries.ForgeRegistries;
import com.github.elenterius.biomancy.serum.BasicSerum;
import com.github.elenterius.biomancy.util.MobUtil;

/** Conversion is performed by Biomancy's own helper and native Bio-Injector. */
public final class GenesisSerum extends BasicSerum {
    private final String species;
    public GenesisSerum(String species){super(species.equals("thornback")?0xe9957c:species.equals("bellback")?0x66d3d0:0xb3a8e3);this.species=species;}
    @Override public boolean canAffectEntity(CompoundTag tag,LivingEntity source,LivingEntity target){
        if(!(target instanceof Mob)||target.m_6162_()||target.m_20160_()||target.m_20159_())return false;
        var id=ForgeRegistries.ENTITY_TYPES.getKey(target.m_6095_());if(id==null)return false;
        return switch(species){case "thornback"->(id.toString().equals("bloblings_genesis:snaggle")||id.toString().equals("biomancy:flesh_blob"));case "bellback"->(id.toString().equals("bloblings_genesis:fullfin")||id.toString().equals("biomancy:hungry_flesh_blob"));case "veilwing"->(id.toString().equals("bloblings_genesis:mern")||id.toString().equals("biomancy:primordial_flesh_blob")||id.toString().equals("bons_space_program:husk_colony"));default->false;};
    }
    @Override public void affectEntity(ServerLevel level,CompoundTag tag,LivingEntity source,LivingEntity target){
        if(!canAffectEntity(tag,source,target))return;
        // 2.6.10: the Bellback and Veilwing are our own mounts (MountContent), no longer Ice and Fire's mobs
        EntityType<? extends Mob> type=switch(species){case "thornback"->XenoMod.THORNBACK.get();case "bellback"->MountContent.BELLBACK.get();default->MountContent.VEILWING.get();};
        MobUtil.convertMobTo(level,(Mob)target,type,true,(old,outcome)->{
            String strain=Strains.getStrain(old);
            if(!strain.isEmpty())Strains.apply(outcome,strain);
            outcome.m_21530_();
            if(source instanceof Player player){
                if(outcome instanceof TamableAnimal animal)animal.m_21828_(player);
                if(outcome instanceof AbstractHorse horse){horse.m_30651_(true);horse.m_30586_(player.m_20148_());}
            }
            outcome.m_21153_(outcome.m_21233_());
        });
    }
    @Override public boolean canAffectPlayerSelf(CompoundTag tag,Player player){return false;}
    @Override public void affectPlayerSelf(ServerLevel level,CompoundTag tag,ServerPlayer player){}
}
