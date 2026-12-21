package bons.spaceprogram.darkearth;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Lumehorn: Dark Earth's herd grazer, a slender antelope-deer whose fern-crozier antler-fronds glow. Herds of 4-7 graze
 * the Duskmeadow (graze = the special clip), keep together, lie down now and then (more at night), shy from a hunting
 * Gloamstalker and from a player running at them (walk up slowly, or crouch, and they stay), and breed on glow berries.
 * A wild herd slowly bears calves of its own (one now and then while it has fewer than eight in 24 blocks), so the
 * Gloamstalkers' kills are made up without anyone's help.
 */
public class Lumehorn extends DarkEarthAnimal {
    public static final Clips CLIPS = new Clips("lumehorn", 0.71, 3.93, 2.2, 6.0, 3.0);
    private int greetCooldown;
    private int calfCheck;

    public Lumehorn(EntityType<? extends Lumehorn> type, Level level) {
        super(type, level, CLIPS);
        this.m_274367_(1.0F);                                   // setMaxUpStep
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 14.0D).m_22268_(Attributes.f_22279_, 0.2D)
                .m_22268_(Attributes.f_22277_, 24.0D);
    }

    @Override
    protected void m_8099_() {                                  // registerGoals
        this.f_21345_.m_25352_(0, new FloatGoal(this));
        this.f_21345_.m_25352_(1, new PanicGoal(this, 1.6D));
        this.f_21345_.m_25352_(2, new AvoidEntityGoal<>(this, Gloamstalker.class,
                e -> e instanceof Gloamstalker g && (g.rushing() || g.m_20280_(this) < 36.0D), 14.0F, 1.0D, 1.6D, e -> true));
        this.f_21345_.m_25352_(2, new AvoidEntityGoal<>(this, Player.class,
                e -> e.m_20142_() && !e.m_6047_(), 9.0F, 1.0D, 1.5D, e -> !((Player) e).m_7500_() && !e.m_5833_()));
        this.f_21345_.m_25352_(3, new BreedGoal(this, 1.0D));
        this.f_21345_.m_25352_(4, new TemptGoal(this, 0.8D, Ingredient.m_43929_(Items.f_151079_), false));
        this.f_21345_.m_25352_(5, new FollowParentGoal(this, 0.9D));
        this.f_21345_.m_25352_(6, new GroupGoal<>(this, Lumehorn.class, 24.0D, 9.0D, 0.75D));
        this.f_21345_.m_25352_(7, new SpecialGoal(this, 240, 80, 160));       // graze: one to two loops of the clip
        this.f_21345_.m_25352_(7, new RestGoal(this, 1800, 600, 1600));
        this.f_21345_.m_25352_(8, new WaterAvoidingRandomStrollGoal(this, 0.65D));
        this.f_21345_.m_25352_(9, new LookAtPlayerGoal(this, Player.class, 6.0F));
        this.f_21345_.m_25352_(10, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean m_6898_(ItemStack stack) {                  // isFood
        return stack.m_150930_(Items.f_151079_);               // glow berries
    }

    @Override
    public AgeableMob m_142606_(ServerLevel level, AgeableMob partner) {   // getBreedOffspring
        Lumehorn calf = DarkEarthLife.LUMEHORN.m_20615_(level);
        if (calf != null) {
            int pattern = this.m_217043_().m_188499_() ? variant()
                    : partner instanceof Lumehorn other ? other.variant() : variant();
            calf.setVariant(pattern);
        }
        return calf;
    }

    @Override
    public InteractionResult m_6071_(Player player, InteractionHand hand) {   // mobInteract
        ItemStack held = player.m_21120_(hand);
        boolean food = m_6898_(held);
        InteractionResult result = super.m_6071_(player, hand);
        if (!this.m_9236_().m_5776_()) {
            if (food && result.m_19077_()) {                      // consumesAction
                act("happy");
            } else if (held.m_41619_() && !this.m_21224_()) {
                act("interact");                                 // sniffs the offered hand
                return InteractionResult.SUCCESS;
            }
        } else if (held.m_41619_()) {
            return InteractionResult.SUCCESS;
        }
        return result;
    }

    @Override
    public void m_8107_() {                                     // aiStep
        super.m_8107_();
        if (this.m_9236_().m_5776_() || !this.m_6084_()) {
            return;
        }
        if (greetCooldown > 0) {
            greetCooldown--;
        } else if ((this.f_19797_ + this.m_19879_()) % 20 == 0 && mode() == NORMAL && !this.m_6162_()) {
            // a crouching player close by gets a greeting (head low, a soft call), at most once a minute
            Player near = this.m_9236_().m_45930_(this, 4.0D);
            if (near != null && near.m_6047_() && !near.m_5833_()) {
                act("greet");
                greetCooldown = 1200;
            }
        }
        if (++calfCheck >= 200) {
            calfCheck = this.m_217043_().m_188503_(20);
            maybeBearCalf();
        }
    }

    /** Wild recruitment: an adult in a herd of 2-7 (24 blocks) bears a calf about once per 10 minutes of herd life. */
    private void maybeBearCalf() {
        if (this.m_6162_() || this.m_146764_() != 0 || this.m_27593_() || !DarkEarth.is(this.m_9236_())
                || this.m_217043_().m_188503_(60) != 0) {
            return;
        }
        List<Lumehorn> herd = this.m_9236_().m_6443_(Lumehorn.class, this.m_20191_().m_82400_(24.0D), o -> o.m_6084_());
        int adults = 0;
        for (Lumehorn o : herd) {
            if (!o.m_6162_()) {
                adults++;
            }
        }
        if (adults < 2 || herd.size() >= 8) {
            return;
        }
        Lumehorn calf = DarkEarthLife.LUMEHORN.m_20615_(this.m_9236_());
        if (calf == null) {
            return;
        }
        calf.m_146762_(-24000);                                  // setAge: a calf for 20 minutes
        calf.setVariant(this.m_217043_().m_188501_() < 0.8F ? variant() : this.m_217043_().m_188503_(PATTERNS));
        calf.m_7678_(this.m_20185_(), this.m_20186_(), this.m_20189_(), this.m_146908_(), 0.0F);
        this.m_9236_().m_7967_(calf);
        this.m_146762_(6000);                                    // the mother's five-minute pause, as after breeding
        act("happy");
        DarkEarth.LOG.debug("[dark earth] calf: a herd of {} bore a calf at {} {} {}", herd.size(), (int) this.m_20185_(),
                (int) this.m_20186_(), (int) this.m_20189_());
    }

    @Override
    public boolean m_6469_(DamageSource source, float amount) {   // hurt
        boolean hit = super.m_6469_(source, amount);
        if (hit && !this.m_9236_().m_5776_() && this.m_6084_()) {
            if (mode() != NORMAL) {
                setMode(NORMAL, 0);
            }
            act("hurt");
        }
        return hit;
    }

    @Override
    public void m_6667_(DamageSource source) {                 // die: a Gloamstalker that made the kill is fed
        super.m_6667_(source);
        if (!this.m_9236_().m_5776_() && source.m_7639_() instanceof Gloamstalker hunter) {
            hunter.fed();
            DarkEarth.LOG.debug("[dark earth] hunt: a Gloamstalker took a Lumehorn at {} {} {}", (int) this.m_20185_(),
                    (int) this.m_20186_(), (int) this.m_20189_());
        }
    }

    @Override
    protected SoundEvent m_7515_() {
        return DarkEarthLife.LUMEHORN_AMBIENT;
    }

    @Override
    public int m_8100_() {                                      // getAmbientSoundInterval
        return 240;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return DarkEarthLife.LUMEHORN_HURT;
    }

    @Override
    protected SoundEvent m_5592_() {
        return DarkEarthLife.LUMEHORN_DEATH;
    }

    @Override
    protected void m_7355_(BlockPos pos, BlockState state) {    // playStepSound
        this.m_5496_(DarkEarthLife.LUMEHORN_STEP, 0.15F, 1.0F);
    }

    /** True when this is a herd animal a hungry hunter may take (adults only: the calves are the herd's future). */
    boolean prey() {
        return this.m_6084_() && !this.m_6162_();
    }

    static boolean isPrey(LivingEntity e) {
        return e instanceof Lumehorn l && l.prey();
    }
}
