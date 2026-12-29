package bons.spaceprogram.darkearth;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Grovewalker: Dark Earth's colossus, a 22-block wader with a grove on its back (authored at one third, drawn at 3x).
 * It wades the Mirror Fens on the bottom (fluids do not lift or slow it; it never drowns), grazes fen weed with its
 * head in the water (the special clip), folds down to rest for a minute or two now and then, looks at players from
 * far off, and never attacks: hurt, it startles and walks away. It does not breed or despawn. Its hitbox covers the
 * legs (3.5 x 9 blocks: players reach them, and the canopy it passes stops it less); the culling box covers the grove.
 */
public class Grovewalker extends DarkEarthAnimal {
    public static final Clips CLIPS = new Clips("grovewalker", 0.833, 3.166, 2.0, 6.4, 4.0);
    static final ResourceKey<Biome> FENS = ResourceKey.m_135785_(Registries.f_256952_, DarkEarthLife.id("dark_earth_mirror_fens"));

    public Grovewalker(EntityType<? extends Grovewalker> type, Level level) {
        super(type, level, CLIPS);
        this.m_274367_(2.5F);                                   // setMaxUpStep: banks and islets
        this.m_21441_(BlockPathTypes.WATER, 0.0F);               // setPathfindingMalus: it wades
        this.m_21441_(BlockPathTypes.WATER_BORDER, 0.0F);
        this.m_21530_();                                         // setPersistenceRequired
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 400.0D).m_22268_(Attributes.f_22284_, 6.0D)
                .m_22268_(Attributes.f_22279_, 0.14D).m_22268_(Attributes.f_22278_, 1.0D).m_22268_(Attributes.f_22277_, 48.0D);
    }

    @Override
    float babyChance() {
        return 0.0F;
    }

    @Override
    protected void m_8099_() {                                  // registerGoals
        this.f_21345_.m_25352_(1, new WalkAwayGoal(this));
        this.f_21345_.m_25352_(3, new SpecialGoal(this, 300, 120, 240));       // graze: one or two 6 s clips
        this.f_21345_.m_25352_(4, new RestGoal(this, 6000, 1200, 2400));
        this.f_21345_.m_25352_(5, new WadeGoal(this));
        this.f_21345_.m_25352_(6, new LookAtPlayerGoal(this, Player.class, 24.0F, 0.01F));
        this.f_21345_.m_25352_(7, new RandomLookAroundGoal(this));
    }

    // ------------------------------------------------------------------ a giant's physics
    @Override
    public boolean m_6129_() {                                  // isAffectedByFluids: walks the fen floor
        return false;
    }

    @Override
    public boolean m_6063_() {                                  // isPushedByFluid
        return false;
    }

    @Override
    public boolean m_6094_() {                                  // isPushable
        return false;
    }

    @Override
    public boolean m_6040_() {                                  // canBreatheUnderwater
        return true;
    }

    @Override
    public int m_8085_() {                                      // getMaxHeadYRot
        return 40;
    }

    @Override
    public int m_21529_() {                                     // getHeadRotSpeed
        return 3;
    }

    /** The grove reaches 22 blocks up and the head and tail 7 blocks out. */
    @Override
    public AABB m_6921_() {                                     // getBoundingBoxForCulling
        AABB box = this.m_20191_();
        return new AABB(box.f_82288_ - 7.0D, box.f_82289_, box.f_82290_ - 7.0D, box.f_82291_ + 7.0D, box.f_82289_ + 23.0D, box.f_82293_ + 7.0D);
    }

    // ------------------------------------------------------------------ no breeding
    @Override
    public boolean m_6898_(ItemStack stack) {                  // isFood
        return false;
    }

    @Override
    public AgeableMob m_142606_(ServerLevel level, AgeableMob partner) {
        return null;
    }

    @Override
    public InteractionResult m_6071_(Player player, InteractionHand hand) {   // mobInteract: a slow blink and a call
        if (player.m_21120_(hand).m_41619_() && !this.m_21224_()) {
            if (!this.m_9236_().m_5776_()) {
                act("interact");
                this.m_5496_(DarkEarthLife.GROVEWALKER_AMBIENT, 1.2F, 1.0F);
            }
            return InteractionResult.m_19078_(this.m_9236_().m_5776_());   // sidedSuccess
        }
        return super.m_6071_(player, hand);
    }

    @Override
    public boolean m_6469_(DamageSource source, float amount) {   // hurt: startles, then walks away
        boolean hit = super.m_6469_(source, amount);
        if (hit && !this.m_9236_().m_5776_() && this.m_6084_()) {
            if (mode() != NORMAL) {
                setMode(NORMAL, 0);
            }
            act("startle");
        }
        return hit;
    }

    // ------------------------------------------------------------------ sounds
    @Override
    protected SoundEvent m_7515_() {
        return DarkEarthLife.GROVEWALKER_AMBIENT;
    }

    @Override
    public int m_8100_() {
        return 600;
    }

    @Override
    protected float m_6121_() {                                 // getSoundVolume
        return 2.0F;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return DarkEarthLife.GROVEWALKER_HURT;
    }

    @Override
    protected SoundEvent m_5592_() {
        return DarkEarthLife.GROVEWALKER_DEATH;
    }

    @Override
    protected void m_7355_(BlockPos pos, BlockState state) {    // a footfall about every 1.2 s of walking
        this.m_5496_(DarkEarthLife.GROVEWALKER_STEP, 0.7F, 1.0F);
    }

    // ------------------------------------------------------------------ goals
    /** Wades to a spot 16-48 blocks off that is fens with at most 4 blocks of water, now and then. */
    static final class WadeGoal extends Goal {
        final Grovewalker mob;
        BlockPos target;

        WadeGoal(Grovewalker mob) {
            this.mob = mob;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean m_8036_() {
            if (mob.mode() != NORMAL || mob.f_19796_.m_188503_(this.m_183277_(400)) != 0) {
                return false;
            }
            target = pick();
            return target != null;
        }

        private BlockPos pick() {
            Level level = mob.m_9236_();
            BlockPos here = mob.m_20183_();
            for (int i = 0; i < 10; i++) {
                double a = mob.f_19796_.m_188500_() * Math.PI * 2.0;
                double r = 16.0 + mob.f_19796_.m_188500_() * 32.0;
                int x = here.m_123341_() + (int) Math.round(Math.cos(a) * r);
                int z = here.m_123343_() + (int) Math.round(Math.sin(a) * r);
                if (!level.m_151577_(x, z)) {                    // hasChunkAt(block x, block z)
                    continue;
                }
                int y = level.m_6924_(Heightmap.Types.OCEAN_FLOOR, x, z);
                if (y < 59 || y > 90) {                          // at most 4 blocks of water, no heights
                    continue;
                }
                BlockPos p = new BlockPos(x, y, z);
                if (level.m_204166_(p).m_203565_(FENS)) {
                    return p;
                }
            }
            return null;
        }

        @Override
        public void m_8056_() {
            mob.m_21573_().m_26519_(target.m_123341_() + 0.5, target.m_123342_(), target.m_123343_() + 0.5, 1.0D);
        }

        @Override
        public boolean m_8045_() {
            return !mob.m_21573_().m_26571_() && mob.mode() == NORMAL && mob.m_21188_() == null;
        }

        @Override
        public void m_8041_() {
            mob.m_21573_().m_26573_();
        }
    }

    /** Hurt: walks 24 blocks away from whoever hurt it, at its run, for up to 10 s. */
    static final class WalkAwayGoal extends Goal {
        final Grovewalker mob;
        int ticks;

        WalkAwayGoal(Grovewalker mob) {
            this.mob = mob;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean m_8036_() {
            LivingEntity a = mob.m_21188_();
            return a != null && mob.f_19797_ - mob.m_21213_() < 40;
        }

        @Override
        public void m_8056_() {
            LivingEntity a = mob.m_21188_();
            ticks = this.m_183277_(200);
            if (a == null) {
                return;
            }
            Vec3 away = mob.m_20182_().m_82546_(a.m_20182_());
            away = new Vec3(away.f_82479_, 0.0, away.f_82481_);
            if (away.m_82556_() < 1.0E-4) {
                away = new Vec3(1.0, 0.0, 0.0);
            }
            Vec3 to = mob.m_20182_().m_82549_(away.m_82541_().m_82490_(24.0));
            mob.m_21573_().m_26519_(to.f_82479_, to.f_82480_, to.f_82481_, 1.8D);
        }

        @Override
        public boolean m_8045_() {
            return --ticks > 0 && !mob.m_21573_().m_26571_();
        }

        @Override
        public void m_8041_() {
            mob.m_21573_().m_26573_();
        }
    }
}
