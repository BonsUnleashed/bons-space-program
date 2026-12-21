package bons.spaceprogram.europa;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Rime Drifter: a jelly that drifts on slow currents and pulses blue. No pathfinding: a drift vector changes every
 * 4-9 s, a pulse every 3 s adds a little lift, and the bell stays inside its depth band and off the floor/ceiling.
 * Anything (except the Europa natives) touching its tendrils gets Slowness II and frost (kept just below vanilla's
 * fully-frozen threshold, so vanilla adds no freeze damage of its own); the only damage is one point of freeze damage
 * at most every 2 s per drifter.
 */
public class RimeDrifter extends WaterAnimal implements GeoEntity {
    private static final RawAnimation PULSE = RawAnimation.begin().thenLoop("animation.rime_drifter.pulse");
    private static final RawAnimation STRANDED = RawAnimation.begin().thenLoop("animation.rime_drifter.stranded");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private Vec3 drift = Vec3.f_82478_;
    private int driftTimer;
    private int pulseTimer;
    private int stingCooldown;

    public RimeDrifter(EntityType<? extends RimeDrifter> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 14.0D).m_22268_(Attributes.f_22279_, 0.3D);
    }

    @Override
    protected void m_8099_() {                                  // registerGoals: none, the drift runs in aiStep
    }

    @Override
    public void m_8107_() {                                     // aiStep
        super.m_8107_();
        if (this.m_9236_().f_46443_) {
            return;
        }
        if (this.stingCooldown > 0) {
            this.stingCooldown--;
        }
        if (!this.m_20069_()) {
            return;
        }
        if (--this.driftTimer <= 0 || this.f_19862_ || this.f_19863_) {   // horizontal/vertical collision
            this.pickDrift();
        }
        Vec3 v = this.m_20184_();
        this.m_20256_(v.m_82549_(this.drift.m_82546_(v).m_82490_(0.03D)));
        if (++this.pulseTimer >= 60) {
            this.pulseTimer = 0;
            this.m_20256_(this.m_20184_().m_82520_(this.drift.f_82479_ * 0.8D, 0.03D, this.drift.f_82481_ * 0.8D));
        }
        if (this.f_19797_ % 10 == 0 && EuropaConfig.DRIFTER_STING.get()) {
            this.sting();
        }
    }

    private void pickDrift() {
        RandomSource r = this.f_19796_;
        this.driftTimer = 80 + r.m_188503_(100);
        float angle = r.m_188501_() * ((float) Math.PI * 2.0F);
        double speed = 0.012D + r.m_188501_() * 0.014D;
        double vy = (r.m_188501_() - 0.5F) * 0.008D;
        BlockPos p = this.m_20183_();
        if (p.m_123342_() > EuropaConfig.DRIFTER_MAX_Y.get() || !this.isWater(p.m_6630_(2))) {
            vy = -0.012D;
        } else if (p.m_123342_() < EuropaConfig.DRIFTER_MIN_Y.get() || !this.isWater(p.m_6625_(4))) {
            vy = 0.012D;
        }
        this.drift = new Vec3(Mth.m_14089_(angle) * speed, vy, Mth.m_14031_(angle) * speed);
    }

    private boolean isWater(BlockPos pos) {
        return this.m_9236_().m_6425_(pos).m_205070_(FluidTags.f_13131_);
    }

    private void sting() {
        double x = this.m_20185_(), y = this.m_20186_(), z = this.m_20189_();
        AABB tendrils = new AABB(x - 0.9D, y - 3.4D, z - 0.9D, x + 0.9D, y + 0.3D, z + 0.9D);
        for (LivingEntity victim : this.m_9236_().m_6443_(LivingEntity.class, tendrils, this::canSting)) {
            victim.m_147207_(new MobEffectInstance(MobEffects.f_19597_, 80, 1), this);   // addEffect(Slowness II, 4 s)
            // Frost overlay, but never "fully frozen" (getTicksRequiredToFreeze, 140): vanilla deals its own freeze
            // damage from there on, which would stack on the sting's 1 damage per 2 s. Never lowers frost from elsewhere.
            int cap = victim.m_146891_() - 1;
            int frozen = victim.m_146888_();                                              // getTicksFrozen
            if (victim.m_142079_() && frozen < cap) {                                     // canFreeze
                victim.m_146917_(Math.min(frozen + 60, cap));                             // setTicksFrozen
            }
            if (this.stingCooldown <= 0) {
                victim.m_6469_(this.m_269291_().m_269109_(), 1.0F);                     // hurt(freeze, 1)
                this.m_5496_(EuropaLife.RIME_DRIFTER_STING.get(), 0.6F, 1.0F);
                this.stingCooldown = 40;
            }
        }
    }

    private boolean canSting(LivingEntity e) {
        if (e == this || !e.m_6084_() || e.m_6095_().m_204039_(EuropaLife.NATIVES)) {
            return false;
        }
        // L6-08 (2.6.12): a diver's pets (anything with an owner: tamed animals and horses, our creatures and mounts) are
        // spared like the natives
        if (e instanceof OwnableEntity pet && pet.m_21805_() != null) {
            return false;
        }
        return !(e instanceof Player p) || !(p.m_7500_() || p.m_5833_());
    }

    @Override
    public void m_7023_(Vec3 travel) {                         // travel: drift only, no gravity in water
        if (this.m_21515_() && this.m_20069_()) {
            this.m_6478_(MoverType.SELF, this.m_20184_());
            this.m_20256_(this.m_20184_().m_82490_(0.94D));
        } else {
            super.m_7023_(travel);
        }
    }

    @Override
    public boolean m_6469_(DamageSource source, float amount) {   // hurt: drift away from the attacker
        boolean hit = super.m_6469_(source, amount);
        Entity attacker = source.m_7639_();
        if (hit && !this.m_9236_().f_46443_ && attacker != null) {
            Vec3 away = this.m_20182_().m_82546_(attacker.m_20182_()).m_82541_();
            this.drift = new Vec3(away.f_82479_ * 0.05D, 0.01D, away.f_82481_ * 0.05D);
            this.driftTimer = 60;
        }
        return hit;
    }

    @Override
    public AABB m_6921_() {                                    // getBoundingBoxForCulling: tendrils hang 3.6 below
        return this.m_20191_().m_82363_(0.0D, -3.6D, 0.0D).m_82400_(0.5D);
    }

    @Override
    protected SoundEvent m_7515_() {
        return EuropaLife.RIME_DRIFTER_AMBIENT.get();
    }

    @Override
    public int m_8100_() {
        return 200;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return EuropaLife.RIME_DRIFTER_HURT.get();
    }

    @Override
    protected SoundEvent m_5592_() {
        return EuropaLife.RIME_DRIFTER_DEATH.get();
    }

    @Override
    protected float m_6121_() {                                // getSoundVolume
        return 0.6F;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 6, state -> state.setAndContinue(this.m_20069_()
                ? bons.spaceprogram.species7.EuropaClips.pick(this, "rime_drifter", PULSE, PULSE, 0.04) : STRANDED)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
