package bons.spaceprogram.thirdkind;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fluids.FluidType;

/** The Bellback Leviathan: a sea mount, our own since 2.6.10 (2.5.0-2.6.8 it extended Ice and Fire's EntityHippocampus and
 *  needed that mod). Same behaviour as there, with numbers from Ice and Fire 2.1.13 at its default swim speed (1.0, the
 *  pack's setting): swims with its own move control (amphibious navigation), heads for water when wild and stranded,
 *  wanders on land, breeds with prismarine crystals, is tempted by kelp and prismarine; kelp heals 5 and an untamed one
 *  may accept the feeder (1 in 3); the owner sits it with a stick, opens its inventory sneaking with an empty hand and
 *  rides it saddled. Ridden: forward at the rider's look, jump rises (or jumps on land), the descend key sinks; the rider
 *  breathes under water. Never drowns, water does not push it. 2.7.0's wild pods on Europa (WildLife) are unchanged. */
public final class Bellback extends XenoMount {
    public static final Action ANIMATION_SPEAK = new Action("speak", 15);
    private static final Action[] ACTIONS = {ANIMATION_SPEAK};
    private static final float SWIM_SPEED = 1F;   // Ice and Fire's "Hippocampus Swim Speed Modifier" (1.0 on both instances)
    /** 0 in water .. 20 on land (the seat sinks with it; the rigs' land pose). */
    public float onLandProgress;

    public Bellback(EntityType<? extends Bellback> type, Level level) {
        super(type, level);
        m_21441_(BlockPathTypes.WATER, 0F);
        f_21342_ = new SwimControl(this);
        m_274367_(1F);
    }

    @Override
    protected String rigId() {
        return "bellback";
    }

    @Override
    protected Action[] actions() {
        return ACTIONS;
    }

    @Override
    protected Action speakAction() {
        return ANIMATION_SPEAK;
    }

    @Override
    protected PathNavigation m_6037_(Level level) {
        return new AmphibiousPathNavigation(this, level);
    }

    @Override
    protected void m_8099_() {
        // 2.6.10: breeding above the water-seeking and wandering goals (vanilla animals' order). Ice and Fire put it last,
        // so the 15 %-a-check water target (and the stroll on land) kept taking MOVE from it and a pair in love never met.
        f_21345_.m_25352_(0, new FleeLurker(this));   // 2.6.18 (lane herds, A12 g): a wild pod turns away from its predator
        f_21345_.m_25352_(0, new TemptGoal(this, 1.0, Ingredient.m_204132_(MountContent.BELLBACK_TEMPT), false));
        f_21345_.m_25352_(1, new BreedGoal(this, 1.0));
        f_21345_.m_25352_(2, new FindWaterTarget(this));
        f_21345_.m_25352_(3, new GetInWater(this, 1.0));
        f_21345_.m_25352_(4, new LandWander(this, 1.0));
    }

    @Override
    public boolean m_6898_(ItemStack stack) {
        return stack.m_204117_(MountContent.BELLBACK_BREED);
    }

    @Override
    public float m_21692_(BlockPos pos) {
        return m_9236_().m_8055_(pos.m_7495_()).m_60713_(Blocks.f_49990_) ? 10F : m_9236_().m_220419_(pos) - .5F;
    }

    @Override
    public MobType m_6336_() {
        return MobType.f_21644_;
    }

    @Override
    public boolean isPushedByFluid(FluidType type) {
        return false;
    }

    @Override
    public boolean canDrownInFluidType(FluidType type) {
        return false;
    }

    @Override
    public boolean m_6040_() {
        return true;
    }

    @Override
    public int m_213860_() {
        return 2;
    }

    /** 2.7.0: a pod spawns IN the water, which Mob's obstruction rule refuses for anything but a WaterAnimal. */
    @Override
    public boolean m_6914_(LevelReader level) {
        return level.m_45784_(this);
    }

