package bons.spaceprogram.thirdkind;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;
import com.github.elenterius.biomancy.serum.BasicSerum;

/** Native Biomancy injection callback. Permanent native attributes; no ticking effect. The attribute maths lives in
 *  Strains (2.5.0), which loads without Biomancy. */
public final class StrainSerum extends BasicSerum {
    private final String strain;
    public StrainSerum(String strain){super(strain.equals("carapace")?0xe98e6c:strain.equals("tendon")?0xb8b1ed:0x6edcca);this.strain=strain;}
    // 2.5.0: "one of ours" is XenoMod.owns (Third Kind's own types), no longer the namespace, which now also holds Bons
    // Space Program's Europa and planet fauna
    public static boolean eligible(LivingEntity e){var id=ForgeRegistries.ENTITY_TYPES.getKey(e.m_6095_());return e instanceof Mob && id!=null && (e instanceof com.github.elenterius.biomancy.entity.mob.fleshblob.FleshBlob||id.m_135827_().equals("bloblings")||id.m_135827_().equals("bloblings_genesis")||id.toString().equals("bons_space_program:husk_colony")||XenoMod.owns(e.m_6095_()));}
    @Override public boolean canAffectEntity(CompoundTag tag,LivingEntity source,LivingEntity target){return eligible(target)&&!strain.equals(Strains.getStrain(target));}
    @Override public void affectEntity(ServerLevel level,CompoundTag tag,LivingEntity source,LivingEntity target){if(eligible(target))Strains.apply(target,strain);}
    @Override public boolean canAffectPlayerSelf(CompoundTag tag,Player player){return false;}
    @Override public void affectPlayerSelf(ServerLevel level,CompoundTag tag,ServerPlayer player){}
}
