package bons.spaceprogram.europa;

import java.util.Arrays;
import java.util.EnumSet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingLookControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Enemy;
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
 * Hollow Lurker: rare 12 m apex predator of the deep water. It hangs nearly still with a glowing lure, hunts players
 * who are in the water (and now and then a Ventcrawler), stalks to 10 blocks, then telegraphs: a 1.2 s wind-up
 * (roar, body coils, jaw opens, lure flares) and a straight 14-tick dash at where the target will be. A bite does
 * 10 damage (5 hearts, before armour); a miss or a hit is followed by 2 s of recovery and a 1.5 s cooldown.
 * No boss bar. Out of water it suffocates slowly (water animal air rules). Monster category: none in peaceful.
 */
public class HollowLurker extends WaterAnimal implements Enemy, GeoEntity {
    private static final EntityDataAccessor<Byte> DATA_STATE = SynchedEntityData.m_135353_(HollowLurker.class, EntityDataSerializers.f_135027_);
    public static final byte LURK = 0;
    public static final byte STALK = 1;
    public static final byte WINDUP = 2;
    public static final byte LUNGE = 3;
    public static final byte RECOVER = 4;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.hollow_lurker.idle");
    private static final RawAnimation SWIM = RawAnimation.begin().thenLoop("animation.hollow_lurker.swim");
    private static final RawAnimation WINDUP_ANIM = RawAnimation.begin().thenPlayAndHold("animation.hollow_lurker.windup");
    private static final RawAnimation LUNGE_ANIM = RawAnimation.begin().thenPlayAndHold("animation.hollow_lurker.lunge");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** Client only: body yaw/pitch history (one sample per tick) for the trailing body segments. */
    private final float[] yawTrail = new float[48];
    private final float[] pitchTrail = new float[48];
    private int trailHead;
    private boolean trailReady;