    @Override
    public void m_8107_() {
        super.m_8107_();
        LivingEntity rider = m_6688_();
        if (!m_9236_().f_46443_ && rider != null && f_19797_ % 20 == 0)
            rider.m_7292_(new MobEffectInstance(MobEffects.f_19608_, 30, 0, true, false));
        boolean water = m_20069_();
        if (!water && onLandProgress < 20) onLandProgress++;
        else if (water && onLandProgress > 0) onLandProgress--;
        boolean sit = m_21827_();
        if (sit && sitProgress < 20) sitProgress += .5F;
        else if (!sit && sitProgress > 0) sitProgress -= .5F;
        if (sit && !m_9236_().f_46443_) m_21573_().m_26573_();
    }

    @Override
    protected void m_274498_(Player player, Vec3 input) {
        super.m_274498_(player, input);
        if (m_6109_()) {
            if (isGoingUp()) {
                if (!m_20069_() && m_20096_()) {
                    m_6135_();
                    ForgeHooks.onLivingJump(this);
                } else if (m_20069_()) {
                    m_20256_(m_20184_().m_82520_(0, .04, 0));
                }
            }
            if (isGoingDown() && m_20069_()) m_20256_(m_20184_().m_82520_(0, -.025, 0));
        }
    }

    @Override
    protected float m_245547_(Player player) {
        float speed = (float) m_21133_(Attributes.f_22279_) * .6F;
        return m_20069_() ? speed * SWIM_SPEED : speed * .2F;
    }

    /** In water: no gravity, a light pull towards the input, drag 0.9 (about 17 blocks/s ridden). */
    @Override
    public void m_7023_(Vec3 input) {
        if (m_6109_() && m_20069_()) {
            m_19920_(.1F, input);
            m_6478_(MoverType.SELF, m_20184_());
            m_20256_(m_20184_().m_82490_(.9));
        } else {
            super.m_7023_(input);
        }
    }

    /** The seat: 0.6 above the feet in water, 0.2 lower on land (rig seat_note). */
    @Override
    protected void m_19956_(Entity passenger, Entity.MoveFunction move) {
        super.m_19956_(passenger, move);
        if (m_20363_(passenger)) {
            f_20883_ = m_146908_();
            m_5618_(passenger.m_146908_());
        }
        passenger.m_6034_(m_20185_(), m_20186_() + .6F - .02 * onLandProgress, m_20189_());
    }

    @Override
    public InteractionResult m_6071_(Player player, InteractionHand hand) {
        ItemStack held = player.m_21120_(hand);
        boolean client = m_9236_().f_46443_;
        if (held.m_204117_(MountContent.BELLBACK_BREED) && m_146764_() == 0 && !m_27593_()) {
            m_21839_(false);
            m_27595_(player);
            m_5496_(bons.spaceprogram.voices.Voices.own(this, SoundEvents.f_11912_), 1F, 1F);
            if (!player.m_7500_()) held.m_41774_(1);
            return InteractionResult.SUCCESS;
        }
        if (held.m_204117_(MountContent.BELLBACK_TREAT)) {
            if (!client) {
                m_5634_(5F);
                m_5496_(bons.spaceprogram.voices.Voices.own(this, SoundEvents.f_11912_), 1F, 1F);
                crumbs(held);
                if (!player.m_7500_()) held.m_41774_(1);
                if (!m_21824_()) {
                    if (f_19796_.m_188503_(3) == 0) tryTame(player);
                    else m_9236_().m_7605_(this, (byte) 6);
                }
            }
            return InteractionResult.m_19078_(client);
        }
        if (m_21830_(player)) {
            if (held.m_150930_(Items.f_42398_)) {
                if (!client) m_21839_(!m_21827_());
                return InteractionResult.m_19078_(client);
            }
            if (held.m_41619_() && player.m_6144_()) {
                openInventory(player);
                return InteractionResult.m_19078_(client);
            }
            if (m_6254_() && !m_6162_() && !player.m_20159_()) {
                ride(player);
                return InteractionResult.m_19078_(client);
            }
        }
        return super.m_6071_(player, hand);
    }

