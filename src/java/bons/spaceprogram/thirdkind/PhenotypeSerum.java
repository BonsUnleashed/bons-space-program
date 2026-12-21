package bons.spaceprogram.thirdkind;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;
import com.github.elenterius.biomancy.serum.BasicSerum;
import com.github.elenterius.biomancy.util.MobUtil;

/** Native Bio-Injector conversion: the donor and all inherited biology stay in Biomancy. */
public final class PhenotypeSerum extends BasicSerum {
    public final Species species;
    public PhenotypeSerum(Species species){super(species.culture.equals("cinder")?0xda856e:species.culture.equals("pelagic")?0x79c5ba:0xb8a4d8);this.species=species;}
    @Override public boolean canAffectEntity(CompoundTag tag,LivingEntity source,LivingEntity target){
        if(!(source instanceof Player)||!(target instanceof Mob)||!target.m_6084_()||target.m_6162_()||target.m_20160_()||target.m_20159_())return false;
        var id=ForgeRegistries.ENTITY_TYPES.getKey(target.m_6095_());
        return id!=null&&(id.toString().equals(species.donor())||id.equals(bons.spaceprogram.wildlife.Kind.resolve(species.donor())))&&(!(target instanceof TamableAnimal pet)||!pet.m_21824_()||((Player)source).m_20148_().equals(pet.m_21805_()));
    }
    @Override public void affectEntity(ServerLevel level,CompoundTag tag,LivingEntity source,LivingEntity target){
        if(!canAffectEntity(tag,source,target))return;
        MobUtil.convertMobTo(level,(Mob)target,Menagerie.TYPES.get(species).get(),true,(old,outcome)->{
            String strain=Strains.getStrain(old);if(!strain.isEmpty())Strains.apply(outcome,strain);
            outcome.m_21828_((Player)source);outcome.m_21530_();outcome.m_21153_(outcome.m_21233_());outcome.setFuel(3);
        });
    }
    @Override public boolean canAffectPlayerSelf(CompoundTag tag,Player player){return false;}
    @Override public void affectPlayerSelf(ServerLevel level,CompoundTag tag,ServerPlayer player){}
}
