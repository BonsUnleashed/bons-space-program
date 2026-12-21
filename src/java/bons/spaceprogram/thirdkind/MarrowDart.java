package bons.spaceprogram.thirdkind;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.effect.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.registries.ForgeRegistries;

/** Finite native projectile; real collision and gravity, no area queries or homing. */
public final class MarrowDart extends ThrowableItemProjectile {
    private boolean mark;
    private float damage=4;
    public MarrowDart(EntityType<? extends MarrowDart> type,Level level){super(type,level);}
    public static void fire(CreatureEntity source,LivingEntity target,boolean mark){
        MarrowDart dart=new MarrowDart(Menagerie.DART.get(),source.m_9236_());dart.m_5602_(source);dart.mark=mark;dart.damage=(float)source.species.damage;
        dart.m_6034_(source.m_20185_(),source.m_20186_()+source.species.height*.8,source.m_20189_());
        double dx=target.m_20185_()-dart.m_20185_(),dz=target.m_20189_()-dart.m_20189_();
        double distance=Math.sqrt(dx*dx+dz*dz);double dy=target.m_20186_()+target.m_20206_()*.45-dart.m_20186_();
        dart.m_6686_(dx,dy+distance*.04,dz,mark?1.65f:1.25f,1.0f);source.m_9236_().m_7967_(dart);
    }
    @Override protected Item m_7881_(){return XenoMod.CONTENT.get("pearl_roe").get();}
    @Override protected float m_7139_(){return .015f;}
    @Override protected boolean m_5603_(Entity target){return super.m_5603_(target)&&(!(m_19749_() instanceof CreatureEntity c)||!c.m_7307_(target));}
    @Override protected void m_5790_(EntityHitResult hit){
        super.m_5790_(hit);
        if(!m_9236_().m_5776_()&&m_19749_() instanceof CreatureEntity c&&hit.m_82443_() instanceof LivingEntity target&&c.validEnemy(target)){
            boolean hurt=target.m_6469_(m_269291_().m_269333_(c),damage);
            if(hurt&&mark)target.m_7292_(new MobEffectInstance(ForgeRegistries.MOB_EFFECTS.getValue(new net.minecraft.resources.ResourceLocation("minecraft:glowing")),100,0));
        }
    }
    @Override protected void m_6532_(HitResult hit){super.m_6532_(hit);if(!m_9236_().m_5776_())m_146870_();}
    @Override public void m_8119_(){super.m_8119_();if(f_19797_>100&&!m_9236_().m_5776_())m_146870_();}
    @Override public void m_7380_(CompoundTag tag){super.m_7380_(tag);tag.m_128379_("Mark",mark);tag.m_128350_("Damage",damage);}
    @Override public void m_7378_(CompoundTag tag){super.m_7378_(tag);mark=tag.m_128471_("Mark");damage=Math.max(0,Math.min(20,tag.m_128457_("Damage")));}
}
