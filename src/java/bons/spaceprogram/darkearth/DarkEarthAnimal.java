package bons.spaceprogram.darkearth;

import java.util.EnumSet;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The common body of Dark Earth's three kit species: five coat patterns (VARIANT, synced, saved), a behaviour MODE that
 * the clips follow (NORMAL, REST lying down, SPECIAL = the species' own act: graze or stalk, ALERT), the kit's 18 clips
 * on two GeckoLib controllers ("move": idle / variety / walk / run / rest / special / death, its speed matched to the
 * ground speed; "action": attack, interact, hurt, startle, greet, happy, triggered from the server), sound keyframes
 * ("namespace:event/volume/pitch") played where the creature stands, and a death that lasts the death clip.
 * Sources use SRG names for Minecraft members (production Forge 1.20.1); the official name is noted where useful.
 */
public abstract class DarkEarthAnimal extends Animal implements GeoEntity {
    static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.m_135353_(DarkEarthAnimal.class, EntityDataSerializers.f_135028_);
    static final EntityDataAccessor<Integer> MODE = SynchedEntityData.m_135353_(DarkEarthAnimal.class, EntityDataSerializers.f_135028_);
    public static final int NORMAL = 0, REST = 1, SPECIAL = 2, ALERT = 3;
    public static final int PATTERNS = 5;
    /** Ticks a death lasts (vanilla 20): the death clips run 2.4-2.5 s. */
    static final int DEATH_TICKS = 48;

    /** One species' clips and gait numbers (from the kit builder's result: natural ground speeds in blocks/s). */
    public static final class Clips {
        public final String id;
        final RawAnimation idle, alert, groom, rest, quirk, walk, run, special, death;
        final double walkBps, runBps, runAbove, groomS, quirkS;
        final String[] actions = {"attack", "interact", "hurt", "startle", "greet", "happy", "land"};
        final RawAnimation[] actionClips = new RawAnimation[actions.length];

        public Clips(String id, double walkBps, double runBps, double runAbove, double groomS, double quirkS) {
            this.id = id;
            this.walkBps = walkBps;
            this.runBps = runBps;
            this.runAbove = runAbove;
            this.groomS = groomS;
            this.quirkS = quirkS;
            idle = loop("idle");
            alert = loop("idle_alert");
            groom = loop("idle_groom");
            rest = loop("idle_rest");
            quirk = RawAnimation.begin().thenPlay(name("idle_quirk"));
            walk = loop("walk");
            run = loop("run");
            special = loop("special");
            death = RawAnimation.begin().thenPlayAndHold(name("death"));
            for (int i = 0; i < actions.length; i++) {
                actionClips[i] = RawAnimation.begin().thenPlay(name(actions[i]));
            }
        }

        private String name(String clip) {
            return "animation." + id + "." + clip;
        }

        private RawAnimation loop(String clip) {
            return RawAnimation.begin().thenLoop(name(clip));
        }
    }

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    final Clips clips;
    /** Server: ticks left in the current REST / SPECIAL / ALERT mode (0 = until the goal ends it). */
    int modeTicks;
    // client-side idle variety (groom / quirk now and then while standing)
    private RawAnimation idleVariant;
    private int idleUntil;
    private int nextIdle = -1;

    protected DarkEarthAnimal(EntityType<? extends Animal> type, Level level, Clips clips) {
        super(type, level);
        this.clips = clips;
    }

    // ------------------------------------------------------------------ synced state
    @Override
    protected void m_8097_() {                                  // defineSynchedData
        super.m_8097_();
        this.f_19804_.m_135372_(VARIANT, 0);
        this.f_19804_.m_135372_(MODE, NORMAL);
    }

    public int variant() {
        return this.f_19804_.m_135370_(VARIANT);
    }

    public void setVariant(int v) {
        this.f_19804_.m_135381_(VARIANT, Math.floorMod(v, PATTERNS));
    }

    public int mode() {
        return this.f_19804_.m_135370_(MODE);
    }

    /** Sets the mode for a number of ticks (0 = until set again). */
    public void setMode(int mode, int ticks) {
        this.f_19804_.m_135381_(MODE, mode);
        this.modeTicks = ticks;
    }

    @Override
    public void m_7380_(CompoundTag tag) {                      // addAdditionalSaveData
        super.m_7380_(tag);
        tag.m_128405_("Pattern", variant());
    }

    @Override
    public void m_7378_(CompoundTag tag) {                      // readAdditionalSaveData
        super.m_7378_(tag);
        setVariant(tag.m_128451_("Pattern"));
    }

    /** A herd or pack shares a pattern most of the time (three in four), and some of a group are young. */
    static final class Group extends AgeableMob.AgeableMobGroupData {
        final int pattern;

        Group(int pattern, float babyChance) {
            super(babyChance);
            this.pattern = pattern;
        }
    }

    float babyChance() {
        return 0.2F;
    }

    @Override
    public SpawnGroupData m_6518_(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data, CompoundTag tag) {
        int pattern;
        if (data instanceof Group group) {
            pattern = this.f_19796_.m_188501_() < 0.75F ? group.pattern : this.f_19796_.m_188503_(PATTERNS);
        } else {
            pattern = this.f_19796_.m_188503_(PATTERNS);
            data = new Group(pattern, babyChance());
        }
        setVariant(pattern);
        return super.m_6518_(level, difficulty, reason, data, tag);
    }

    // ------------------------------------------------------------------ world rules
    /** Dusk all day: every Dark Earth ground block is as good as grass (Animal prefers grass or light). */
    @Override
    public float m_5610_(BlockPos pos, LevelReader level) {     // getWalkTargetValue
        return level.m_8055_(pos.m_7495_()).m_204336_(BlockTags.f_144274_) ? 10.0F : 0.0F;
    }

    @Override
    public boolean m_6785_(double distance) {                   // removeWhenFarAway: the herds stay
        return false;
    }

    @Override
    public void m_8107_() {                                     // aiStep
        super.m_8107_();
        if (!this.m_9236_().m_5776_() && this.modeTicks > 0 && --this.modeTicks == 0) {
            this.f_19804_.m_135381_(MODE, NORMAL);
        }
    }

    /** The death clip plays out before the body goes (vanilla removes it after 20 ticks). */
    @Override
    protected void m_6153_() {                                  // tickDeath
        ++this.f_20919_;
        if (this.f_20919_ >= DEATH_TICKS && !this.m_9236_().m_5776_() && !this.m_213877_()) {
            this.m_9236_().m_7605_(this, (byte) 60);            // poof particles
            this.m_142687_(Entity.RemovalReason.KILLED);
        }
    }

    /** Server: plays an action clip on every watching client (GeckoLib's triggered animation). */
    public void act(String action) {
        if (!this.m_9236_().m_5776_()) {
            this.triggerAnim("action", action);
        }
    }

    /** Ground speed in blocks per second (from the last tick's move; works for every entity on the client). */
    public double groundSpeed() {
        double dx = this.m_20185_() - this.f_19854_;
        double dz = this.m_20189_() - this.f_19856_;
        return Math.sqrt(dx * dx + dz * dz) * 20.0;
    }

    // ------------------------------------------------------------------ animation
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<DarkEarthAnimal> move = new AnimationController<>(this, "move", 4, this::move);
        move.setSoundKeyframeHandler(event -> keyframeSound(this, event.getKeyframeData().getSound()));
        AnimationController<DarkEarthAnimal> action = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        for (int i = 0; i < clips.actions.length; i++) {
            action.triggerableAnim(clips.actions[i], clips.actionClips[i]);
        }
        action.setSoundKeyframeHandler(event -> keyframeSound(this, event.getKeyframeData().getSound()));
        controllers.add(move);
        controllers.add(action);
    }

    private PlayState move(AnimationState<DarkEarthAnimal> state) {
        AnimationController<DarkEarthAnimal> c = state.getController();
        if (this.m_21224_()) {                                  // isDeadOrDying
            c.setAnimationSpeed(1.0);
            return state.setAndContinue(clips.death);
        }
        int mode = mode();
        if (mode == REST) {
            c.setAnimationSpeed(1.0);
            return state.setAndContinue(clips.rest);
        }
        if (mode == SPECIAL) {
            c.setAnimationSpeed(1.0);
            return state.setAndContinue(clips.special);
        }
        double bps = groundSpeed();
        if (bps > 0.15 * clips.walkBps + 0.05) {
            boolean run = bps > clips.runAbove;
            double natural = run ? clips.runBps : clips.walkBps;
            c.setAnimationSpeed(Math.max(0.5, Math.min(2.5, bps / natural)));
            idleVariant = null;
            return state.setAndContinue(run ? clips.run : clips.walk);
        }
        c.setAnimationSpeed(1.0);
        if (mode == ALERT) {
            idleVariant = null;
            return state.setAndContinue(clips.alert);
        }
        int now = this.f_19797_;
        if (idleVariant != null && now < idleUntil) {
            return state.setAndContinue(idleVariant);
        }
        idleVariant = null;
        if (nextIdle < 0) {
            nextIdle = now + 100 + this.f_19796_.m_188503_(300);
        }
        if (now >= nextIdle) {
            boolean groom = this.f_19796_.m_188499_();
            idleVariant = groom ? clips.groom : clips.quirk;
            idleUntil = now + (int) ((groom ? clips.groomS : clips.quirkS) * 20.0);
            nextIdle = idleUntil + 200 + this.f_19796_.m_188503_(400);
            return state.setAndContinue(idleVariant);
        }
        return state.setAndContinue(clips.idle);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)?");

    /** A clip's sound keyframe, "namespace:event/volume/pitch" (a legal resource location), played locally where the
     *  creature stands; keyframes only fire for creatures being drawn, so nothing far away plays. */
    static void keyframeSound(Entity e, String spec) {
        if (spec == null || spec.isEmpty() || !e.m_9236_().m_5776_()) {
            return;
        }
        String name = spec;
        float volume = 1.0F, pitch = 1.0F;
        String[] s = spec.split("/");
        int n = s.length;
        if (n >= 3 && NUMBER.matcher(s[n - 1]).matches() && NUMBER.matcher(s[n - 2]).matches()) {
            volume = Float.parseFloat(s[n - 2]);
            pitch = Float.parseFloat(s[n - 1]);
            name = String.join("/", java.util.Arrays.copyOf(s, n - 2));
        }
        ResourceLocation id = ResourceLocation.m_135820_(name);   // tryParse
        if (id == null) {
            return;
        }
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(id);
        if (sound == null) {
            return;
        }
        pitch *= 0.95F + 0.1F * ((e.m_19879_() * 37) & 15) / 15.0F;   // every individual a little different
        e.m_9236_().m_7785_(e.m_20185_(), e.m_20186_(), e.m_20189_(), sound, SoundSource.NEUTRAL, volume, pitch, false);
    }

    // ------------------------------------------------------------------ shared goals
    /** Lies down now and then for a while (more at night); never while hurt, hunted or led. */
    static class RestGoal extends Goal {
        final DarkEarthAnimal mob;
        final int chance, minTicks, maxTicks;
        int ticks;

        RestGoal(DarkEarthAnimal mob, int chance, int minTicks, int maxTicks) {
            this.mob = mob;
            this.chance = chance;
            this.minTicks = minTicks;
            this.maxTicks = maxTicks;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
        }

        @Override
        public boolean m_8036_() {                              // canUse
            if (mob.m_6162_() || mob.m_5448_() != null || mob.m_21188_() != null || mob.mode() != NORMAL || !mob.m_20096_()
                    || mob.m_20069_() && !(mob instanceof Grovewalker)) {
                return false;
            }
            int odds = mob.m_9236_().m_46462_() ? chance / 3 : chance;   // isNight
            return mob.f_19796_.m_188503_(this.m_183277_(Math.max(1, odds))) == 0;
        }

        @Override
        public void m_8056_() {                                 // start
            // 2.14.0 (bug sweep O2-10): a goal is ticked every second tick, so the count is halved like vanilla's: rests lasted twice as long
            ticks = this.m_183277_(minTicks + mob.f_19796_.m_188503_(Math.max(1, maxTicks - minTicks)));
            mob.m_21573_().m_26573_();
            mob.setMode(REST, 0);
        }

        @Override
        public boolean m_8045_() {                              // canContinueToUse
            return ticks > 0 && mob.m_21188_() == null && mob.m_5448_() == null && mob.mode() == REST;
        }

        @Override
        public void m_8037_() {                                 // tick
            ticks--;
        }

        @Override
        public void m_8041_() {                                 // stop
            if (mob.mode() == REST) {
                mob.setMode(NORMAL, 0);
            }
        }
    }

    /** The species' own act on the spot (graze): SPECIAL for the clip's length or a few loops of it. */
    static class SpecialGoal extends Goal {
        final DarkEarthAnimal mob;
        final int chance, ticksMin, ticksMax;
        int ticks;

        SpecialGoal(DarkEarthAnimal mob, int chance, int ticksMin, int ticksMax) {
            this.mob = mob;
            this.chance = chance;
            this.ticksMin = ticksMin;
            this.ticksMax = ticksMax;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
        }

        boolean allowedHere() {
            return mob.m_20096_() || mob instanceof Grovewalker;
        }

        @Override
        public boolean m_8036_() {
            return mob.mode() == NORMAL && mob.m_5448_() == null && mob.m_21188_() == null && allowedHere()
                    && mob.f_19796_.m_188503_(this.m_183277_(chance)) == 0;
        }

        @Override
        public void m_8056_() {
            ticks = this.m_183277_(ticksMin + mob.f_19796_.m_188503_(Math.max(1, ticksMax - ticksMin)));   // 2.14.0: as in RestGoal
            mob.m_21573_().m_26573_();
            mob.setMode(SPECIAL, 0);
        }

        @Override
        public boolean m_8045_() {
            return ticks > 0 && mob.m_21188_() == null && mob.m_5448_() == null && mob.mode() == SPECIAL;
        }

        @Override
        public void m_8037_() {
            ticks--;
        }

        @Override
        public void m_8041_() {
            if (mob.mode() == SPECIAL) {
                mob.setMode(NORMAL, 0);
            }
        }
    }

    /** Keeps with its own kind: walks back toward the group's centre when more than {@code range} blocks off it. */
    static class GroupGoal<T extends DarkEarthAnimal> extends Goal {
        final DarkEarthAnimal mob;
        final Class<T> kind;
        final double look, range, speed;
        int next;
        Vec3 centre;

        GroupGoal(DarkEarthAnimal mob, Class<T> kind, double look, double range, double speed) {
            this.mob = mob;
            this.kind = kind;
            this.look = look;
            this.range = range;
            this.speed = speed;
            this.m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean m_8036_() {
            if (--next > 0 || mob.mode() != NORMAL || mob.m_5448_() != null) {
                return false;
            }
            next = this.m_183277_(60 + mob.f_19796_.m_188503_(60));
            List<T> others = mob.m_9236_().m_6443_(kind, mob.m_20191_().m_82400_(look), o -> o != mob && o.m_6084_());
            if (others.isEmpty()) {
                return false;
            }
            double x = 0, y = 0, z = 0;
            for (T o : others) {
                x += o.m_20185_();
                y += o.m_20186_();
                z += o.m_20189_();
            }
            centre = new Vec3(x / others.size(), y / others.size(), z / others.size());
            return mob.m_20182_().m_82557_(centre) > range * range;
        }

        @Override
        public void m_8056_() {
            mob.m_21573_().m_26519_(centre.f_82479_, centre.f_82480_, centre.f_82481_, speed);
        }

        @Override
        public boolean m_8045_() {
            return !mob.m_21573_().m_26571_() && mob.m_20182_().m_82557_(centre) > range * range * 0.25;
        }

        @Override
        public void m_8041_() {
            mob.m_21573_().m_26573_();
        }
    }
}
