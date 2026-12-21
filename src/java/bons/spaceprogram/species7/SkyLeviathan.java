package bons.spaceprogram.species7;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
 * A13 c, the sky leviathan (Saturn, then Neptune): a living shape as long as a deck is wide sliding between the cloud
 * decks below you, slow as weather. One head entity (hitbox 6 x 4); the body is drawn on the client from the trail of
 * where the head has been (LeviathanRenderer: 12 to 16 segments 3.2 blocks apart, as the Hollow Lurker's body follows
 * its head), straight back along its heading when there is no trail yet (a far stand-in, a fresh login).
 * <ul>
 *   <li>Steering: the Tidewing's rule, no pathfinding: it circles an anchor inside its grid cell (radius 40-90) in the
 *       band between the decks (Saturn and Neptune: y 132-184, clear of the middle deck's top and the top deck's
 *       underside), a new anchor every 60-120 s, about 3 blocks a second, gentle turns and a slow rise and fall. It passes
 *       through gas and sites (no collision: nothing can strand it).</li>
 *   <li>Its call arrives before it does: when it heads for a player 48-96 blocks away, at most every 25 s, a deep call
 *       (vanilla sounds re-pitched: the elder guardian's moan an octave down, with a conduit hum) is played at volume 4
 *       (heard to 64 blocks) and the head plays its sing clip.</li>
 *   <li>Passive: it attacks nothing; hurt, it only speeds up and turns away. Drops nothing. Kept by
 *       {@link LeviathanGrid} (one per cell, saved), never by the mob cap; persistent (never despawns).</li>
 *   <li>The Spindrift's wake (for the herds lane's behaviour): {@link #wakeTarget}.</li>
 * </ul>
 */
public class SkyLeviathan extends Mob implements GeoEntity {
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.m_135353_(SkyLeviathan.class, EntityDataSerializers.f_135028_);
    private static final EntityDataAccessor<Integer> SEGMENTS = SynchedEntityData.m_135353_(SkyLeviathan.class, EntityDataSerializers.f_135028_);
    private static final EntityDataAccessor<Integer> SING = SynchedEntityData.m_135353_(SkyLeviathan.class, EntityDataSerializers.f_135028_);
    private static final RawAnimation CRUISE = RawAnimation.begin().thenLoop("animation.sky_leviathan.cruise");
    private static final RawAnimation SINGING = RawAnimation.begin().thenPlay("animation.sky_leviathan.sing").thenLoop("animation.sky_leviathan.cruise");
    public static final int BAND_LOW = 132, BAND_HIGH = 184;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** Home cell (grid coordinates), set by the grid when placed. */
    private int cellX, cellZ;
    private boolean homed;
    /** Placed by the grid (not by an egg or a command): only these keep to one per cell. */
    private boolean gridPlaced;
    private double anchorX, anchorZ, radius = 60, angle, rise;
    private int reanchor, nextCall;
    /** Client: the trail of the head (x, y, z per point, newest first), the body follows it. */
    public final double[] trail = new double[3 * 160];
    public int trailCount;

    public SkyLeviathan(EntityType<? extends SkyLeviathan> type, Level level) {
        super(type, level);
        this.f_19794_ = true;                                               // noPhysics: gas and sites never stop it
        this.m_20242_(true);
        this.m_21530_();                                                    // setPersistenceRequired
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, 400.0D).m_22268_(Attributes.f_22279_, 0.15D)
                .m_22268_(Attributes.f_22277_, 96.0D);
    }

    @Override
    protected void m_8097_() {
        super.m_8097_();
        this.f_19804_.m_135372_(VARIANT, 0);
        this.f_19804_.m_135372_(SEGMENTS, 14);
        this.f_19804_.m_135372_(SING, SING_CLIP);   // 2.8.7 (bug sweep A2): quiet until it calls
    }

    /** 2.8.7 (bug sweep A2): the sing clip's length in ticks; the counter stops there (the client only asks "< 40"). It
     *  counted every tick to 100000 after each spawn, load and call, which dirtied the synced data every tick for 83
     *  minutes (a data and a position packet each tick to every player tracking it) and replayed the clip on each load. */
    private static final int SING_CLIP = 40;

    public int variant() {
        return this.f_19804_.m_135370_(VARIANT);
    }

    public int segments() {
        return this.f_19804_.m_135370_(SEGMENTS);
    }

    /** Ticks since the last call started (client: the sing clip), large when quiet. */
    public int sing() {
        return this.f_19804_.m_135370_(SING);
    }

    /** Placed by the grid: its home cell and its look (pattern and length from the cell, stable). */
    void home(int cx, int cz, long seed) {
        this.cellX = cx;
        this.cellZ = cz;
        this.homed = true;
        this.gridPlaced = true;
        long h = seed ^ (cx * 0x9E3779B97F4A7C15L) ^ (cz * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 29;
        this.f_19804_.m_135381_(VARIANT, (int) Math.floorMod(h, 5L));
        this.f_19804_.m_135381_(SEGMENTS, 12 + (int) Math.floorMod(h >>> 8, 5L));
    }

    public long cellKey() {
        return LeviathanGrid.key(this.cellX, this.cellZ);
    }

    private void reanchor() {
        int cell = Species7Config.leviathanCell();
        double margin = Math.min(100, cell / 3.0);
        this.anchorX = this.cellX * (double) cell + margin + this.f_19796_.m_188500_() * (cell - 2 * margin);
        this.anchorZ = this.cellZ * (double) cell + margin + this.f_19796_.m_188500_() * (cell - 2 * margin);
        this.radius = 40 + this.f_19796_.m_188500_() * 50;
        this.angle = Math.atan2(this.m_20189_() - this.anchorZ, this.m_20185_() - this.anchorX);
        this.reanchor = 1200 + this.f_19796_.m_188503_(1200);
    }

    @Override
    public void m_8119_() {                                                 // tick
        super.m_8119_();
        if (this.m_9236_().m_5776_()) {
            // the trail: a point whenever the head moved 0.6 blocks (the body's spacing is 3.2)
            double x = this.m_20185_(), y = this.m_20186_() + 1.6, z = this.m_20189_();
            if (this.trailCount == 0 || sq(this.trail[0] - x) + sq(this.trail[1] - y) + sq(this.trail[2] - z) > 0.36) {
                System.arraycopy(this.trail, 0, this.trail, 3, this.trail.length - 3);
                this.trail[0] = x;
                this.trail[1] = y;
                this.trail[2] = z;
                this.trailCount = Math.min(this.trailCount + 1, this.trail.length / 3);
            }
        }
    }

    private static double sq(double v) {
        return v * v;
    }

    @Override
    protected void m_8024_() {                                              // customServerAiStep: the Tidewing's steering
        if (!this.homed) {
            int cell = Species7Config.leviathanCell();
            this.cellX = Math.floorDiv((int) Math.floor(this.m_20185_()), cell);
            this.cellZ = Math.floorDiv((int) Math.floor(this.m_20189_()), cell);
            this.homed = true;
        }
        if (--this.reanchor <= 0) {
            this.reanchor();
        }
        // every 10 s: is this cell's record ours? a second leviathan of the same cell (a record lost while its chunk was
        // unloaded) leaves; an empty record is claimed (one per cell, whatever happened to the chunks)
        if (this.gridPlaced && (this.f_19797_ + this.m_19879_()) % 200 == 0 && this.m_9236_() instanceof ServerLevel level
                && LeviathanGrid.WORLDS.contains(level.m_46472_().m_135782_().toString())
                && !LeviathanGrid.get(level).claim(level, this)) {
            this.m_146870_();                                                          // discard
            return;
        }
        double speed = this.f_20916_ > 0 ? 0.32 : 0.16;                     // hurtTime: speeds up and turns away
        this.angle += speed / Math.max(20, this.radius);
        this.rise += 0.004;
        double band = (BAND_LOW + BAND_HIGH) / 2.0, amp = (BAND_HIGH - BAND_LOW) / 2.0 - 4;
        double tx = this.anchorX + Math.cos(this.angle) * this.radius;
        double tz = this.anchorZ + Math.sin(this.angle) * this.radius;
        double ty = band + Math.sin(this.rise + this.cellX * 1.7 + this.cellZ) * amp;
        Vec3 to = new Vec3(tx - this.m_20185_(), ty - this.m_20186_(), tz - this.m_20189_());
        double len = to.m_82553_();
        Vec3 want = len > 1e-3 ? to.m_82490_(speed / len) : Vec3.f_82478_;
        Vec3 v = this.m_20184_().m_82490_(0.94).m_82549_(want.m_82490_(0.06));
        this.m_20256_(v);
        if (v.m_165925_() > 1e-5) {
            float yaw = (float) (Mth.m_14136_(v.f_82481_, v.f_82479_) * 180.0 / Math.PI) - 90F;
            this.m_146922_(Mth.m_14189_(0.04F, this.m_146908_(), yaw));
            this.f_20883_ = this.m_146908_();
            this.f_20885_ = this.m_146908_();
            float pitch = (float) (-Math.atan2(v.f_82480_, Math.sqrt(v.m_165925_())) * 180.0 / Math.PI);
            this.m_146926_(Mth.m_14179_(0.05F, this.m_146909_(), Mth.m_14036_(pitch, -20F, 20F)));
        }
        int sing = this.f_19804_.m_135370_(SING);
        if (sing < SING_CLIP) {
            this.f_19804_.m_135381_(SING, sing + 1);
        }
        if (--this.nextCall <= 0) {
            this.nextCall = 100;
            Player player = this.m_9236_().m_45930_(this, 96.0D);                // getNearestPlayer
            if (player != null) {
                double d = player.m_20270_(this);                                 // distanceTo
                Vec3 toPlayer = player.m_20182_().m_82546_(this.m_20182_());
                if (d >= 48 && toPlayer.m_82526_(this.m_20184_()) > 0) {        // dot: heading towards the player
                    this.call();
                    this.nextCall = 500 + this.f_19796_.m_188503_(300);
                }
            }
        }
    }

    /** The call: heard to 64 blocks; the head sings. */
    public void call() {
        this.m_9236_().m_6263_(null, this.m_20185_(), this.m_20186_(), this.m_20189_(), bons.spaceprogram.voices.Voices.sound(this, "call", SoundEvents.f_11878_), SoundSource.NEUTRAL, 4.0F, 0.45F);
        this.m_9236_().m_6263_(null, this.m_20185_(), this.m_20186_(), this.m_20189_(), bons.spaceprogram.voices.Voices.sound(this, "hum", SoundEvents.f_11768_), SoundSource.NEUTRAL, 4.0F, 0.6F);
        this.f_19804_.m_135381_(SING, 0);
    }

    @Override
    public void m_7023_(Vec3 travel) {                                      // travel: straight along the steering, no drag
        if (this.m_6109_()) {   // 2.8.7 (bug sweep A1): where it is simulated only, not again on a client
            this.m_6478_(MoverType.SELF, this.m_20184_());
        }
    }

    @Override
    public boolean m_6469_(DamageSource source, float amount) {             // hurt: it only turns away (handled by hurtTime)
        if (super.m_6469_(source, amount)) {
            this.reanchor = 0;
            return true;
        }
        return false;
    }

    @Override
    public void m_6667_(DamageSource source) {                               // die: the grid's cell is free again
        super.m_6667_(source);
        if (this.m_9236_() instanceof ServerLevel level) {
            LeviathanGrid.get(level).release(this.cellKey(), this.m_20148_());
        }
    }

    @Override
    public boolean m_6785_(double distance) {                                // removeWhenFarAway: never
        return false;
    }

    @Override
    public boolean m_8023_() {                                               // requiresCustomPersistence
        return true;
    }

    @Override
    public boolean m_6094_() {
        return false;
    }

    @Override
    public boolean m_142535_(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public AABB m_6921_() {                                                  // getBoundingBoxForCulling: the whole body
        return this.m_20191_().m_82400_(54.0D);
    }

    @Override
    public boolean m_6783_(double distanceSqr) {                             // shouldRenderAtSqrDistance
        return distanceSqr < 640.0D * 640.0D;
    }

    @Override
    protected SoundEvent m_7515_() {
        return null;                                                           // only the call (above)
    }

    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return bons.spaceprogram.voices.Voices.sound(this, "hurt", SoundEvents.f_11999_);                                           // GUARDIAN_AMBIENT
    }

    @Override
    protected float m_6121_() {
        return 3.0F;
    }

    @Override
    public float m_6100_() {
        return 0.4F;
    }

    @Override
    protected SoundEvent m_5592_() {
        return bons.spaceprogram.voices.Voices.sound(this, "death", SoundEvents.f_11878_);
    }

    @Override
    public void m_7380_(CompoundTag tag) {
        super.m_7380_(tag);
        tag.m_128405_("LeviathanCellX", this.cellX);
        tag.m_128405_("LeviathanCellZ", this.cellZ);
        tag.m_128405_("LeviathanVariant", this.variant());
        tag.m_128405_("LeviathanSegments", this.segments());
        tag.m_128379_("LeviathanGridPlaced", this.gridPlaced);
    }

    @Override
    public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
        if (tag.m_128441_("LeviathanCellX")) {
            this.cellX = tag.m_128451_("LeviathanCellX");
            this.cellZ = tag.m_128451_("LeviathanCellZ");
            this.homed = true;
            this.gridPlaced = tag.m_128471_("LeviathanGridPlaced");
        }
        if (tag.m_128441_("LeviathanVariant")) {
            this.f_19804_.m_135381_(VARIANT, Math.floorMod(tag.m_128451_("LeviathanVariant"), 5));
            this.f_19804_.m_135381_(SEGMENTS, Mth.m_14045_(tag.m_128451_("LeviathanSegments"), 8, 20));
        }
    }

    /**
     * The Spindrift's wake (A13 c, for the herds lane's behaviour code): the nearest leviathan within 64 blocks gives the
     * point a swarm should drift to so it streams along behind the head like a wake (8-20 blocks behind, a little to one
     * side by the follower's id); null when no leviathan is near. Server side, one box query.
     */
    public static Vec3 wakeTarget(Mob follower) {
        List<SkyLeviathan> near = follower.m_9236_().m_6443_(SkyLeviathan.class, follower.m_20191_().m_82400_(64.0D), l -> l.m_6084_());
        if (near.isEmpty()) {
            return null;
        }
        SkyLeviathan l = near.get(0);
        float yaw = l.m_146908_() * (float) (Math.PI / 180.0);
        double back = 8 + Math.floorMod(follower.m_19879_(), 13);
        double side = (Math.floorMod(follower.m_19879_() * 7, 11) - 5) * 0.9;
        double fx = -Mth.m_14031_(yaw), fz = Mth.m_14089_(yaw);                  // the head's forward (Minecraft yaw)
        return new Vec3(l.m_20185_() - fx * back + fz * side, l.m_20186_() + 1.5, l.m_20189_() - fz * back - fx * side);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "head", 10, state ->
                state.setAndContinue(this.sing() < 40 ? SINGING : CRUISE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