    public HollowLurker(EntityType<? extends HollowLurker> type, Level level) {
        super(type, level);
        this.f_21342_ = new SmoothSwimmingMoveControl(this, 20, 4, 0.02F, 0.1F, false);
        this.f_21365_ = new SmoothSwimmingLookControl(this, 8);
        this.f_21364_ = 30;                                     // xpReward
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 90.0D).m_22268_(Attributes.f_22284_, 6.0D)
                .m_22268_(Attributes.f_22281_, 10.0D).m_22268_(Attributes.f_22278_, 0.8D)
                .m_22268_(Attributes.f_22277_, 24.0D).m_22268_(Attributes.f_22279_, 0.9D);
    }

    @Override
    protected void m_8097_() {
        super.m_8097_();
        this.f_19804_.m_135372_(DATA_STATE, LURK);
    }

    public byte state() {
        return this.f_19804_.m_135370_(DATA_STATE);
    }

    void setState(byte value) {
        this.f_19804_.m_135381_(DATA_STATE, value);
    }

    @Override
    protected PathNavigation m_6037_(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    protected void m_8099_() {
        this.f_21345_.m_25352_(1, new LungeGoal(this));
        this.f_21345_.m_25352_(3, new DepthGoal(this));
        this.f_21345_.m_25352_(4, new RandomSwimmingGoal(this, 0.45D, 240));
        this.f_21346_.m_25352_(1, new HurtByTargetGoal(this));
        this.f_21346_.m_25352_(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, e -> e.m_20069_()));
        this.f_21346_.m_25352_(3, new NearestAttackableTargetGoal<>(this, Ventcrawler.class, 80, true, false, null));
        // 2.6.18 (space sweep 7, lane herds, A12 g / FA-25): one Europa food web. The Lurker also takes Glimmerfin (the school
        // flashes and splits: SchoolAlarmGoal) and, rarely, a Tidewing or a wild Bellback (the pod turns away: Bellback's
        // FleeLurker). Its search box is its own (follow range sideways, 4 blocks up and down), so it hunts near its depth.
        this.f_21346_.m_25352_(3, new NearestAttackableTargetGoal<>(this, Glimmerfin.class, 40, true, false, null));
        this.f_21346_.m_25352_(4, new NearestAttackableTargetGoal<>(this, Tidewing.class, 300, true, false, null));
        this.f_21346_.m_25352_(4, new NearestAttackableTargetGoal<>(this, bons.spaceprogram.thirdkind.Bellback.class, 300, true, false,
                e -> e instanceof net.minecraft.world.entity.TamableAnimal t && !t.m_21824_()));
    }

    @Override
    public void m_7023_(Vec3 travel) {                          // travel: dolphin-style swimming, neutrally buoyant
        if (this.m_21515_() && this.m_20069_()) {
            this.m_19920_(this.m_6113_(), travel);              // moveRelative(getSpeed(), travel)
            this.m_6478_(MoverType.SELF, this.m_20184_());
            this.m_20256_(this.m_20184_().m_82490_(0.9D));
        } else {
            super.m_7023_(travel);
        }
    }

    @Override
    public void m_8119_() {                                     // tick
        super.m_8119_();
        if (this.m_9236_().f_46443_) {
            if (!this.trailReady) {
                Arrays.fill(this.yawTrail, this.f_20883_);
                Arrays.fill(this.pitchTrail, this.m_146909_());
                this.trailReady = true;
            }
            this.trailHead = (this.trailHead + 1) % this.yawTrail.length;
            this.yawTrail[this.trailHead] = this.f_20883_;
            this.pitchTrail[this.trailHead] = this.m_146909_();
        }
    }

    public float trailYaw(int ticksAgo) {
        return this.yawTrail[Math.floorMod(this.trailHead - ticksAgo, this.yawTrail.length)];
    }

    public float trailPitch(int ticksAgo) {
        return this.pitchTrail[Math.floorMod(this.trailHead - ticksAgo, this.pitchTrail.length)];
    }

    @Override
    public boolean m_7327_(Entity target) {                     // doHurtTarget
        boolean hit = super.m_7327_(target);
        this.m_5496_(EuropaLife.HOLLOW_LURKER_BITE.get(), 1.4F, 1.0F);
        return hit;
    }

    @Override
    protected boolean m_8028_() {                               // shouldDespawnInPeaceful
        return true;
    }

    @Override
    public int m_213860_() {                                    // getExperienceReward
        return 30;
    }

    @Override
    public SoundSource m_5720_() {                              // getSoundSource
        return SoundSource.HOSTILE;
    }

    @Override
    public AABB m_6921_() {                                    // the body trails ~10 m behind the hitbox
        return this.m_20191_().m_82400_(10.0D);
    }

    @Override
    protected SoundEvent m_7515_() {
        return EuropaLife.HOLLOW_LURKER_AMBIENT.get();
    }

    @Override
    public int m_8100_() {
        return 300;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return EuropaLife.HOLLOW_LURKER_HURT.get();
    }

    @Override
    protected SoundEvent m_5592_() {
        return EuropaLife.HOLLOW_LURKER_DEATH.get();
    }

    @Override
    protected float m_6121_() {
        return 1.5F;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 4, state -> {
            byte s = this.state();
            if (s == WINDUP) {
                return state.setAndContinue(WINDUP_ANIM);
            }
            if (s == LUNGE) {
                return state.setAndContinue(LUNGE_ANIM);
            }
            return state.setAndContinue(s == STALK || s == RECOVER ? SWIM
                    : bons.spaceprogram.species7.EuropaClips.pick(this, "hollow_lurker", SWIM, IDLE, 0.09));   // 2.6.18 A13 e
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    /** STALK -> WINDUP (24 t) -> LUNGE (<= 14 t) -> RECOVER (40 t) -> STALK; cooldown 30 t after each lunge. */
    static final class LungeGoal extends Goal {
        private final HollowLurker mob;
        private int ticks;
        private int cooldown;
        private Vec3 dir = Vec3.f_82478_;

        LungeGoal(HollowLurker mob) {
            this.mob = mob;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        private static boolean valid(LivingEntity t) {
            return t != null && t.m_6084_() && t.m_20069_();
        }

        @Override
        public boolean m_8036_() {
            return valid(this.mob.m_5448_());
        }

        @Override
        public boolean m_8045_() {
            LivingEntity t = this.mob.m_5448_();
            return valid(t) && this.mob.m_20280_(t) < 32.0D * 32.0D;
        }

        @Override
        public boolean m_183429_() {
            return true;
        }

        @Override
        public void m_8056_() {
            this.mob.setState(STALK);
            this.ticks = 0;
        }

        @Override
        public void m_8041_() {
            this.mob.setState(LURK);
            this.mob.m_21573_().m_26573_();
        }

        @Override
        public void m_8037_() {
            HollowLurker m = this.mob;
            LivingEntity t = m.m_5448_();
            if (t == null) {
                return;
            }
            byte s = m.state();
            if (s == STALK && this.cooldown > 0) {                  // counts only while stalking: lunges >= 3.5 s apart
                this.cooldown--;
            }
            if (s == STALK) {
                m.m_21563_().m_24960_(t, 10.0F, 10.0F);       // lookControl.setLookAt
                if (m.f_19797_ % 10 == 0) {
                    m.m_21573_().m_5624_(t, 0.8D);              // navigation.moveTo(entity, speed)
                }
                if (this.cooldown == 0 && m.m_20280_(t) < 100.0D && m.m_142582_(t)) {   // within 10 blocks, in sight
                    m.m_21573_().m_26573_();
                    m.setState(WINDUP);
                    this.ticks = 24;
                    m.m_5496_(EuropaLife.HOLLOW_LURKER_WINDUP.get(), 2.0F, 1.0F);
                }
            } else if (s == WINDUP) {
                m.m_21573_().m_26573_();
                m.m_21563_().m_24960_(t, 30.0F, 30.0F);
                this.face(t.m_20182_().m_82520_(0.0D, t.m_20206_() * 0.5D, 0.0D).m_82546_(this.center()).m_82541_(), 6.0F);
                Vec3 back = Vec3.m_82498_(m.m_146909_(), m.m_146908_()).m_82490_(-0.025D);
                m.m_20256_(m.m_20184_().m_82490_(0.8D).m_82549_(back));
                if (--this.ticks <= 0) {
                    Vec3 aim = t.m_20182_().m_82520_(0.0D, t.m_20206_() * 0.5D, 0.0D).m_82549_(t.m_20184_().m_82490_(5.0D));
                    this.dir = aim.m_82546_(this.center()).m_82541_();
                    m.setState(LUNGE);
                    this.ticks = 14;
                }
            } else if (s == LUNGE) {
                this.face(this.dir, 12.0F);
                m.m_20256_(this.dir.m_82490_(1.05D));
                if (m.m_20191_().m_82400_(0.8D).m_82381_(t.m_20191_())) {
                    m.m_7327_(t);
                    this.recover();
                } else if (--this.ticks <= 0 || m.f_19862_) {
                    this.recover();
                }
            } else if (s == RECOVER) {
                m.m_20256_(m.m_20184_().m_82490_(0.85D));
                if (--this.ticks <= 0) {
                    m.setState(STALK);
                }
            } else {
                m.setState(STALK);
            }
        }

        private void recover() {
            this.mob.setState(RECOVER);
            this.ticks = 40;
            this.cooldown = 30;
        }

        private Vec3 center() {
            return this.mob.m_20182_().m_82520_(0.0D, this.mob.m_20206_() * 0.5D, 0.0D);
        }

        private void face(Vec3 d, float maxStep) {
            HollowLurker m = this.mob;
            float yaw = (float) (Mth.m_14136_(d.f_82481_, d.f_82479_) * (180.0D / Math.PI)) - 90.0F;
            float pitch = (float) (-(Mth.m_14136_(d.f_82480_, d.m_165924_()) * (180.0D / Math.PI)));
            m.m_146922_(Mth.m_14148_(m.m_146908_(), yaw, maxStep));
            m.f_20883_ = m.m_146908_();
            m.f_20885_ = m.m_146908_();
            m.m_146926_(Mth.m_14148_(m.m_146909_(), Mth.m_14036_(pitch, -60.0F, 60.0F), maxStep * 0.7F));
        }
    }

    /** Without a target, sink back below the deep band's ceiling when it has drifted up. */
    static final class DepthGoal extends Goal {
        private final HollowLurker mob;

        DepthGoal(HollowLurker mob) {
            this.mob = mob;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean m_8036_() {
            HollowLurker m = this.mob;
            return m.m_5448_() == null && m.m_20069_() && m.m_20183_().m_123342_() > EuropaConfig.LURKER_MAX_Y.get() + 4
                    && m.f_19796_.m_188503_(this.m_183277_(40)) == 0;
        }

        @Override
        public void m_8056_() {
            HollowLurker m = this.mob;
            double dx = (m.f_19796_.m_188500_() - 0.5D) * 16.0D;
            double dz = (m.f_19796_.m_188500_() - 0.5D) * 16.0D;
            m.m_21573_().m_26519_(m.m_20185_() + dx, EuropaConfig.LURKER_MAX_Y.get() - 4, m.m_20189_() + dz, 0.6D);
        }

        @Override
        public boolean m_8045_() {
            return this.mob.m_5448_() == null && !this.mob.m_21573_().m_26571_();
        }
    }
}
