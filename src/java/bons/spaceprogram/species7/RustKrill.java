package bons.spaceprogram.species7;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A13 a, the Rust Krill (Mars, the brine sea in the Hollows; the owner's N8, 2026-10-13): one entity is one school, drawn
 * as a rust-red cloud of twelve krill (six past 24 blocks, three past 48: RustKrillRenderer / its LOD files). The
 * school drifts through the pools with no pathfinding (a slow wander point within 6 blocks, checked to be water), and
 * when anything alive that is not krill comes within 4 blocks it FOLDS: the synced fold amount rises, the members part
 * away from that side (client), and the school slips 4 blocks away. Nothing hunts it and it hunts nothing.
 * <p>Category WATER_AMBIENT: its own budget (20 per player area in vanilla's rules), outside the 20 creature places, as
 * the fauna review proposed (FA-36). Despawns far from players like any fish. Placement: in water in
 * mars_brine_sea (its own spawn modifier file), no light rule (the sea lies 170 blocks down); since 2.6.18 the school
 * lives in the top {@link #BAND} blocks under the waterline (spawns lifted there, wander points kept there).
 * <p>The Cradlebacks' feeding hook for the herds lane: {@link #feedHook(Mob)}.
 */
public class RustKrill extends WaterAnimal implements GeoEntity {
    private static final EntityDataAccessor<Float> FOLD = SynchedEntityData.m_135353_(RustKrill.class, EntityDataSerializers.f_135029_);
    private static final EntityDataAccessor<Float> THREAT_X = SynchedEntityData.m_135353_(RustKrill.class, EntityDataSerializers.f_135029_);
    private static final EntityDataAccessor<Float> THREAT_Z = SynchedEntityData.m_135353_(RustKrill.class, EntityDataSerializers.f_135029_);
    private static final RawAnimation SWIM = RawAnimation.begin().thenLoop("animation.rust_krill.swim");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.rust_krill.idle");
    private static final RawAnimation STRANDED = RawAnimation.begin().thenLoop("animation.rust_krill.stranded");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private Vec3 target;
    private int retarget;
    /** Grazer feeding in this school (set by feedHook); the school keeps folding away from it. */
    private int grazed;

    public RustKrill(EntityType<? extends RustKrill> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 6.0D).m_22268_(Attributes.f_22279_, 0.6D);
    }

    @Override
    protected void m_8097_() {                                   // defineSynchedData
        super.m_8097_();
        this.f_19804_.m_135372_(FOLD, 0F);
        this.f_19804_.m_135372_(THREAT_X, 0F);
        this.f_19804_.m_135372_(THREAT_Z, 0F);
    }

    /** 0 = loose cloud, 1 = folded tight away from the threat (client: members part). */
    public float fold() {
        return this.f_19804_.m_135370_(FOLD);
    }

    /** Horizontal direction from the school to what it folds away from (unit vector, 0 when none). */
    public float threatX() {
        return this.f_19804_.m_135370_(THREAT_X);
    }

    public float threatZ() {
        return this.f_19804_.m_135370_(THREAT_Z);
    }

    /**
     * 2.6.18 (photo session C4 and the lead's question): the school's place is the top of the brine, within BAND blocks
     * under the waterline, as its page has it (every pool holds a cloud that folds away from your hand, and the
     * Cradlebacks wade in to feed). HO6's sea is 10-20 blocks deep and natural schools came at every depth, the deep ones
     * in the dark where neither a hand nor a wading Cradleback reaches them.
     */
    static final int BAND = 6;

    /**
     * The waterline over pos: the y of the first block above the water column, when that block is air and the column
     * is at most 24 blocks deep; Integer.MIN_VALUE otherwise (water under a rock ceiling has no waterline).
     */
    static int waterline(LevelAccessor level, BlockPos pos) {
        BlockPos.MutableBlockPos q = pos.m_122032_();                         // mutable()
        for (int i = 0; i < 24; i++) {
            q.m_122184_(0, 1, 0);                                            // move up
            if (!level.m_6425_(q).m_205070_(FluidTags.f_13131_)) {
                return level.m_46859_(q) ? q.m_123342_() : Integer.MIN_VALUE;  // isEmptyBlock: air over the water
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Natural placement: in water with water above, in a column that reaches open air (the spawn list keys it on the
     *  brine sea biome); finalizeSpawn then lifts a school that came deeper than BAND into the band. */
    public static boolean canSpawn(EntityType<RustKrill> type, LevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.COMMAND) {
            return true;
        }
        return level.m_6425_(pos).m_205070_(FluidTags.f_13131_) && level.m_6425_(pos.m_7494_()).m_205070_(FluidTags.f_13131_)
                && waterline(level, pos) != Integer.MIN_VALUE;
    }

    @Override
    public net.minecraft.world.entity.SpawnGroupData m_6518_(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
                                                             MobSpawnType reason, net.minecraft.world.entity.SpawnGroupData data, CompoundTag tag) {
        // finalizeSpawn: a natural school that came deeper than the band rises up its own column to 2-5 blocks under the
        // waterline before it is added (as many schools as before, all where they belong)
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) {
            int top = waterline(level, this.m_20183_());
            if (top != Integer.MIN_VALUE && top - this.m_20186_() > BAND) {
                this.m_6034_(this.m_20185_(), top - 2 - this.f_19796_.m_188500_() * (BAND - 3), this.m_20189_());   // setPos
            }
        }
        return super.m_6518_(level, difficulty, reason, data, tag);
    }

    @Override
    public boolean m_6914_(net.minecraft.world.level.LevelReader level) {   // checkSpawnObstruction: water is its place
        return level.m_45784_(this);                                         // isUnobstructed
    }

    @Override
    protected void m_8024_() {                                             // customServerAiStep
        super.m_8024_();
        if (!this.m_20069_()) {
            this.flopToWater();
            return;
        }
        float fold = this.fold();
        // the nearest living thing that is not krill, within 4 blocks
        List<LivingEntity> near = this.m_9236_().m_6443_(LivingEntity.class, this.m_20191_().m_82400_(4.0D),
                e -> e != this && e.m_6084_() && !(e instanceof RustKrill));
        if (!near.isEmpty() || this.grazed > 0) {
            LivingEntity threat = near.isEmpty() ? null : near.get(0);
            Vec3 away = threat == null ? new Vec3(this.f_19796_.m_188583_(), 0, this.f_19796_.m_188583_())
                    : this.m_20182_().m_82546_(threat.m_20182_());
            Vec3 flat = new Vec3(away.f_82479_, 0, away.f_82481_);
            if (flat.m_82556_() > 1.0E-4) {
                flat = flat.m_82541_();
                this.f_19804_.m_135381_(THREAT_X, (float) -flat.f_82479_);
                this.f_19804_.m_135381_(THREAT_Z, (float) -flat.f_82481_);
                this.target = this.escape(flat);
            }
            fold = Math.min(1F, fold + 0.25F);
            this.retarget = 30;
        } else {
            fold = Math.max(0F, fold - 0.04F);
        }
        if (this.grazed > 0) {
            this.grazed--;
        }
        this.f_19804_.m_135381_(FOLD, fold);
        if (--this.retarget <= 0 || this.target == null || this.target.m_82557_(this.m_20182_()) < 1.0D) {
            this.retarget = 60 + this.f_19796_.m_188503_(80);
            // wander points stay in the band under the waterline (BAND); a school below it (an egg, a shifted sea) rises
            int top = waterline(this.m_9236_(), this.m_20183_());
            double lo = top == Integer.MIN_VALUE ? -1.0E9 : top - BAND, hi = top == Integer.MIN_VALUE ? 1.0E9 : top - 1.5;
            for (int i = 0; i < 6; i++) {
                Vec3 p = this.m_20182_().m_82520_((this.f_19796_.m_188500_() - 0.5) * 12, (this.f_19796_.m_188500_() - 0.5) * 4,
                        (this.f_19796_.m_188500_() - 0.5) * 12);
                p = new Vec3(p.f_82479_, Mth.m_14008_(p.f_82480_, lo, hi), p.f_82481_);   // clamp into the band
                if (this.m_9236_().m_6425_(BlockPos.m_274561_(p.f_82479_, p.f_82480_, p.f_82481_)).m_205070_(FluidTags.f_13131_)) {
                    this.target = p;
                    break;
                }
            }
        }
        if (this.target != null) {
            Vec3 to = this.target.m_82546_(this.m_20182_());
            double len = to.m_82553_();
            if (len > 0.2) {
                double speed = fold > 0.3F ? 0.09 : 0.035;
                Vec3 push = to.m_82490_(speed / len);
                this.m_20256_(this.m_20184_().m_82490_(0.8).m_82549_(push));
                float yaw = (float) (Mth.m_14136_(to.f_82481_, to.f_82479_) * 180.0 / Math.PI) - 90F;
                this.m_146922_(Mth.m_14189_(0.15F, this.m_146908_(), yaw));
                this.f_20883_ = this.m_146908_();
            }
        }
    }

    /**
     * Where a folding school slips to: 4, 3 or 2 blocks away from what it folds from, straight or turned up to 70
     * degrees, the first point that is water; none = it holds its place. (2.6.18 rig 1: the plain 4-block slip carried
     * schools at a pool's edge onto the shore, where a water animal dries out.)
     */
    private Vec3 escape(Vec3 away) {
        for (double dist : new double[]{4.0, 3.0, 2.0}) {
            for (double turn : new double[]{0.0, 0.6, -0.6, 1.2, -1.2}) {
                double c = Math.cos(turn), s = Math.sin(turn);
                Vec3 p = this.m_20182_().m_82520_((away.f_82479_ * c - away.f_82481_ * s) * dist, 0.0,
                        (away.f_82479_ * s + away.f_82481_ * c) * dist);
                if (this.m_9236_().m_6425_(BlockPos.m_274561_(p.f_82479_, p.f_82480_, p.f_82481_)).m_205070_(FluidTags.f_13131_)) {
                    return p;
                }
            }
        }
        return this.m_20182_();
    }

    /** A school on the shore (a wave, a block broken under it) flops toward the nearest water within 2 blocks. */
    private void flopToWater() {
        if (!this.m_20096_() || this.f_19797_ % 10 != 0) {                  // onGround, twice a second
            return;
        }
        BlockPos at = this.m_20183_();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.m_121940_(at.m_7918_(-2, -1, -2), at.m_7918_(2, 1, 2))) {   // betweenClosed
            if (this.m_9236_().m_6425_(q).m_205070_(FluidTags.f_13131_)) {
                double d = q.m_123331_(at);                                    // distSqr
                if (d < bestD) {
                    bestD = d;
                    best = q.m_7949_();                                        // immutable (the iterator's pos is reused)
                }
            }
        }
        if (best != null) {
            Vec3 to = Vec3.m_82512_(best).m_82546_(this.m_20182_());          // atCenterOf - position
            this.m_20256_(new Vec3(to.f_82479_ * 0.12, 0.32, to.f_82481_ * 0.12));
        }
    }

    @Override
    public void m_7023_(Vec3 travel) {                                     // travel: swim with the push above, no gravity
        if (this.m_20069_()) {
            if (!this.m_6109_()) {   // 2.8.7 (bug sweep A1): where it is simulated only, not again on a client
                return;
            }
            this.m_19920_(0.01F, travel);                                  // moveRelative
            this.m_6478_(net.minecraft.world.entity.MoverType.SELF, this.m_20184_());
            this.m_20256_(this.m_20184_().m_82490_(0.9));
        } else {
            super.m_7023_(travel);
        }
    }

    /**
     * The Cradlebacks' feeding hook (A13 a, for the herds lane's habits): a grazer standing in or at the brine looks
     * for a krill school within 6 blocks; when one is there the school folds away from it (it is never harmed: the
     * grazer sieves what the fold leaves behind) and this returns true, so the habit plays its feeding clip.
     * Server side only; cheap (one box query).
     */
    public static boolean feedHook(Mob grazer) {
        if (grazer.m_9236_().m_5776_()) {
            return false;
        }
        AABB box = grazer.m_20191_().m_82400_(6.0D);
        List<RustKrill> schools = grazer.m_9236_().m_6443_(RustKrill.class, box, k -> k.m_6084_());
        if (schools.isEmpty()) {
            return false;
        }
        RustKrill k = schools.get(0);
        k.grazed = 40;
        grazer.m_21563_().m_24946_(k.m_20185_(), k.m_20186_(), k.m_20189_());   // getLookControl().setLookAt
        return true;
    }

    @Override
    protected SoundEvent m_7515_() {                                       // ambient: a faint fizz now and then
        return bons.spaceprogram.voices.Voices.sound(this, "ambient", SoundEvents.f_11773_);                                       // BUBBLE_COLUMN_BUBBLE_POP
    }

    @Override
    public int m_8100_() {                                                  // getAmbientSoundInterval
        return 240;
    }

    @Override
    protected float m_6121_() {                                             // getSoundVolume
        return 0.25F;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {                    // getHurtSound
        return bons.spaceprogram.voices.Voices.sound(this, "hurt", SoundEvents.f_12441_);                                       // SQUID_SQUIRT
    }

    @Override
    protected SoundEvent m_5592_() {                                       // getDeathSound
        return bons.spaceprogram.voices.Voices.sound(this, "death", SoundEvents.f_11773_);
    }

    @Override
    public boolean m_6785_(double distance) {                               // removeWhenFarAway: like fish
        return true;
    }

    @Override
    public void m_7380_(CompoundTag tag) {
        super.m_7380_(tag);
    }

    @Override
    public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "school", 6, state -> {
            if (!this.m_20069_()) {
                return state.setAndContinue(STRANDED);
            }
            return state.setAndContinue(this.m_20184_().m_165925_() > 0.0004 ? SWIM : IDLE);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
