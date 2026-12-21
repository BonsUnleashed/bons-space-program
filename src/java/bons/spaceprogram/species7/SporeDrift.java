package bons.spaceprogram.species7;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A13 b, spore drifts (Mars, the aeronos cathedrals in the Hollows): slow glowing clouds of spores in the upper air of
 * the halls that part around you as you climb. One entity is one cloud, drawn with the Spindrift's swarm model and
 * animations and spore textures of its own (five patterns, glowing). It floats with no gravity and no pathfinding:
 * a drift point within 8 blocks every few seconds, always at least 12 blocks over the floor and under the hall's
 * ceiling; a player (or anything alive) within 6 blocks pushes it aside, faster the closer.
 * <p>Category AMBIENT (its own budget, like bats): never one of the 20 creature places. Placement: air with at least 16
 * blocks of air below and a ceiling within 48 blocks above (inside a hall, never under the open sky), in the cathedral
 * biome only (its spawn modifier file). Despawns far from players like any ambient creature. Harmless, drops nothing.
 */
public class SporeDrift extends AmbientCreature implements GeoEntity {
    private static final EntityDataAccessor<Float> PART = SynchedEntityData.m_135353_(SporeDrift.class, EntityDataSerializers.f_135029_);
    private static final RawAnimation FLY = RawAnimation.begin().thenLoop("animation.spore_drift.fly");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.spore_drift.idle");
    private static final RawAnimation STARTLE = RawAnimation.begin().thenPlay("animation.spore_drift.startle").thenLoop("animation.spore_drift.fly");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private Vec3 target;
    private int retarget;
    private int low = 99;                                                  // air blocks below (up to 12), every 5 ticks
    /** Where it spawned (a hall's upper air; saved): after 3 s under 8 blocks over the floor it drifts back there. */
    private Vec3 home;
    private int lowTicks, homing;

