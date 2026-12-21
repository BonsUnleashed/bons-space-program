package bons.spaceprogram.europa;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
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
 * Tidewing: a 5 m gliding filter feeder. It circles an anchor point in wide loops (phantom-style steering without
 * pathfinding), probes the water ahead every 5 ticks and turns harder, shrinks the loop or changes depth when ice,
 * rock or the sea floor is in the way, banks into turns (client-side roll from the yaw rate) and leaves a faint
 * glow trail from its wingtips. Passive: when hurt it speeds up and moves its circle away from the attacker.
 */
public class Tidewing extends WaterAnimal implements GeoEntity {
    private static final RawAnimation GLIDE = RawAnimation.begin().thenLoop("animation.tidewing.glide");
    private static final RawAnimation FLAP = RawAnimation.begin().thenLoop("animation.tidewing.flap");
    private static final RawAnimation STRANDED = RawAnimation.begin().thenLoop("animation.tidewing.stranded");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    Vec3 anchor;
    Vec3 target = Vec3.f_82478_;
    float angle;
    float radius = 10.0F;
    float heightOffset;
    boolean clockwise;
    int reanchorTimer;
    int fleeTimer;
    int blockedTimer;
    /** Client only: banking roll in degrees (positive = right turn). */
    public float roll;
    public float rollO;

