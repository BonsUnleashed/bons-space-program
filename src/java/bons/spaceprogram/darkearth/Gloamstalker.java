package bons.spaceprogram.darkearth;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Gloamstalker: Dark Earth's pack hunter (2-3 in the Lantern Wood), a lithe feline-canine with luminous stripes. It
 * hunts only Lumehorns, and only when hungry: about once per 15 minutes per pack (a kill feeds every packmate within
 * 24 blocks), creeping up in the stalk (the special clip, up to a minute) and rushing from 7 blocks (up to 20 s; a lost
 * chase means three minutes' rest). Neutral to players: it fights back when hit (its packmates join in) and calms down
 * 15 s later. Breeds on mutton; never tamed.
 */
public class Gloamstalker extends DarkEarthAnimal {
    public static final Clips CLIPS = new Clips("gloamstalker", 0.88, 4.13, 2.4, 6.0, 3.6);
    static final int HUNGRY = 18000;
    private int hunger;
    private int angerTick;
    private int chaseTicks;
    private int stalkTicks;

    public Gloamstalker(EntityType<? extends Gloamstalker> type, Level level) {
        super(type, level, CLIPS);
        this.m_274367_(1.0F);                                   // setMaxUpStep
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 18.0D).m_22268_(Attributes.f_22279_, 0.25D)
                .m_22268_(Attributes.f_22281_, 4.0D).m_22268_(Attributes.f_22277_, 32.0D);
    }

    @Override
    protected void m_8099_() {                                  // registerGoals
        this.f_21345_.m_25352_(0, new FloatGoal(this));
        this.f_21345_.m_25352_(2, new StalkGoal(this));
        this.f_21345_.m_25352_(3, new MeleeAttackGoal(this, 1.4D, true));
        this.f_21345_.m_25352_(4, new BreedGoal(this, 1.0D));
        this.f_21345_.m_25352_(5, new TemptGoal(this, 0.9D, Ingredient.m_43929_(Items.f_42658_), false));
        this.f_21345_.m_25352_(6, new FollowParentGoal(this, 1.0D));
        this.f_21345_.m_25352_(7, new GroupGoal<>(this, Gloamstalker.class, 24.0D, 10.0D, 0.8D));
        this.f_21345_.m_25352_(8, new RestGoal(this, 1400, 600, 2000));
        this.f_21345_.m_25352_(9, new WaterAvoidingRandomStrollGoal(this, 0.6D));
        this.f_21345_.m_25352_(10, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.f_21345_.m_25352_(11, new RandomLookAroundGoal(this));
        this.f_21346_.m_25352_(1, new HurtByTargetGoal(this).m_26044_());   // setAlertOthers(): the pack joins in
        this.f_21346_.m_25352_(2, new NearestAttackableTargetGoal<>(this, Lumehorn.class, 20, true, false,
                e -> this.hungry() && Lumehorn.isPrey(e)));
    }

    boolean hungry() {
        return this.hunger >= HUNGRY && !this.m_6162_();
    }

    /** A kill (this hunter's or a packmate's) feeds the whole pack. */
    void fed() {
        for (Gloamstalker mate : this.m_9236_().m_6443_(Gloamstalker.class, this.m_20191_().m_82400_(24.0D), o -> o.m_6084_())) {
            mate.hunger = 0;
            if (mate.m_5448_() instanceof Lumehorn) {
                mate.m_6710_(null);
            }
        }
        act("happy");
    }

    /** True while running a target down (not creeping): Lumehorns notice this, not the stalk. */
    boolean rushing() {
        return this.m_5448_() != null && mode() != SPECIAL;
    }

    @Override
    public SpawnGroupData m_6518_(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data, CompoundTag tag) {
        this.hunger = this.m_217043_().m_188503_(HUNGRY + 6000);
        return super.m_6518_(level, difficulty, reason, data, tag);
    }

    @Override
    public void m_7380_(CompoundTag tag) {
        super.m_7380_(tag);
        tag.m_128405_("Hunger", this.hunger);
    }

    @Override
    public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
        this.hunger = tag.m_128451_("Hunger");
    }

    @Override
    public void m_8107_() {                                     // aiStep
        super.m_8107_();
        if (this.m_9236_().m_5776_()) {
            return;
        }
        if (this.hunger < HUNGRY + 24000) {
            this.hunger++;
        }
        LivingEntity target = this.m_5448_();
        if (target instanceof Lumehorn) {
            // census 2: a 30 s budget that also counted the creep ran out before most rushes began (26 hunters, no kill
            // in 20 minutes); the creep and the rush now have budgets of their own
            if (mode() == SPECIAL) {
                if (++this.stalkTicks > 1200) {                  // a minute of creeping without getting close
                    this.hunger = HUNGRY - 2400;
                    stopTargets();
                }
            } else if (++this.chaseTicks > 400) {                // 20 s of running it down: a lost chase, three minutes off
                this.hunger = HUNGRY - 3600;
                stopTargets();
            }
        } else {
            this.chaseTicks = 0;
            this.stalkTicks = 0;
            if (target != null && this.f_19797_ - this.angerTick > 300) {
                stopTargets();                                   // calm down 15 s after the last provocation
            }
        }
    }

    /** Ends the running target goals as well (they would set the target again next tick; see Ventcrawler L6-07). */
    private void stopTargets() {
        this.f_21346_.m_25386_().forEach(WrappedGoal::m_8041_);  // targetSelector.getRunningGoals().forEach(stop)
        this.m_6710_(null);
        this.chaseTicks = 0;
        this.stalkTicks = 0;
    }

    @Override
    public void m_6710_(LivingEntity target) {                  // setTarget
        if (target != null && target != this.m_5448_() && !(target instanceof Lumehorn)) {
            this.angerTick = this.f_19797_;
        }
        super.m_6710_(target);
    }

    @Override
    public boolean m_6469_(DamageSource source, float amount) {   // hurt
        boolean hit = super.m_6469_(source, amount);
        if (hit && !this.m_9236_().m_5776_() && this.m_6084_()) {
            this.angerTick = this.f_19797_;
            if (mode() != NORMAL) {
                setMode(NORMAL, 0);
            }
            act("hurt");
        }
        return hit;
    }

    @Override
    public boolean m_7327_(Entity target) {                     // doHurtTarget
        boolean hit = super.m_7327_(target);
        if (hit) {
            act("attack");
        }
        return hit;
    }

    @Override
    public boolean m_6898_(ItemStack stack) {                  // isFood
        return stack.m_150930_(Items.f_42658_);                // mutton
    }

    @Override
    public AgeableMob m_142606_(ServerLevel level, AgeableMob partner) {
        Gloamstalker cub = DarkEarthLife.GLOAMSTALKER.m_20615_(level);
        if (cub != null) {
            cub.setVariant(this.m_217043_().m_188499_() ? variant() : partner instanceof Gloamstalker other ? other.variant() : variant());
        }
        return cub;
    }

    @Override
    protected SoundEvent m_7515_() {
        return this.m_5448_() != null ? DarkEarthLife.GLOAMSTALKER_GROWL : DarkEarthLife.GLOAMSTALKER_AMBIENT;
    }

    @Override
    public int m_8100_() {
        return 300;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return DarkEarthLife.GLOAMSTALKER_HURT;
    }

    @Override
    protected SoundEvent m_5592_() {
        return DarkEarthLife.GLOAMSTALKER_DEATH;
    }

    @Override
    protected void m_7355_(BlockPos pos, BlockState state) {
        this.m_5496_(DarkEarthLife.GLOAMSTALKER_STEP, 0.12F, 1.0F);
    }

    /** The stalk: creep toward the chosen Lumehorn in the special clip until 7 blocks off, then the rush begins
     *  (MeleeAttackGoal). Quiet: no growl while creeping. */
    static final class StalkGoal extends Goal {
        final Gloamstalker mob;
        int ticks;

        StalkGoal(Gloamstalker mob) {
            this.mob = mob;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        private boolean far(LivingEntity t) {
            double d = mob.m_20280_(t);
            return t instanceof Lumehorn && t.m_6084_() && d > 49.0D && d < 1024.0D;
        }

        @Override
        public boolean m_8036_() {
            LivingEntity t = mob.m_5448_();
            return t != null && far(t) && mob.chaseTicks == 0;   // once the rush has begun, no creeping again
        }

        @Override
        public void m_8056_() {
            ticks = 0;
            mob.setMode(SPECIAL, 0);
        }

        @Override
        public boolean m_8045_() {
            LivingEntity t = mob.m_5448_();
            return t != null && far(t);                          // the minute's budget is kept in aiStep
        }

        @Override
        public boolean m_183429_() {                            // requiresUpdateEveryTick
            return true;
        }

        @Override
        public void m_8037_() {
            LivingEntity t = mob.m_5448_();
            if (t == null) {
                return;
            }
            ticks++;
            mob.m_21563_().m_24960_(t, 30.0F, 30.0F);
            if (ticks % 10 == 1) {
                mob.m_21573_().m_5624_(t, 0.4D);                // creep at about the clip's 0.35 blocks/s
            }
        }

        @Override
        public void m_8041_() {
            if (mob.mode() == SPECIAL) {
                mob.setMode(NORMAL, 0);
            }
            mob.m_21573_().m_26573_();
        }
    }
}