    public SporeDrift(EntityType<? extends SporeDrift> type, Level level) {
        super(type, level);
        this.m_20242_(true);                                              // setNoGravity
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 10.0D).m_22268_(Attributes.f_22279_, 0.1D);
    }

    @Override
    protected void m_8097_() {
        super.m_8097_();
        this.f_19804_.m_135372_(PART, 0F);
    }

    /** How strongly the cloud is parting right now (0..1): the renderer and the clip read it. */
    public float parting() {
        return this.f_19804_.m_135370_(PART);
    }

    /** Upper air of a hall: air here, 16 blocks of air below, a ceiling within 48 above. */
    public static boolean canSpawn(EntityType<SporeDrift> type, LevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.COMMAND) {
            return true;
        }
        if (!level.m_8055_(pos).m_60795_() || !level.m_8055_(pos.m_7494_()).m_60795_()) {
            return false;
        }
        for (int i = 1; i <= 16; i++) {
            if (!level.m_8055_(pos.m_6625_(i)).m_60795_()) {
                return false;
            }
        }
        for (int i = 2; i <= 48; i++) {
            if (!level.m_8055_(pos.m_6630_(i)).m_60795_()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean m_5545_(LevelAccessor level, MobSpawnType reason) {   // checkSpawnRules: the placement says it all
        return true;
    }

    private int floorBelow(int max) {
        BlockPos p = this.m_20183_();
        for (int i = 1; i <= max; i++) {
            if (!this.m_9236_().m_8055_(p.m_6625_(i)).m_60795_()) {
                return i;
            }
        }
        return max + 1;
    }

    @Override
    protected void m_8024_() {                                            // customServerAiStep
        super.m_8024_();
        if (this.home == null) {
            this.home = this.m_20182_();
        }
        List<LivingEntity> near = this.m_9236_().m_6443_(LivingEntity.class, this.m_20191_().m_82400_(6.0D),
                e -> e != this && e.m_6084_() && !(e instanceof SporeDrift));
        float part = 0F;
        Vec3 push = Vec3.f_82478_;
        for (LivingEntity e : near) {
            Vec3 away = this.m_20182_().m_82546_(e.m_20182_());
            double d = Math.max(0.5, away.m_82553_());
            part = Math.max(part, (float) Mth.m_14008_(1.2 - d / 6.0, 0, 1));
            push = push.m_82549_(away.m_82490_(0.03 / d));
        }
        this.f_19804_.m_135381_(PART, part);
        if (this.homing > 0) {
            this.homing--;
        } else if (--this.retarget <= 0 || this.target == null) {
            this.retarget = 80 + this.f_19796_.m_188503_(120);
            int floor = this.floorBelow(24);
            double lift = floor < 12 ? 2.5 : floor > 22 ? -1.0 : 0.0;
            this.target = this.m_20182_().m_82520_((this.f_19796_.m_188500_() - 0.5) * 16, lift + (this.f_19796_.m_188500_() - 0.5) * 3,
                    (this.f_19796_.m_188500_() - 0.5) * 16);
        }
        if (this.m_9236_().m_45527_(this.m_20183_())) {                     // canSeeSky: a skylight shaft; never up to Mars' surface
            this.target = this.m_20182_().m_82520_(0, -12, 0);
            this.retarget = 100;
        }
        Vec3 to = this.target.m_82546_(this.m_20182_());
        double len = to.m_82553_();
        Vec3 drift = len > 0.5 ? to.m_82490_(0.012 / len) : Vec3.f_82478_;
        push = new Vec3(push.f_82479_, Math.max(0.0, push.f_82480_), push.f_82481_);   // parting never presses it down
        Vec3 v = this.m_20184_().m_82490_(0.9).m_82549_(drift).m_82549_(push);
        // 2.6.18 (rig 1: drifts sank to 4-5 blocks over raised floors between two targets): rise while the floor is near;
        // (rig 3: still 2.6 % of sightings under 6 blocks, drifts that wandered over ledges and into low side passages)
        // after 3 s under 8 blocks over the floor it drifts back to where it spawned, for 10 s whatever it bumps into
        if ((this.f_19797_ + this.m_19879_()) % 5 == 0) {
            this.low = this.floorBelow(12);
            this.lowTicks = this.low < 8 ? this.lowTicks + 5 : 0;
            if (this.lowTicks >= 60 && this.homing == 0) {
                this.target = this.home;
                this.homing = 200;
                this.lowTicks = 0;
            }
        }
        if (this.low < 12) {
            v = v.m_82520_(0.0, 0.005 * (12 - this.low), 0.0);
        }
        if ((this.f_19862_ || this.f_19863_) && this.homing == 0) {     // horizontalCollision / verticalCollision: pick anew
            this.retarget = 0;
        }
        this.m_20256_(v);
        if (v.m_165925_() > 1.0E-4) {
            float yaw = (float) (Mth.m_14136_(v.f_82481_, v.f_82479_) * 180.0 / Math.PI) - 90F;
            this.m_146922_(Mth.m_14189_(0.05F, this.m_146908_(), yaw));
            this.f_20883_ = this.m_146908_();
        }
    }

    @Override
    public void m_7380_(CompoundTag tag) {                                  // addAdditionalSaveData: its home
        super.m_7380_(tag);
        if (this.home != null) {
            tag.m_128347_("SporeHomeX", this.home.f_82479_);
            tag.m_128347_("SporeHomeY", this.home.f_82480_);
            tag.m_128347_("SporeHomeZ", this.home.f_82481_);
        }
    }

    @Override
    public void m_7378_(CompoundTag tag) {                                  // readAdditionalSaveData
        super.m_7378_(tag);
        if (tag.m_128441_("SporeHomeY")) {
            this.home = new Vec3(tag.m_128459_("SporeHomeX"), tag.m_128459_("SporeHomeY"), tag.m_128459_("SporeHomeZ"));
        }
    }

    @Override
    public void m_7023_(Vec3 travel) {                                     // travel: drift, no gravity, soft drag
        if (this.m_6109_()) {   // 2.8.7 (bug sweep A1): where it is simulated only, not again on a client
            this.m_6478_(MoverType.SELF, this.m_20184_());
        }
    }

    @Override
    public boolean m_142535_(float distance, float multiplier, DamageSource source) {   // causeFallDamage: never
        return false;
    }

    @Override
    public boolean m_6094_() {                                              // isPushable: a cloud is not pushed around
        return false;
    }

    @Override
    protected SoundEvent m_7515_() {
        return bons.spaceprogram.voices.Voices.sound(this, "ambient", SoundEvents.f_144159_);                                       // GLOW_SQUID_AMBIENT (re-pitched by volume/pitch below)
    }

    @Override
    public int m_8100_() {
        return 320;
    }

    @Override
    protected float m_6121_() {
        return 0.2F;
    }

    @Override
    public float m_6100_() {                                                // getVoicePitch: higher, airy
        return 1.6F + this.f_19796_.m_188501_() * 0.3F;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return bons.spaceprogram.voices.Voices.sound(this, "hurt", SoundEvents.f_11773_);
    }

    @Override
    protected SoundEvent m_5592_() {
        return bons.spaceprogram.voices.Voices.sound(this, "death", SoundEvents.f_11773_);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "cloud", 8, state -> {
            if (this.parting() > 0.6F) {
                return state.setAndContinue(STARTLE);
            }
            return state.setAndContinue(this.m_20184_().m_165925_() > 0.0002 ? FLY : IDLE);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