    public Tidewing(EntityType<? extends Tidewing> type, Level level) {
        super(type, level);
        this.f_21342_ = new GlideMoveControl(this);            // moveControl
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 30.0D).m_22268_(Attributes.f_22279_, 1.0D).m_22268_(Attributes.f_22284_, 2.0D);
    }

    @Override
    protected PathNavigation m_6037_(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    protected void m_8099_() {
        this.f_21345_.m_25352_(1, new GlideGoal(this));
    }

    boolean water(BlockPos pos) {
        // L6-10 (2.6.12): never load a chunk to look at water (a new circle is probed up to about 37 blocks away): a place
        // that is not loaded counts as no water, so the circle stays inside the loaded world
        return this.m_9236_().m_46749_(pos) && this.m_9236_().m_6425_(pos).m_205070_(FluidTags.f_13131_);
    }

    boolean water(Vec3 v) {
        return this.water(BlockPos.m_274561_(v.f_82479_, v.f_82480_, v.f_82481_));
    }

    boolean openWater(Vec3 c) {
        BlockPos p = BlockPos.m_274561_(c.f_82479_, c.f_82480_, c.f_82481_);
        return this.water(p) && this.water(p.m_6630_(2)) && this.water(p.m_6625_(2)) && this.water(p.m_122030_(3))
                && this.water(p.m_122025_(3)) && this.water(p.m_122020_(3)) && this.water(p.m_122013_(3));
    }

    /** New circle centre 6-18 blocks from `around`, in open water if one of six tries finds it.
     *  2.6.18 (space sweep 7, lane herds, A12 g / FA-34, FA-19): of the open-water tries the first over a vent field (the
     *  europa_vents biome, or tube worms / bacterial mats within 6 below) wins, and one circle in three looks for an open
     *  crack first (water under the open sky within 24: the circle 3 blocks under its surface), where it may breach. */
    void reanchor(Vec3 around) {
        RandomSource r = this.f_19796_;
        Vec3 best = null, open = null;
        boolean life = bons.spaceprogram.thirdkind.WildConfig.behaviour();
        if (life && r.m_188503_(3) == 0) {
            best = this.crack(around);
        }
        for (int i = 0; i < 6 && best == null; i++) {
            double a = r.m_188500_() * Math.PI * 2.0D;
            double d = 6.0D + r.m_188500_() * 12.0D;
            Vec3 c = around.m_82520_(Math.cos(a) * d, (r.m_188500_() - 0.5D) * 6.0D, Math.sin(a) * d);
            if (this.openWater(c)) {
                if (open == null) {
                    open = c;
                }
                if (!life || this.overVents(c)) {
                    best = c;
                }
            }
        }
        if (best == null) {
            best = open;
        }
        this.anchor = best != null ? best : this.m_20182_();
        this.radius = 7.0F + r.m_188501_() * 8.0F;
        this.room = Float.MAX_VALUE;
        if (best == null) {
            this.fit();   // T6-N (2.6.18): no open water found: the circle goes into the water it has
        }
        this.clockwise = r.m_188499_();
        this.heightOffset = 0.0F;
        this.angle = r.m_188501_() * ((float) Math.PI * 2.0F);
        this.reanchorTimer = 300 + r.m_188503_(300);
        this.updateTarget();
    }

    /** T6-N (2.6.18): how far the circle may reach from its anchor (MAX = open water, no limit). */
    float room = Float.MAX_VALUE;

    /** T6-N (2.6.18): in water too small for a circle of 7 to 15 blocks (no open water around it: a tank, a crack, a pocket
     *  under the ice) the circle goes into the water it has: the anchor moves to the middle of the water around the Tidewing
     *  (the mean of the open runs along eight headings) and the radius shrinks to the shortest run from there, less half its
     *  width and half a block. (Before, the anchor stayed on its own place at the wall, most of a 7-15 block circle lay
     *  outside the water, the steering pressed it into the wall and each touch drew a new circle round the same wall: in the
     *  T6-M soak a Tidewing lay against the east wall of its 14-block tank, mostly in its corner, for 200 to 1,200 ticks at a
     *  time, in every arm, 2.6.17 too.) Two passes of eight headings, 16 blocks out at most: up to 256 block reads, and only
     *  where no open water was found. */
    void fit() {
        Vec3 c = this.anchor;
        double mx = 0.0D, mz = 0.0D;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0D;
            int n = this.run(c, Math.cos(a), Math.sin(a));
            mx += Math.cos(a) * n;
            mz += Math.sin(a) * n;
        }
        Vec3 mid = c.m_82520_(mx / 8.0D, 0.0D, mz / 8.0D);
        if (this.water(mid.m_82520_(0.0D, 0.4D, 0.0D))) {
            c = mid;
        }
        int free = 16;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0D;
            free = Math.min(free, this.run(c, Math.cos(a), Math.sin(a)));
        }
        this.anchor = c;
        this.room = Math.max(1.5F, (float) (free - this.m_20205_() / 2.0D - 0.5D));
        this.radius = Math.min(this.radius, this.room);
    }

    /** Whole blocks of water along a heading from c at the body's middle height, up to 16. */
    int run(Vec3 c, double dx, double dz) {
        int n = 0;
        for (int s = 1; s <= 16; s++) {
            if (!this.water(new Vec3(c.f_82479_ + dx * s, c.f_82480_ + 0.4D, c.f_82481_ + dz * s))) {
                break;
            }
            n = s;
        }
        return n;
    }

    /** FA-34: the warm water over a vent field (its biome, or vent life on the floor within 6 below). */
    boolean overVents(Vec3 c) {
        BlockPos p = BlockPos.m_274561_(c.f_82479_, c.f_82480_, c.f_82481_);
        if (!this.m_9236_().m_46749_(p)) {
            return false;
        }
        if (this.m_9236_().m_204166_(p).m_203373_(new net.minecraft.resources.ResourceLocation("bons_space_program", "europa_vents"))) {
            return true;
        }
        for (int dy = 1; dy <= 6; dy++) {
            var id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(this.m_9236_().m_8055_(p.m_6625_(dy)).m_60734_());
            if (id != null && "bons_space_program".equals(id.m_135827_()) && ("tube_worm".equals(id.m_135815_()) || "bacterial_mat".equals(id.m_135815_()))) {
                return true;
            }
        }
        return false;
    }

    /** FA-19: an open crack within 24 (six columns): its top block is water with air above under the open sky, at most 40
     *  over the Tidewing and (T6-O) never under it; the circle goes 3 blocks under that surface. Loaded columns only. */
    Vec3 crack(Vec3 around) {
        RandomSource r = this.f_19796_;
        for (int i = 0; i < 6; i++) {
            double a = r.m_188500_() * Math.PI * 2.0D, d = 4.0D + r.m_188500_() * 20.0D;
            int x = Mth.m_14107_(around.f_82479_ + Math.cos(a) * d), z = Mth.m_14107_(around.f_82481_ + Math.sin(a) * d);
            BlockPos column = new BlockPos(x, Mth.m_14107_(around.f_82480_), z);
            if (!this.m_9236_().m_46749_(column)) {
                continue;
            }
            int top = this.m_9236_().m_6924_(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            BlockPos surface = new BlockPos(x, top - 1, z);
            // T6-O (2.6.18): a crack's surface never lies below the Tidewing (T6-N: the search took a lake 136 blocks under
            // the Tidewing's sky tank, the circle 3 under that lake's surface, and the Tidewing steered into its floor)
            if (top - around.f_82480_ < 40 && surface.m_123342_() >= this.m_146904_() && this.water(surface) && this.m_9236_().m_46859_(surface.m_7494_())
                    && this.openWater(new Vec3(x + 0.5D, top - 3.5D, z + 0.5D))) {
                return new Vec3(x + 0.5D, top - 3.5D, z + 0.5D);
            }
        }
        return null;
    }

    /** FA-19: near an open crack's surface (water up to it within 3 blocks, then air that sees the sky), one check in ten:
     *  a breach, almost straight up (about 5 blocks), falling back into the same crack. A cool-down of 10 s. */
    int breachCooldown;
    /** T6-M: breach choices refused because the breach would not come down in water (a count for the rig's trace). */
    int breachRefused;

    void maybeBreach() {
        if (this.breachCooldown > 0 || !this.m_20069_() || this.f_19796_.m_188503_(10) != 0) {
            return;
        }
        BlockPos here = this.m_20183_();
        for (int dy = 1; dy <= 3; dy++) {
            BlockPos p = here.m_6630_(dy);
            if (this.water(p)) {
                continue;
            }
            if (this.m_9236_().m_46859_(p) && this.m_9236_().m_45527_(p) && this.m_9236_().m_46859_(p.m_6630_(3))) {
                // T6-M (2.6.18): a breach starts only where it comes down in water: open water under its whole width at
                // the surface where it lands (about 0.7 blocks ahead, the 0.06 a tick it keeps in the air), else straight
                // up when its own column is open water that wide, else not at all. Before, it breached anywhere under the
                // open sky, and within about a block of a shore, a crack's edge or a tank's rim, facing it, the push
                // carried the 2.6-wide body onto the edge, out of the water.
                int top = p.m_123342_() - 1;
                Vec3 dir = Vec3.m_82498_(0.0F, this.m_146908_());
                double side;
                if (this.comesDownInWater(this.m_20185_() + dir.f_82479_ * BREACH_AHEAD, this.m_20189_() + dir.f_82481_ * BREACH_AHEAD, top)) {
                    side = 0.06D;
                } else if (this.comesDownInWater(this.m_20185_(), this.m_20189_(), top)) {
                    side = 0.0D;
                } else {
                    this.breachRefused++;   // the rig's trace reads it
                    return;
                }
                this.m_20256_(new Vec3(dir.f_82479_ * side, 0.95D, dir.f_82481_ * side));   // up and back into its own crack
                this.breachCooldown = 200;
            }
            return;
        }
    }

    /** How far a breach carries the Tidewing sideways: 0.06 a tick, kept at 0.98 a tick in the water and 0.91 in the air
     *  (unsteered: GlideMoveControl waits out the breach's first 10 ticks), about 20 ticks aloft: 0.66 to 0.76 blocks. */
    static final double BREACH_AHEAD = 0.7D;

    /** T6-M: open water where a breach would land: the surface block (top) is water with air over it at the centre, the
     *  four corners and the four edge middles of the Tidewing's width plus 0.3, and two blocks deep at the centre. Loaded
     *  blocks only (19 reads at most). */
    boolean comesDownInWater(double x, double z, int top) {
        double h = this.m_20205_() / 2.0D + 0.3D;
        for (int i = 0; i < 9; i++) {
            BlockPos q = BlockPos.m_274561_(x + (i % 3 - 1) * h, top, z + (i / 3 - 1) * h);
            if (!this.water(q) || !this.m_9236_().m_46859_(q.m_7494_()) || i == 4 && !this.water(q.m_7495_())) {
                return false;
            }
        }
        return true;
    }

    void updateTarget() {
        this.target = this.anchor.m_82520_(Mth.m_14089_(this.angle) * this.radius, this.heightOffset, Mth.m_14031_(this.angle) * this.radius);
    }

    /** Probe 2, 4 and 6 blocks ahead; dodge ice and floor by depth, walls by turning tighter the other way. */
    void avoidObstacles() {
        Vec3 dir = Vec3.m_82498_(this.m_146909_(), this.m_146908_());   // directionFromRotation(xRot, yRot)
        Vec3 pos = this.m_20182_().m_82520_(0.0D, 0.4D, 0.0D);
        boolean blocked = false;
        for (double d = 2.0D; d <= 6.0D; d += 2.0D) {
            if (!this.water(pos.m_82549_(dir.m_82490_(d)))) {
                blocked = true;
                break;
            }
        }
        BlockPos here = this.m_20183_();
        if (!this.water(here.m_6630_(2))) {
            this.heightOffset -= 1.5F;
        } else if (!this.water(here.m_6625_(2))) {
            this.heightOffset += 1.5F;
        }
        if (blocked) {
            this.blockedTimer = 20;
            this.clockwise = !this.clockwise;
            this.radius = Math.max(Math.min(5.0F, this.room), this.radius - 2.0F);   // T6-N: never wider than the fitted room
            this.anchor = this.m_20182_().m_82549_(this.anchor.m_82546_(this.m_20182_()).m_82490_(0.4D));
            this.angle += (this.clockwise ? 1.0F : -1.0F) * 0.8F;
        }
        this.heightOffset = Mth.m_14036_(this.heightOffset, -6.0F, 6.0F);
        this.updateTarget();
    }

    @Override
    public void m_7023_(Vec3 travel) {                          // travel: glide, no gravity in water
        if (this.m_21515_() && this.m_20069_()) {
            this.m_6478_(MoverType.SELF, this.m_20184_());
            this.m_20256_(this.m_20184_().m_82490_(0.98D));
        } else {
            super.m_7023_(travel);
        }
    }

    @Override
    public void m_8107_() {                                     // aiStep
        super.m_8107_();
        if (this.m_9236_().f_46443_) {
            this.rollO = this.roll;
            float yawRate = Mth.m_14177_(this.m_146908_() - this.f_19859_);
            this.roll = Mth.m_14179_(0.12F, this.roll, Mth.m_14036_(yawRate * 6.0F, -35.0F, 35.0F));
            if (this.m_20069_() && this.f_19797_ % 3 == 0) {
                this.glowTrail();
            }
        } else {
            if (this.fleeTimer > 0) {
                this.fleeTimer--;
            }
            if (this.blockedTimer > 0) {
                this.blockedTimer--;
            }
            if (this.breachCooldown > 0) {
                this.breachCooldown--;
            }
        }
    }

    private void glowTrail() {
        float yaw = this.m_146908_() * ((float) Math.PI / 180.0F);
        double rightX = Mth.m_14089_(yaw), rightZ = Mth.m_14031_(yaw);
        double backX = Mth.m_14031_(yaw) * 0.8D, backZ = -Mth.m_14089_(yaw) * 0.8D;
        double y = this.m_20186_() + 0.35D;
        for (int side = -1; side <= 1; side += 2) {
            this.m_9236_().m_7106_(ParticleTypes.f_175827_, this.m_20185_() + rightX * 2.3D * side + backX, y,
                    this.m_20189_() + rightZ * 2.3D * side + backZ, 0.0D, 0.0D, 0.0D);
        }
    }

    @Override
    public boolean m_6469_(DamageSource source, float amount) {   // hurt: flee
        boolean hit = super.m_6469_(source, amount);
        if (hit && !this.m_9236_().f_46443_) {
            this.fleeTimer = 100;
            Entity attacker = source.m_7639_();
            Vec3 away = attacker != null ? this.m_20182_().m_82546_(attacker.m_20182_()).m_82541_() : Vec3.m_82498_(0.0F, this.m_146908_());
            this.reanchor(this.m_20182_().m_82549_(away.m_82490_(16.0D)));
        }
        return hit;
    }

    @Override
    public AABB m_6921_() {                                    // wings reach 2.5 m out
        return this.m_20191_().m_82377_(1.6D, 0.6D, 1.6D);
    }

    @Override
    protected SoundEvent m_7515_() {
        return EuropaLife.TIDEWING_AMBIENT.get();
    }

    @Override
    public int m_8100_() {
        return 400;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return EuropaLife.TIDEWING_HURT.get();
    }

    @Override
    protected SoundEvent m_5592_() {
        return EuropaLife.TIDEWING_DEATH.get();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "wings", 8, state -> {
            if (!this.m_20069_()) {
                return state.setAndContinue(STRANDED);
            }
            return state.setAndContinue(Math.abs(this.roll) > 18.0F ? FLAP
                    : bons.spaceprogram.species7.EuropaClips.pick(this, "tidewing", GLIDE, GLIDE, 0.12, true));   // 2.6.18 A13 e (hurt: flee)
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    /** Steers straight at the circle point: 3 deg/tick yaw (9 when blocked), 2 deg/tick pitch, glide speed 0.16 b/t. */
    static final class GlideMoveControl extends MoveControl {
        private final Tidewing wing;
        private float speed = 0.12F;

        GlideMoveControl(Tidewing wing) {
            super(wing);
            this.wing = wing;
        }

        @Override
        public void m_8126_() {                                 // tick
            Tidewing t = this.wing;
            if (!t.m_20069_()) {
                t.m_7910_(0.0F);
                return;
            }
            if (t.breachCooldown > 190) {
                // T6-M: a breach's first 10 ticks are its own arc (it is in the air by then): steering on at 12 % a tick
                // while it rose through the water pushed it on along its facing, up to 1.1 blocks from a deep start
                // instead of the 0.7 its push gives, past what its landing test (maybeBreach) looks at
                return;
            }
            Vec3 to = t.target.m_82546_(t.m_20182_());
            double flat = to.m_165924_();
            if (flat < 1.0E-4D && Math.abs(to.f_82480_) < 1.0E-4D) {
                return;
            }
            float wantYaw = (float) (Mth.m_14136_(to.f_82481_, to.f_82479_) * (180.0D / Math.PI)) - 90.0F;
            float turn = t.blockedTimer > 0 ? 9.0F : 3.0F;
            float yaw = Mth.m_14148_(t.m_146908_(), wantYaw, turn);
            t.m_146922_(yaw);
            t.f_20883_ = yaw;                                   // yBodyRot
            t.f_20885_ = yaw;                                   // yHeadRot
            float wantPitch = Mth.m_14036_((float) (-(Mth.m_14136_(to.f_82480_, flat) * (180.0D / Math.PI))), -25.0F, 25.0F);
            t.m_146926_(Mth.m_14148_(t.m_146909_(), wantPitch, 2.0F));
            float goal = t.fleeTimer > 0 ? 0.32F : (t.blockedTimer > 0 ? 0.09F : 0.16F);
            this.speed = Mth.m_14121_(this.speed, goal, 0.01F);
            Vec3 dir = Vec3.m_82498_(t.m_146909_(), t.m_146908_());
            Vec3 v = t.m_20184_();
            t.m_20256_(v.m_82549_(dir.m_82490_(this.speed).m_82546_(v).m_82490_(0.12D)));
        }
    }

    /** Circle the anchor: step 20 deg along the circle whenever the target point is within 3 blocks. */
    static final class GlideGoal extends Goal {
        private final Tidewing wing;

        GlideGoal(Tidewing wing) {
            this.wing = wing;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean m_8036_() {
            return this.wing.m_20069_();
        }

        @Override
        public boolean m_183429_() {                            // requiresUpdateEveryTick
            return true;
        }

        @Override
        public void m_8056_() {
            if (this.wing.anchor == null) {
                this.wing.reanchor(this.wing.m_20182_());
            }
        }

        @Override
        public void m_8037_() {
            Tidewing t = this.wing;
            if (t.anchor == null) {
                t.reanchor(t.m_20182_());
            }
            if (--t.reanchorTimer <= 0) {
                t.reanchor(t.anchor);
            }
            if (t.f_19862_) {                                   // horizontalCollision: start a new circle here
                t.blockedTimer = 20;
                t.reanchor(t.m_20182_());
            }
            if (t.target.m_82557_(t.m_20182_()) < 9.0D) {
                t.angle += (t.clockwise ? 1.0F : -1.0F) * 0.35F;
                t.updateTarget();
            }
            if (t.f_19797_ % 5 == 0) {
                t.avoidObstacles();
            }
            if (t.f_19797_ % 10 == 0 && bons.spaceprogram.thirdkind.WildConfig.behaviour()) {
                t.maybeBreach();   // 2.6.18 (lane herds, FA-19): breaching at open cracks
            }
        }
    }
}
