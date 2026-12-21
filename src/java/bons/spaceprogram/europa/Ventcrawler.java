package bons.spaceprogram.europa;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeMod;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Ventcrawler: eight-legged sea-floor scavenger near the vents. It walks the floor with ground navigation (water costs
 * nothing, it never floats up, like a drowned on the sea bed), stops to pick at mineral crusts (more often on magma,
 * basalt and blackstone), keeps clear of Hollow Lurkers and is neutral: hit one and it and its neighbours pinch back
 * for up to 15 s.
 */
public class Ventcrawler extends WaterAnimal implements GeoEntity {
    private static final EntityDataAccessor<Boolean> DATA_FORAGING = SynchedEntityData.m_135353_(Ventcrawler.class, EntityDataSerializers.f_135035_);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.ventcrawler.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.ventcrawler.walk");
    private static final RawAnimation FORAGE = RawAnimation.begin().thenLoop("animation.ventcrawler.forage");
    private static final RawAnimation PINCH = RawAnimation.begin().thenPlay("animation.ventcrawler.pinch");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int angerTick;
    private BlockPos feedingPatch;

    BlockPos feedingPatch() { return feedingPatch; }
    void forgetPatch() { feedingPatch = null; }

    public Ventcrawler(EntityType<? extends Ventcrawler> type, Level level) {
        super(type, level);
        this.m_274367_(1.0F);                                   // setMaxUpStep
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 20.0D).m_22268_(Attributes.f_22284_, 6.0D)
                .m_22268_(Attributes.f_22281_, 4.0D).m_22268_(Attributes.f_22279_, 0.25D).m_22268_(Attributes.f_22277_, 16.0D)
                .m_22268_(ForgeMod.SWIM_SPEED.get(), 2.0D);
    }

    @Override
    protected void m_8097_() {                                  // defineSynchedData
        super.m_8097_();
        this.f_19804_.m_135372_(DATA_FORAGING, false);
    }

    public boolean isForaging() {
        return this.f_19804_.m_135370_(DATA_FORAGING);
    }

    void setForaging(boolean value) {
        this.f_19804_.m_135381_(DATA_FORAGING, value);
    }

    boolean onVentRock() {
        BlockState below = this.m_9236_().m_8055_(this.m_20183_().m_7495_());
        return below.m_60713_(Blocks.f_50450_) || below.m_60713_(Blocks.f_50137_) || below.m_60713_(Blocks.f_50730_);  // magma, basalt, blackstone
    }

    @Override
    protected PathNavigation m_6037_(Level level) {             // createNavigation
        return new GroundPathNavigation(this, level);
    }

    @Override
    protected void m_8099_() {                                  // registerGoals
        this.f_21345_.m_25352_(1, new MeleeAttackGoal(this, 1.3D, false));
        this.f_21345_.m_25352_(2, new AvoidEntityGoal<>(this, HollowLurker.class, 10.0F, 1.0D, 1.4D));
        this.f_21345_.m_25352_(3, new ForageGoal(this));
        this.f_21345_.m_25352_(3, new VentReturnGoal(this));
        this.f_21345_.m_25352_(4, new RandomStrollGoal(this, 0.8D, 60));
        this.f_21345_.m_25352_(5, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.f_21345_.m_25352_(6, new RandomLookAroundGoal(this));
        this.f_21346_.m_25352_(1, new HurtByTargetGoal(this).m_26044_());   // setAlertOthers(): neighbours join in
    }

    @Override
    public void m_8107_() {                                     // aiStep: calm down 15 s after anger began or was refreshed
        super.m_8107_();
        if (!this.m_9236_().f_46443_ && this.m_5448_() != null && this.f_19797_ - this.angerTick > 300) {
            // L6-07 (2.6.12): stop the running target goals too. HurtByTargetGoal kept its target and set it again the next
            // tick, which counted as fresh anger, so the calm-down never ended a fight (TargetGoal.stop clears it for good;
            // the goal starts again only on a new hit)
            this.f_21346_.m_25386_().forEach(WrappedGoal::m_8041_);  // targetSelector.getRunningGoals().forEach(stop)
            this.m_6710_(null);
        }
    }

    @Override
    public void m_6710_(LivingEntity target) {                  // setTarget: also covers neighbours alerted by HurtByTargetGoal
        if (target != null && target != this.m_5448_()) {
            this.angerTick = this.f_19797_;
        }
        super.m_6710_(target);
    }

    @Override
    public boolean m_6469_(DamageSource source, float amount) {
        boolean hit = super.m_6469_(source, amount);
        if (hit) {
            this.angerTick = this.f_19797_;
        }
        return hit;
    }

    @Override
    public boolean m_7327_(Entity target) {                     // doHurtTarget
        boolean hit = super.m_7327_(target);
        if (hit) {
            this.m_5496_(EuropaLife.VENTCRAWLER_PINCH.get(), 0.8F, 1.0F);
            this.triggerAnim("action", "pinch");
        }
        return hit;
    }

    @Override
    protected void m_7355_(BlockPos pos, BlockState state) {    // playStepSound
        this.m_5496_(EuropaLife.VENTCRAWLER_STEP.get(), 0.15F, 1.0F);
    }

    @Override
    protected SoundEvent m_7515_() {
        return EuropaLife.VENTCRAWLER_AMBIENT.get();
    }

    @Override
    public int m_8100_() {
        return 160;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return EuropaLife.VENTCRAWLER_HURT.get();
    }

    @Override
    protected SoundEvent m_5592_() {
        return EuropaLife.VENTCRAWLER_DEATH.get();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 5, state -> {
            if (this.isForaging()) {
                return state.setAndContinue(FORAGE);
            }
            return state.setAndContinue(bons.spaceprogram.species7.EuropaClips.pick(this, "ventcrawler", WALK, IDLE, 0.03));   // 2.6.18 A13 e
        }));
        controllers.add(new AnimationController<>(this, "action", 0, state -> PlayState.STOP).triggerableAnim("pinch", PINCH));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    /** Stop and pick at the floor for 2.5-5.5 s; three times as often on vent rock. */
    static final class ForageGoal extends Goal {
        private final Ventcrawler mob;
        private int timer;

        ForageGoal(Ventcrawler mob) {
            this.mob = mob;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean m_8036_() {                              // canUse
            return this.mob.m_5448_() == null && this.mob.m_20096_()
                    && this.mob.f_19796_.m_188503_(this.m_183277_(this.mob.onVentRock() ? 120 : 360)) == 0;
        }

        @Override
        public void m_8056_() {                                 // start
            this.timer = this.m_183277_(50 + this.mob.f_19796_.m_188503_(60));
            this.mob.m_21573_().m_26573_();
            this.mob.setForaging(true);
            if (this.mob.onVentRock()) this.mob.feedingPatch = this.mob.m_20183_();
        }

        @Override
        public boolean m_8045_() {                              // canContinueToUse
            return this.timer > 0 && this.mob.m_5448_() == null;
        }

        @Override
        public void m_8037_() {                                 // tick
            this.timer--;
        }

        @Override
        public void m_8041_() {                                 // stop
            this.mob.setForaging(false);
        }
    }
}
