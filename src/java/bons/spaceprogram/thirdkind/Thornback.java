package bons.spaceprogram.thirdkind;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;
public final class Thornback extends Horse implements GeoEntity, XenoVariant {
    private static final EntityDataAccessor<Integer> XENO_VARIANT=SynchedEntityData.m_135353_(Thornback.class,EntityDataSerializers.f_135028_);
    public Thornback(EntityType<? extends Horse> type,Level level){super(type,level);}
    @Override protected void m_214179_(net.minecraft.util.RandomSource random){} // Retain the bred specimen's registered attributes.
    @Override public AgeableMob m_142606_(ServerLevel level,AgeableMob mate){return Strains.inherit(this,mate,XenoMod.THORNBACK.get().m_20615_(level));}
    @Override public boolean m_7848_(Animal other){return other instanceof Thornback && super.m_7848_(other);}
    @Override public Packet<ClientGamePacketListener> m_5654_(){return NetworkHooks.getEntitySpawningPacket(this);}
    @Override public boolean m_5545_(net.minecraft.world.level.LevelAccessor level,MobSpawnType reason){return true;}   // 2.7.0: wild herds on Venus (WildLife's predicate is the rule)
    @Override public boolean m_7301_(net.minecraft.world.effect.MobEffectInstance effect){return !WildLife.acidProof("thornback",effect)&&super.m_7301_(effect);}
    // X7 (2.6.18, space sweep 7 lane voices): the Thornback stops neighing like a horse; every horse sound it made is
    // replaced by its own (voices/Voices): call, snarl, hurt, death, chewing, jump, the armoured six-legged footfall
    @Override protected net.minecraft.sounds.SoundEvent m_7515_(){return bons.spaceprogram.voices.Voices.sound(this,"ambient",super.m_7515_());}
    @Override protected net.minecraft.sounds.SoundEvent m_7975_(net.minecraft.world.damagesource.DamageSource source){return bons.spaceprogram.voices.Voices.sound(this,"hurt",super.m_7975_(source));}
    @Override protected net.minecraft.sounds.SoundEvent m_5592_(){return bons.spaceprogram.voices.Voices.sound(this,"death",super.m_5592_());}
    @Override protected net.minecraft.sounds.SoundEvent m_7871_(){return bons.spaceprogram.voices.Voices.sound(this,"angry",super.m_7871_());}
    @Override protected net.minecraft.sounds.SoundEvent m_7872_(){return bons.spaceprogram.voices.Voices.sound(this,"eat",super.m_7872_());}
    @Override public int m_8100_(){return bons.spaceprogram.voices.Voices.interval(this,super.m_8100_());}
    @Override protected void m_7486_(){if(!bons.spaceprogram.voices.Voices.jump(this))super.m_7486_();}
    @Override protected void m_7355_(net.minecraft.core.BlockPos pos,net.minecraft.world.level.block.state.BlockState state){if(!bons.spaceprogram.voices.Voices.step(this,pos,state))super.m_7355_(pos,state);}
    // 2.6.0: colour/pattern variant chosen at birth (a growth vat passes XenoVariantSeed), and a death clip window.
    @Override protected void m_8097_(){super.m_8097_();f_19804_.m_135372_(XENO_VARIANT,-1);}
    @Override public int xenoVariant(){return f_19804_.m_135370_(XENO_VARIANT);}
    @Override public void setXenoVariant(int n){f_19804_.m_135381_(XENO_VARIANT,Math.floorMod(n,65536));}
    @Override public void m_8119_(){super.m_8119_();if(!m_9236_().m_5776_()&&xenoVariant()<0)setXenoVariant(f_19796_.m_188503_(65536));}
    @Override public void m_7380_(CompoundTag tag){super.m_7380_(tag);if(xenoVariant()>=0)tag.m_128405_("XenoVariant",xenoVariant());}
    @Override public void m_7378_(CompoundTag tag){super.m_7378_(tag);if(tag.m_128441_("XenoVariantSeed"))setXenoVariant(tag.m_128451_("XenoVariantSeed"));else if(tag.m_128441_("XenoVariant"))setXenoVariant(tag.m_128451_("XenoVariant"));}
    @Override protected void m_6153_(){if(f_20919_<63){f_20919_++;return;}super.m_6153_();}

    private final AnimatableInstanceCache animationCache=GeckoLibUtil.createInstanceCache(this);
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return animationCache;}
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers){controllers.add(new AnimationController<Thornback>(this,"movement",5,event->XenoClient.LegacyAnimator.animate(this,"thornback",event)).setSoundKeyframeHandler(e->XenoClient.LegacyAnimator.sound(this,e.getKeyframeData().getSound())),new AnimationController<Thornback>(this,"aux0",5,event->XenoClient.LegacyAnimator.aux(this,"thornback",0,event)),new AnimationController<Thornback>(this,"aux1",5,event->XenoClient.LegacyAnimator.aux(this,"thornback",1,event)));}
}
