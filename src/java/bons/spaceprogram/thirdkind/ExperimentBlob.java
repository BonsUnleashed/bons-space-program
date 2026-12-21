package bons.spaceprogram.thirdkind;

import bons.spaceprogram.wildlife.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;

/** Preserve old lab saves and serum hooks, with our own locomotion and art. */
public final class ExperimentBlob extends NativeAnimal implements net.minecraft.world.entity.monster.Enemy {
    public ExperimentBlob(EntityType<? extends ExperimentBlob> type, Level level) {
        super(type, level, Kind.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(type).m_135815_().toUpperCase(java.util.Locale.ROOT)));
    }
    public String experiment() { return kind.id; }
    @Override public boolean m_7301_(MobEffectInstance effect) {
        return !WildLife.acidProof(experiment(),effect) && super.m_7301_(effect);
    }
    @Override public boolean m_7327_(Entity target) {
        boolean hit=super.m_7327_(target);
        if(hit && target instanceof LivingEntity victim && !m_9236_().m_5776_()) {
            String role=experiment();
            if(role.equals("hemophage"))m_5634_(2F);
            else {
                String effect=role.equals("cryocyte")?"slowness":"poison";
                victim.m_7292_(new MobEffectInstance(ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("minecraft",effect)),role.equals("cryocyte")?80:60,0));
            }
        }
        return hit;
    }
}
