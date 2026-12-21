package bons.spaceprogram.europa;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.AbstractSchoolingFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Glimmerfin: small schooling grazer under the ice ceiling. Vanilla schooling-fish behaviour (follow the leader,
 * panic, swim away from players, flop on land, bucketable); its fin lines glow in sync across the whole school
 * (the renderer's glow pulse runs on world time).
 */
public class Glimmerfin extends AbstractSchoolingFish implements GeoEntity {
    private static final RawAnimation SWIM = RawAnimation.begin().thenLoop("animation.glimmerfin.swim");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.glimmerfin.idle");
    private static final RawAnimation FLOP = RawAnimation.begin().thenLoop("animation.glimmerfin.flop");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private SchoolAlarmGoal schoolAlarm;

    SchoolAlarmGoal alarm() {
        if (schoolAlarm == null) schoolAlarm = new SchoolAlarmGoal(this);
        return schoolAlarm;
    }

    @Override
    protected void m_8099_() {
        super.m_8099_();
        this.f_21345_.m_25352_(1, alarm());
    }

    public Glimmerfin(EntityType<? extends Glimmerfin> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return AbstractFish.m_27495_().m_22268_(Attributes.f_22276_, 4.0D);   // createAttributes().add(MAX_HEALTH, 4)
    }

    @Override
    public int m_6031_() {                                  // getMaxSchoolSize
        return 9;
    }

    @Override
    public ItemStack m_28282_() {                           // getBucketItemStack
        return new ItemStack(EuropaLife.GLIMMERFIN_BUCKET.get());
    }

    @Override
    protected SoundEvent m_5699_() {                        // getFlopSound
        return EuropaLife.GLIMMERFIN_FLOP.get();
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {     // getHurtSound
        return EuropaLife.GLIMMERFIN_HURT.get();
    }

    @Override
    protected SoundEvent m_5592_() {                        // getDeathSound
        return EuropaLife.GLIMMERFIN_DEATH.get();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 4, state -> {
            if (!this.m_20069_()) {                         // isInWater
                return state.setAndContinue(FLOP);
            }
            return state.setAndContinue(bons.spaceprogram.species7.EuropaClips.pick(this, "glimmerfin", SWIM, IDLE, 0.06));   // 2.6.18 A13 e
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
