package bons.spaceprogram.species7;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.registries.ForgeRegistries;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A13 d, the acid-sea skimmer (Venus): pale long-legged shapes skating over the acid sea in threes, leaving rings.
 * Cosmic Horizons' sea is {@code cosmos:sulphuric_acid}, a ForgeFlowingFluid in a vanilla LiquidBlock subclass that
 * keeps LiquidBlock's collision (javap of Cosmic_Horizons_0.0.7.3: no getCollisionShape override), so a mob whose
 * canStandOnFluid answers true for it stands on its source blocks exactly as a strider stands on lava.
 * <ul>
 *   <li>Skating: no pathfinding. The skimmer of a group with the lowest UUID within 16 blocks leads: every 4-8 s it picks a
 *       point up to 18 blocks away whose column is open acid; the other two hold slots 3 blocks behind it, left and right.
 *       A glide, then a kick (the skate clip), the rings drawn by the client where the feet push.</li>
 *   <li>Immune to the acid's touch (Cosmic Horizons' sulphuric sensation and burning skin) and to the heat (fire
 *       immune); Ad Astra's acid rain and heat spare it through its tags. Passive: anything within 5 blocks sends the
 *       three skating away. Drops nothing.</li>
 *   <li>Category CREATURE (one of Venus' 20 places, as its own spawn file says: weight 6, groups of 3), placed on the
 *       sea's surface (air with acid below) at chunk generation and by the creature spawner; never despawns.</li>
 * </ul>
 */
public class AcidSkimmer extends PathfinderMob implements GeoEntity {
    private static final RawAnimation SKATE = RawAnimation.begin().thenLoop("animation.acid_skimmer.skate");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.acid_skimmer.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.acid_skimmer.walk");
    private static final ResourceLocation ACID = new ResourceLocation("cosmos", "sulphuric_acid");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private Vec3 target;
    private int retarget;
    /** Client: ring marks left on the acid (x, z, birth tick), the renderer draws them. */
    public final double[] rings = new double[3 * 24];
    public int ringHead;

    public AcidSkimmer(EntityType<? extends AcidSkimmer> type, Level level) {
        super(type, level);
        this.f_21364_ = 1 + f_19796_.m_188503_(3);   // 2.8.7 (bug sweep A3): a creature's 1 to 3, as vanilla's animals
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 24.0D).m_22268_(Attributes.f_22279_, 0.25D);
    }

    /** True for Cosmic Horizons' sulphuric acid (source or flowing), looked up by registry name. */
    public static boolean isAcid(FluidState fluid) {
        if (fluid.m_76178_()) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.FLUIDS.getKey(fluid.m_76152_());
        return id != null && id.m_135827_().equals(ACID.m_135827_()) && id.m_135815_().contains("sulphuric_acid");
    }

    @Override
    public boolean m_203441_(FluidState fluid) {                           // canStandOnFluid: the acid carries it
        return isAcid(fluid);
    }

    /** On the sea: air here and acid (a source) below. */
    public static boolean canSpawn(EntityType<AcidSkimmer> type, LevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.COMMAND) {
            return true;
        }
        FluidState below = level.m_6425_(pos.m_7495_());
        return level.m_8055_(pos).m_60795_() && below.m_76170_() && isAcid(below);
    }

    @Override
    public boolean m_5545_(LevelAccessor level, MobSpawnType reason) {
        return true;
    }

    private boolean openAcid(double x, double y, double z) {
        BlockPos p = BlockPos.m_274561_(x, y + 0.6, z);   // 2.14.0: it stands inside the acid's block, half way up
        return this.m_9236_().m_8055_(p).m_60795_() && isAcid(this.m_9236_().m_6425_(p.m_7495_()));
    }

    @Override
    protected void m_8024_() {                                              // customServerAiStep
        super.m_8024_();
        List<AcidSkimmer> group = this.m_9236_().m_6443_(AcidSkimmer.class, this.m_20191_().m_82400_(16.0D), s -> s.m_6084_());
        group.sort(Comparator.comparing(s -> s.m_20148_()));
        AcidSkimmer leader = group.isEmpty() ? this : group.get(0);
        List<LivingEntity> near = this.m_9236_().m_6443_(LivingEntity.class, this.m_20191_().m_82400_(5.0D),
                e -> e != this && e.m_6084_() && !(e instanceof AcidSkimmer));
        double speed = 0.14;
        if (!near.isEmpty()) {
            Vec3 away = this.m_20182_().m_82546_(near.get(0).m_20182_());
            Vec3 flat = new Vec3(away.f_82479_, 0, away.f_82481_);
            if (flat.m_82556_() > 1.0E-4) {
                this.target = this.m_20182_().m_82549_(flat.m_82541_().m_82490_(10.0));
                this.retarget = 60;
                speed = 0.3;
            }
        } else if (leader == this) {
            if (--this.retarget <= 0 || this.target == null || this.target.m_82557_(this.m_20182_()) < 2.0) {
                this.retarget = 80 + this.f_19796_.m_188503_(80);
                for (int i = 0; i < 8; i++) {
                    double a = this.f_19796_.m_188500_() * Math.PI * 2, r = 6 + this.f_19796_.m_188500_() * 12;
                    double x = this.m_20185_() + Math.cos(a) * r, z = this.m_20189_() + Math.sin(a) * r;
                    if (this.openAcid(x, this.m_20186_(), z)) {
                        this.target = new Vec3(x, this.m_20186_(), z);
                        break;
                    }
                }
            }
        } else {
            // a slot 3 blocks behind the leader, left or right by place in the group
            int place = group.indexOf(this);
            float yaw = leader.m_146908_() * (float) (Math.PI / 180.0);
            double fx = -Mth.m_14031_(yaw), fz = Mth.m_14089_(yaw);
            double side = (place % 2 == 1 ? 1 : -1) * 2.2 * ((place + 1) / 2);
            this.target = new Vec3(leader.m_20185_() - fx * 3 * ((place + 1) / 2) + fz * side, leader.m_20186_(),
                    leader.m_20189_() - fz * 3 * ((place + 1) / 2) - fx * side);
            speed = 0.17;
        }
        if (this.target != null && this.m_20096_()) {
            Vec3 to = this.target.m_82546_(this.m_20182_());
            Vec3 flat = new Vec3(to.f_82479_, 0, to.f_82481_);
            double len = flat.m_82553_();
            if (len > 0.4) {
                // glide and kick: the push comes in strokes (every 16 ticks), the acid's drag is low
                boolean stroke = (this.f_19797_ + this.m_19879_()) % 16 < 4;
                Vec3 push = flat.m_82490_((stroke ? speed : speed * 0.15) / len);
                this.m_20256_(this.m_20184_().m_82542_(0.92, 1, 0.92).m_82549_(push.m_82490_(0.35)));
                float yaw = (float) (Mth.m_14136_(flat.f_82481_, flat.f_82479_) * 180.0 / Math.PI) - 90F;
                this.m_146922_(Mth.m_14189_(0.2F, this.m_146908_(), yaw));
                this.f_20883_ = this.m_146908_();
                this.f_20885_ = this.m_146908_();
            }
        }
    }

    @Override
    public void m_8119_() {                                                  // tick: the client leaves rings on the acid
        super.m_8119_();
        // 2.6.18 photo session C4 (no ring seen): the client judged "moving" by its synced velocity once every 16 ticks
        // at a fixed phase, which a 4-tick stroke mostly misses; now by how far the skimmer moved this tick (client
        // positions are the server's, interpolated), every 8 ticks, and on the acid block it stands on (feet at its
        // half block) as well as the one under it (a one-deep sheet left none)
        double mx = this.m_20185_() - this.f_19790_, mz = this.m_20189_() - this.f_19792_;
        if (this.m_9236_().m_5776_() && mx * mx + mz * mz > 0.0004 && (this.f_19797_ + this.m_19879_()) % 8 == 0
                && (isAcid(this.m_9236_().m_6425_(this.m_20183_())) || isAcid(this.m_9236_().m_6425_(this.m_20183_().m_7495_())))) {
            int i = this.ringHead % (this.rings.length / 3) * 3;
            this.rings[i] = this.m_20185_();
            this.rings[i + 1] = this.m_20189_();
            this.rings[i + 2] = this.f_19797_;
            this.ringHead++;
        }
    }

    @Override
    public boolean m_7301_(MobEffectInstance effect) {                       // canBeAffected: never the acid's touch
        return !acidEffect(effect) && super.m_7301_(effect);
    }

    private static boolean acidEffect(MobEffectInstance effect) {
        ResourceLocation id = ForgeRegistries.MOB_EFFECTS.getKey(effect.m_19544_());
        return id != null && id.m_135827_().equals("cosmos")
                && (id.m_135815_().contains("sulphur") || id.m_135815_().contains("burning") || id.m_135815_().contains("acid"));
    }

    /** Forge's effect check as well (a mod that adds effects without asking canBeAffected). */
    static void onEffect(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof AcidSkimmer && acidEffect(event.getEffectInstance())) {
            event.setResult(Event.Result.DENY);
        }
    }

    @Override
    public boolean m_6785_(double distance) {                                // removeWhenFarAway: never (an animal)
        return false;
    }

    @Override
    public boolean m_142535_(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected SoundEvent m_7515_() {
        return bons.spaceprogram.voices.Voices.sound(this, "ambient", SoundEvents.f_12458_);                                         // STRIDER_AMBIENT, pitched up below
    }

    @Override
    public float m_6100_() {
        return 1.5F + this.f_19796_.m_188501_() * 0.2F;
    }

    @Override
    protected float m_6121_() {
        return 0.4F;
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return bons.spaceprogram.voices.Voices.sound(this, "hurt", SoundEvents.f_12419_);                                         // SILVERFISH_AMBIENT
    }

    @Override
    protected SoundEvent m_5592_() {
        return bons.spaceprogram.voices.Voices.sound(this, "death", SoundEvents.f_12419_);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "legs", 5, state -> {
            double mx = this.m_20185_() - this.f_19790_, mz = this.m_20189_() - this.f_19792_;
            boolean moving = this.m_20184_().m_165925_() > 0.0009 || mx * mx + mz * mz > 0.0004;
            if (!moving) {
                return state.setAndContinue(IDLE);
            }
            return state.setAndContinue(isAcid(this.m_9236_().m_6425_(this.m_20183_())) || isAcid(this.m_9236_().m_6425_(this.m_20183_().m_7495_()))
                    ? SKATE : WALK);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