    @Override
    public AgeableMob m_142606_(ServerLevel level, AgeableMob mate) {
        return Strains.inherit(this, mate, MountContent.BELLBACK.get().m_20615_(level));
    }

    @Override
    public boolean m_7848_(Animal other) {
        return other instanceof Bellback && super.m_7848_(other);
    }

    @Nullable
    @Override
    protected SoundEvent m_7515_() {
        return MountContent.BELLBACK_AMBIENT.get();
    }

    @Nullable
    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return MountContent.BELLBACK_HURT.get();
    }

    @Nullable
    @Override
    protected SoundEvent m_5592_() {
        return MountContent.BELLBACK_DEATH.get();
    }

    // ------------------------------------------------------------------ swimming (Ice and Fire's HippoMoveControl)

    static final class SwimControl extends MoveControl {
        private final Bellback b;

        SwimControl(Bellback b) {
            super(b);
            this.b = b;
        }

        /** In water Ice and Fire's swim helper; on land vanilla's MoveControl, as Ice and Fire's land navigator had it.
         *  (Build 3 slowed the land walk by the ridden-on-land factor too: 0.35 x 0.6 x 0.2 set as speed AND forward
         *  input, about 0.08 blocks/s, so a wild Bellback on land never reached water and a pair never met to breed.) */
        @Override
        public void m_8126_() {
            if (!b.m_20069_()) {
                super.m_8126_();
                return;
            }
            b.m_20256_(b.m_20184_().m_82520_(0, .005, 0));
            if (f_24981_ == MoveControl.Operation.MOVE_TO && !b.m_21573_().m_26571_()) {
                double dx = f_24975_ - b.m_20185_(), dy = f_24976_ - b.m_20186_(), dz = f_24977_ - b.m_20189_();
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (distance < 1.0E-5F) {
                    b.m_7910_(0F);
                    return;
                }
                dy /= distance;
                float yaw = (float) (Mth.m_14136_(dz, dx) * (180F / Math.PI)) - 90F;
                b.m_146922_(m_24991_(b.m_146908_(), yaw, 90F));
                b.f_20883_ = b.m_146908_();
                float max = (float) (f_24978_ * b.m_21133_(Attributes.f_22279_)) * .6F * SWIM_SPEED;
                b.m_7910_(Mth.m_14179_(.125F, b.m_6113_(), max));
                b.m_20256_(b.m_20184_().m_82520_(0, b.m_6113_() * dy * .1, 0));
            } else {
                b.m_7910_(0F);
            }
        }
    }

    // ------------------------------------------------------------------ goals (Ice and Fire's aquatic AI)

    /** A12 g (2.6.18, space sweep 7 lane herds, FA-25): a wild Bellback turns away from a Hollow Lurker within 12 blocks (the
     *  Lurker hunts wild Bellbacks now, rarely): it swims 12 blocks away from it, water permitting. One box query a second;
     *  a tame one keeps to its owner. */
    static final class FleeLurker extends Goal {
        private final Bellback b;
        private int next, look;

        FleeLurker(Bellback b) {
            this.b = b;
            m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        /** The nearest Hollow Lurker within 16 blocks, or null (one box query). T6 follow-up: it keeps 16 blocks from a
         *  Lurker (was: it fled one within 12 and then drifted back into its reach: T6-H arm C 15.3 at 3 s, 11.6 at 5 s). */
        private LivingEntity lurker() {
            LivingEntity best = null;
            double d = 256;
            for (LivingEntity e : b.m_9236_().m_6443_(LivingEntity.class, b.m_20191_().m_82400_(16),
                    x -> x.m_6084_() && WildLife.is(x, XenoMod.ID + ":hollow_lurker"))) {
                double ed = e.m_20280_(b);
                if (ed <= d) {
                    d = ed;
                    best = e;
                }
            }
            return best;
        }

        /** Where to swim: 12 blocks straight away from the Lurker, or the longest open water near that way. */
        private Vec3 fleeTo(LivingEntity l) {
            Vec3 away = b.m_20182_().m_82546_(l.m_20182_()).m_82541_().m_82490_(12);
            Vec3 to = b.m_20182_().m_82549_(away);
            BlockPos p = BlockPos.m_274561_(to.f_82479_, to.f_82480_, to.f_82481_);
            if (!b.m_9236_().m_46749_(p) || !b.m_9236_().m_6425_(p).m_205070_(FluidTags.f_13131_)) {
                // T6 follow-up (2.6.18): no open water 12 straight away: the longest run of water up to 12 blocks within 60
                // degrees of straight away (T6-F: it swam into the near wall of its tank and the gap closed to 10.8)
                to = openWater(l.m_20182_());
            }
            return to;
        }

        @Override
        public boolean m_8036_() {
            if (b.m_21824_() || b.m_20160_() || !WildConfig.behaviour() || --next > 0) return false;
            next = 20;
            LivingEntity l = lurker();
            if (l == null) return false;
            Vec3 to = fleeTo(l);
            return b.m_21573_().m_26519_(to.f_82479_, to.f_82480_, to.f_82481_, 1.4);
        }

        @Override
        public void m_8056_() {
            look = 20;
        }

        /** The farthest water, in blocks up to 12, along straight away from the Lurker and 30 / 60 degrees either side of it
         *  (water at the Bellback's depth, loaded only; at most 60 block reads); straight away along the surface when none. */
        private Vec3 openWater(Vec3 from) {
            Vec3 a = b.m_20182_().m_82546_(from);
            double base = Math.atan2(a.f_82481_, a.f_82479_), y = b.m_20186_();
            Vec3 best = null;
            int bestRun = 0;
            for (int k : new int[] {0, 1, -1, 2, -2}) {
                double ang = base + k * Math.PI / 6;
                int run = 0;
                for (int d = 1; d <= 12; d++) {
                    BlockPos q = BlockPos.m_274561_(b.m_20185_() + Math.cos(ang) * d, y, b.m_20189_() + Math.sin(ang) * d);
                    if (!b.m_9236_().m_46749_(q) || !b.m_9236_().m_6425_(q).m_205070_(FluidTags.f_13131_)) break;
                    run = d;
                }
                if (run > bestRun) {
                    bestRun = run;
                    best = new Vec3(b.m_20185_() + Math.cos(ang) * run, y, b.m_20189_() + Math.sin(ang) * run);
                }
            }
            if (best != null && bestRun >= 3) return best;
            Vec3 away = a.m_82541_().m_82490_(12);
            return b.m_20182_().m_82549_(new Vec3(away.f_82479_, 0, away.f_82481_));
        }

        /** T6-K (2.6.18): the flight holds its MOVE while a Lurker is still within 16, looked at once a second: when its swim
         *  ends it swims on, or hangs where it is when there is no farther water (was: the goal ended with its path, and
         *  FindWaterTarget, which fires the moment a path is within 1.7 blocks of its end, sent it on a random swim within 10
         *  blocks, as often as not back toward the Lurker: T6-J arm BL 15.9 at 3 s, 12.2 at 5 s, the Lurker standing). */
        @Override
        public boolean m_8045_() {
            if (b.m_21824_() || b.m_20160_() || !WildConfig.behaviour()) return false;
            if (--look > 0) return true;
            look = 20;
            LivingEntity l = lurker();
            if (l == null) return false;
            if (b.m_21573_().m_26571_()) {
                Vec3 to = fleeTo(l);
                if (b.m_20238_(to) > 4) b.m_21573_().m_26519_(to.f_82479_, to.f_82480_, to.f_82481_, 1.4);
            }
            return true;
        }
    }

    /** In water: now and then (15 % of checks, or near the end of its path) swim to another water block within 10. */
    static final class FindWaterTarget extends Goal {
        private final Bellback b;

        FindWaterTarget(Bellback b) {
            this.b = b;
            m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean m_8036_() {
            if (!b.m_20069_() || b.m_20159_() || b.m_20160_() || b.m_21827_()) return false;
            Path path = b.m_21573_().m_26570_();
            Node end = path == null ? null : path.m_77395_();
            if (b.m_217043_().m_188501_() < .15F || end != null && b.m_20275_(end.f_77271_, end.f_77272_, end.f_77273_) < 3) {
                b.m_21573_().m_26573_();
                BlockPos target = target();
                if (target != null) {
                    b.m_21573_().m_26519_(target.m_123341_(), target.m_123342_(), target.m_123343_(), 1.0);
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean m_8045_() {
            return false;
        }

        @Nullable
        private BlockPos target() {
            LivingEntity attacker = b.m_5448_();
            if (attacker != null && attacker.m_6084_()) return attacker.m_20183_();
            BlockPos here = BlockPos.m_274561_(b.m_146903_(), b.m_20191_().f_82289_, b.m_146907_());
            for (int i = 0; i < 10; i++) {
                BlockPos p = here.m_7918_(b.m_217043_().m_188503_(20) - 10, b.m_217043_().m_188503_(6) - 3, b.m_217043_().m_188503_(20) - 10);
                if (b.m_9236_().m_8055_(p).m_60713_(Blocks.f_49990_)) return p;
            }
            return null;
        }
    }

    /** On land, wild and not ridden: head for a water block within 10. */
    static final class GetInWater extends Goal {
        private final Bellback b;
        private final double speed;
        private double x, y, z;

        GetInWater(Bellback b, double speed) {
            this.b = b;
            this.speed = speed;
            m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean m_8036_() {
            if (b.m_20160_() || b.m_21824_() || b.m_20069_()) return false;
            LivingEntity attacker = b.m_5448_();
            if (attacker != null && !attacker.m_20069_()) return false;
            BlockPos here = BlockPos.m_274561_(b.m_146903_(), b.m_20191_().f_82289_, b.m_146907_());
            for (int i = 0; i < 10; i++) {
                BlockPos p = here.m_7918_(b.m_217043_().m_188503_(20) - 10, b.m_217043_().m_188503_(6) - 3, b.m_217043_().m_188503_(20) - 10);
                if (wideWater(b.m_9236_(), p)) {
                    x = p.m_123341_();
                    y = p.m_123342_();
                    z = p.m_123343_();
                    return true;
                }
            }
            return false;
        }

        /** Water with water on all eight sides: a 2.2-wide Bellback centred there is over water all round and drops in.
         *  Ice and Fire took any water block; one on a pond's edge left the Bellback standing on the rim, never in the
         *  water, and the path counted as done (2.6.10 rig run 3: a stranded Bellback beside a 3 x 3 pool). Fluid-based,
         *  so seagrass, kelp and waterlogged blocks count as water. */
        static boolean wideWater(Level level, BlockPos p) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    if (!level.m_6425_(p.m_7918_(dx, 0, dz)).m_205070_(FluidTags.f_13131_)) return false;
            return true;
        }

        @Override
        public boolean m_8045_() {
            return !b.m_21573_().m_26571_();
        }

        @Override
        public void m_8056_() {
            b.m_21573_().m_26519_(x, y, z, speed);
        }
    }

    /** On land: an ordinary stroll, unless it sits. */
    static final class LandWander extends RandomStrollGoal {
        private final Bellback b;

        LandWander(Bellback b, double speed) {
            super(b, speed);
            this.b = b;
        }

        @Override
        public boolean m_8036_() {
            return !b.m_21827_() && !b.m_20069_() && super.m_8036_();
        }

        @Override
        public boolean m_8045_() {
            return !b.m_21827_() && !b.m_20069_() && super.m_8045_();
        }
    }
}
