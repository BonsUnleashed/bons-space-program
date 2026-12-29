package bons.spaceprogram.thirdkind;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** The Veilwing Seraph: a flying mount, our own since 2.6.10 (2.5.0-2.6.8 it extended Ice and Fire's EntityHippogryph and
 *  needed that mod). Ice and Fire 2.1.13's flight, at its default flight speed (1.0, the pack's setting): on the ground it
 *  walks (ground navigation), now and then (1 in 1200 ticks) or when its target is 3 blocks above it takes off: hovers 40
 *  ticks rising, then flies (flight navigation, FlyingMoveControl) and lands after 200 flying ticks. A wild one hunts
 *  smaller animals and, rarely, a player not in creative; it bites or rakes (the hit lands 6 ticks into the action, the
 *  rake throws the target up). Tamed by eating rabbit's feet that a player dropped (after 4-8 feedings), bred with rabbit
 *  stew (live young, as since 2.5.0), healed with meat; a stick sits / stands it, sneaking with a stick sets or clears
 *  its home (it wanders within 32 blocks of it); sneaking with an empty hand opens its inventory, saddled it carries the
 *  owner. Ridden: jump held takes off, in the air jump climbs and the descend key sinks, the attack key bites or rakes
 *  what the rider looks at within 3 blocks. Takes no fall damage. Not ported (Ice and Fire's own systems): the dragon
 *  flute, villager / animal fear, the hippogryph egg and Ice and Fire's coats. */
public final class Veilwing extends XenoMount {
    public static final Action ANIMATION_EAT = new Action("eat", 25), ANIMATION_SPEAK = new Action("speak", 15),
            ANIMATION_SCRATCH = new Action("scratch", 25), ANIMATION_BITE = new Action("bite", 20);
    private static final Action[] ACTIONS = {ANIMATION_EAT, ANIMATION_BITE, ANIMATION_SPEAK, ANIMATION_SCRATCH};
    private static final EntityDataAccessor<Boolean> HOVERING = SynchedEntityData.m_135353_(Veilwing.class, EntityDataSerializers.f_135035_);
    private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.m_135353_(Veilwing.class, EntityDataSerializers.f_135035_);
    private static final EntityDataAccessor<Integer> COMMAND = SynchedEntityData.m_135353_(Veilwing.class, EntityDataSerializers.f_135028_);
    private static final double HOME_RANGE = 32;
    public float hoverProgress, flyProgress;
    /** Ticks over air (the rigs' take-off clip: "isHovering && airBorneCounter <= 10"). */
    public int airBorneCounter, spacebarTicks, feedings;
    @Nullable
    public BlockPos homePos;
    public boolean hasHomePosition;
    private boolean landNavigator = true, overAir;
    private int flyTicks, hoverTicks;
    /** A12 h (2.6.18, space sweep 7 lane herds, FA-18; the owner picked it): a WILD Veilwing's roost, the highest of nine
     *  ground samples within 24 blocks, taken at its first tick and saved. It flies up there with its own take-off, hover
     *  and flight and sits; its hunts start from the perch. Not the owner's home (homePos): taming forgets the roost. */
    @Nullable
    BlockPos roost;
    private boolean roostChecked, perched;
    private int roostTries;
    /** Where the last tick ended (the hover / fly switch measures real movement; see tick). */
    private double lastTickX = Double.NaN, lastTickZ = Double.NaN;

    public Veilwing(EntityType<? extends Veilwing> type, Level level) {
        super(type, level);
        m_274367_(1F);
    }

    @Override
    protected String rigId() {
        return "veilwing";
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
    protected void m_8097_() {
        super.m_8097_();
        f_19804_.m_135372_(HOVERING, false);
        f_19804_.m_135372_(FLYING, false);
        f_19804_.m_135372_(COMMAND, 0);
    }

    public boolean isHovering() {
        return f_19804_.m_135370_(HOVERING);
    }

    public void setHovering(boolean hovering) {
        f_19804_.m_135381_(HOVERING, hovering);
    }

    public boolean isFlying() {
        return f_19804_.m_135370_(FLYING);
    }

    public void setFlying(boolean flying) {
        f_19804_.m_135381_(FLYING, flying);
    }

    /** 0 stand, 1 sit (the stick). */
    public int getCommand() {
        return f_19804_.m_135370_(COMMAND);
    }

    public void setCommand(int command) {
        f_19804_.m_135381_(COMMAND, command);
        m_21839_(command == 1);
    }

    public boolean canMove() {
        return !m_21827_() && m_6688_() == null && sitProgress == 0 && !inventoryOpen();
    }

    public boolean doesWantToLand() {
        return (flyTicks > 200 || flyTicks > 40 && flyProgress == 0) && !m_20160_();
    }

    // ------------------------------------------------------------------ navigation: walk or fly

    @Override
    protected PathNavigation m_6037_(Level level) {
        return ground(level);
    }

    private PathNavigation ground(Level level) {
        GroundPathNavigation n = new GroundPathNavigation(this, level);
        n.m_7008_(true);
        return n;
    }

    private void switchNavigator(boolean onLand) {
        if (onLand) {
            f_21342_ = new MoveControl(this);
            f_21344_ = ground(m_9236_());
            m_20242_(false);   // FlyingMoveControl leaves no-gravity on; Ice and Fire never took it back
            landNavigator = true;
        } else {
            f_21342_ = new FlyingMoveControl(this, 10, true);
            FlyingPathNavigation n = new FlyingPathNavigation(this, m_9236_());
            n.m_7008_(true);
            f_21344_ = n;
            landNavigator = false;
            // 2.6.17 (bug sweep A1): no gravity while in the air, as FlyingMoveControl does for a Veilwing flying on its own.
            // A ridden take-off never reached FlyingMoveControl's MOVE_TO, so the flag stayed off and a dedicated server
            // with allow-flight=false (the vanilla default) kicked the rider after 4 s ("Flying is not enabled": vanilla's
            // floating-vehicle check skips only no-gravity vehicles). The air branches of travel use no gravity anyway;
            // landing clears the flag above. Set only at this switch, never per tick (Cosmic Horizons' zero-g keeps its say).
            m_20242_(true);
        }
    }

    @Override
    protected void m_8099_() {
        f_21345_.m_25352_(1, new FloatGoal(this));
        f_21345_.m_25352_(2, new SitWhenOrderedToGoal(this));
        f_21345_.m_25352_(3, new MeleeAttackGoal(this, 1.2, true));
        f_21345_.m_25352_(4, new BreedGoal(this, 1.0));
        f_21345_.m_25352_(5, new TemptGoal(this, 1.0, Ingredient.m_204132_(MountContent.VEILWING_TEMPT), false));
        f_21345_.m_25352_(6, new WaterAvoidingRandomFlyingGoal(this, 1.0));
        f_21345_.m_25352_(7, new GroundWander(this, 1.0));
        f_21345_.m_25352_(8, new LookAtPlayerGoal(this, LivingEntity.class, 6F));
        f_21345_.m_25352_(8, new RandomLookAroundGoal(this));
        f_21346_.m_25352_(1, new OwnerHurtByTargetGoal(this));
        f_21346_.m_25352_(2, new OwnerHurtTargetGoal(this));
        f_21346_.m_25352_(3, new HurtByTargetGoal(this));
        f_21346_.m_25352_(4, new TameFeeding(this));
        f_21346_.m_25352_(5, new Prey<>(this, LivingEntity.class, 20, e -> !(e instanceof AbstractHorse) && e.m_6084_()));
        f_21346_.m_25352_(5, new Prey<>(this, Player.class, 350, e -> !((Player) e).m_7500_()));
    }

    @Override
    public boolean m_6898_(ItemStack stack) {
        return stack.m_204117_(MountContent.VEILWING_BREED);
    }

    @Override
    public int m_213860_() {
        return 10;
    }

    // ------------------------------------------------------------------ flight (Ice and Fire's hippogryph, both sides)

    @Override
    public void m_8107_() {
        super.m_8107_();
        Level level = m_9236_();
        boolean server = !level.f_46443_;
        if (level.m_46791_() == Difficulty.PEACEFUL && m_5448_() instanceof Player) m_6710_(null);
        if (server) {
            if (m_21827_() && (getCommand() != 1 || m_6688_() != null)) m_21839_(false);
            if (!m_21827_() && getCommand() == 1 && m_6688_() == null) m_21839_(true);
            if (m_21827_()) m_21573_().m_26573_();
        }
        LivingEntity target = m_5448_();
        Action action = getAnimation();
        if (server && target != null && getAnimationTick() == 6 && m_20280_(target) < 8) {
            if (action == ANIMATION_BITE) {
                target.m_6469_(level.m_269111_().m_269333_(this), (int) m_21051_(Attributes.f_22281_).m_22135_());
            } else if (action == ANIMATION_SCRATCH) {
                target.m_6469_(level.m_269111_().m_269333_(this), (int) m_21051_(Attributes.f_22281_).m_22135_());
                target.f_19864_ = true;
                float f = Mth.m_14116_(.5F);
                target.m_20256_(target.m_20184_().m_82520_(-.5 / f, 1, -.5 / f));
                target.m_20256_(target.m_20184_().m_82542_(.5, 1, .5));
                if (target.m_20096_()) target.m_20256_(target.m_20184_().m_82520_(0, .3, 0));
            }
        }
        if (server && !overAir && m_21573_().m_26571_() && target != null && target.m_20186_() - 3 > m_20186_()
                && m_217043_().m_188503_(15) == 0 && canMove() && !isHovering() && !isFlying()) {
            setHovering(true);
            hoverTicks = 0;
            flyTicks = 0;
        }
        if (overAir) airBorneCounter++;
        else airBorneCounter = 0;
        if (!canMove() && target != null) m_6710_(null);
        if (!canMove()) m_21573_().m_26573_();
        boolean sitting = m_21827_() && !isHovering() && !isFlying();
        if (sitting && sitProgress < 20) sitProgress += .5F;
        else if (!sitting && sitProgress > 0) sitProgress -= .5F;
        boolean hovering = isHovering();
        if (hovering && hoverProgress < 20) hoverProgress += .5F;
        else if (!hovering && hoverProgress > 0) hoverProgress -= .5F;
        boolean flying = isFlying() || isHovering() && airBorneCounter > 10;
        if (flying && flyProgress < 20) flyProgress += .5F;
        else if (!flying && flyProgress > 0) flyProgress -= .5F;
        if (flying && landNavigator) switchNavigator(false);
        if (!flying && !landNavigator) switchNavigator(true);
        if ((flying || hovering) && !doesWantToLand() && m_6688_() == null) m_20256_(m_20184_().m_82520_(0, m_20069_() ? .16 : .08, 0));
        if ((flying || hovering) && f_19797_ % 20 == 0 && overAir)
            m_5496_(bons.spaceprogram.voices.Voices.own(this, SoundEvents.f_11893_), m_6121_() * 2F, .6F + f_19796_.m_188501_() * .6F * m_6100_());   // Ice and Fire: flap noise distance 4 / 2
        if (m_20096_() && doesWantToLand() && (isFlying() || isHovering())) {
            setFlying(false);
            setHovering(false);
        }
        if (isHovering()) {
            if (m_21827_()) setHovering(false);
            hoverTicks++;
            if (doesWantToLand()) {
                m_20256_(m_20184_().m_82520_(0, -.05, 0));
            } else {
                if (m_6688_() == null) m_20256_(m_20184_().m_82520_(0, .08, 0));
                if (hoverTicks > 40) {
                    if (!m_6162_()) setFlying(true);
                    setHovering(false);
                    hoverTicks = 0;
                    flyTicks = 0;
                }
            }
        }
        if (m_21827_()) m_21573_().m_26573_();
        if (m_20096_() && flyTicks != 0) flyTicks = 0;
        if (isFlying() && doesWantToLand() && m_6688_() == null) {
            setHovering(false);
            if (m_20096_()) flyTicks = 0;
            setFlying(false);
        }
        if (isFlying()) flyTicks++;
        if ((isHovering() || isFlying()) && m_21827_()) {
            setFlying(false);
            setHovering(false);
        }
        if (m_20160_() && isGoingDown() && m_20096_()) {
            setHovering(false);
            setFlying(false);
        }
        // 2.6.18 (lane herds): a wild one roosts (A12 h) and stays on the ground in Glacio's ice fall (A12 j, FA-24)
        boolean iceFall = server && level.m_46471_() && "cosmos:glacio_lands".equals(level.m_46472_().m_135782_().toString())
                && WildConfig.behaviour();
        if (server && !m_21824_() && WildConfig.behaviour()) roost(level, iceFall);
        // Ice and Fire took off below y -1 (its pre-1.18 void); 2.6.10: below the world's floor only (deep caves are not void)
        if (server && m_217043_().m_188503_(1200) == 0 && !m_21827_() && !isFlying() && m_20197_().isEmpty() && !m_6162_()
                && !isHovering() && canMove() && !overAir && !perched && !(iceFall && !m_21824_()) || m_20186_() < level.m_141937_()) {
            setHovering(true);
            hoverTicks = 0;
            flyTicks = 0;
        }
        if (target != null && !m_20197_().isEmpty() && m_269323_() != null && m_20197_().contains(m_269323_())) m_6710_(null);
    }

    @Override
    public void m_8119_() {
        super.m_8119_();
        overAir = m_9236_().m_46859_(BlockPos.m_274561_(m_146903_(), m_20191_().f_82289_ - 1, m_146907_()));
        if (isGoingUp()) {
            if (airBorneCounter == 0) m_20256_(m_20184_().m_82520_(0, .02, 0));
            if (!isFlying() && !isHovering()) spacebarTicks += 2;
        } else if (riderDismounts() && (isFlying() || isHovering())) {
            setFlying(false);
            setHovering(false);
        }
        LivingEntity rider = m_6688_();
        if (riderAttacks() && rider instanceof Player p) {
            LivingEntity hit = lookedAt(p, 3);
            Action action = getAnimation();
            if (action != ANIMATION_BITE && action != ANIMATION_SCRATCH) startAction(f_19796_.m_188499_() ? ANIMATION_SCRATCH : ANIMATION_BITE);
            if (hit != null && !m_9236_().f_46443_ && getAnimationTick() >= 10 && getAnimationTick() < 13)
                hit.m_6469_(m_9236_().m_269111_().m_269333_(this), (int) m_21051_(Attributes.f_22281_).m_22135_());
        }
        if (rider != null && rider.m_6144_()) rider.m_8127_();
        // horizontal movement since the last tick. Ice and Fire read the motion vector, but a mount a player rides is moved
        // by the rider's client and its server only gets positions: the server never left "hovering" in forward flight
        // (its 40-tick switch to flying was undone in the same tick) and other players saw the hover pose
        double dx = m_20185_() - lastTickX, dz = m_20189_() - lastTickZ;
        lastTickX = m_20185_();
        lastTickZ = m_20189_();
        double motion = Double.isNaN(dx) || Double.isNaN(dz) ? 0 : dx * dx + dz * dz;
        if (isFlying() && !isHovering() && rider != null && overAir && motion < .01F) {
            setHovering(true);
            setFlying(false);
        }
        if (isHovering() && !isFlying() && rider != null && overAir && motion > .01F) {
            setFlying(true);
            setHovering(false);
        }
        if (spacebarTicks > 0) spacebarTicks--;
        if (spacebarTicks > 10 && m_269323_() != null && m_20197_().contains(m_269323_()) && !isFlying() && !isHovering()) setHovering(true);
        LivingEntity target = m_5448_();
        if (target != null && m_20202_() == null && !target.m_6084_()) m_6710_(null);
    }

    /** What the rider looks at within dist blocks (Ice and Fire's riderLookingAtEntity), never the mount, the rider or the
     *  rider's own pets. */
    @Nullable
    private LivingEntity lookedAt(Player rider, double dist) {
        Vec3 eye = rider.m_20299_(1F);
        Vec3 view = rider.m_20252_(1F).m_82490_(dist);
        AABB box = rider.m_20191_().m_82369_(view).m_82400_(1);
        // 2.6.17 (bug sweep A2): another player only when the rider may hurt them (Player.canHarmPlayer: the server's pvp
        // setting, the scoreboard team's friendly fire). The bite is a mob attack, so the player-vs-player check in
        // ServerPlayer.hurt never ran: a rider bit other players on a pvp=false server, and teammates.
        // 2.6.17 (bug sweep, the owner 2026-11-22 "fix it"): never the rider's own pets (OwnableEntity owned by the rider:
        // tamed wolves, cats, parrots, horses, other Veilwings, modded pets). The look passes through them, so a wolf at
        // the rider's side no longer takes the bite meant for the mob behind it; vanilla pets never attack their owner's
        // other pets either. Other players' pets and wild animals are bitten as before.
        UUID riderId = rider.m_20148_();                                                     // getUUID
        EntityHitResult hit = ProjectileUtil.m_37287_(rider, eye, eye.m_82549_(view), box,
                e -> e != this && e != rider && e instanceof LivingEntity && e.m_6087_() && e.m_6084_()
                        && !(e instanceof Player other && !rider.m_7099_(other))
                        && !(e instanceof OwnableEntity pet && riderId.equals(pet.m_21805_())), dist * dist);   // getOwnerUUID
        return hit != null && hit.m_82443_() instanceof LivingEntity l ? l : null;
    }

    @Override
    public void m_7023_(Vec3 input) {
        if (m_6109_()) {
            if (m_20069_()) {
                m_19920_(.02F, input);
                m_6478_(MoverType.SELF, m_20184_());
                m_20256_(m_20184_().m_82490_(.8F));
            } else if (m_20077_()) {
                m_19920_(.02F, input);
                m_6478_(MoverType.SELF, m_20184_());
                m_20256_(m_20184_().m_82490_(.5));
            } else if (!isFlying() && !isHovering()) {
                super.m_7023_(input);
            } else {
                m_19920_(.1F, input);
                m_6478_(MoverType.SELF, m_20184_());
                m_20256_(m_20184_().m_82490_(.9));
            }
        } else {
            super.m_7023_(input);
        }
    }

    @Override
    protected void m_274498_(Player player, Vec3 input) {
        super.m_274498_(player, input);
        if (m_6109_()) {
            float vertical = isGoingUp() ? .2F : isGoingDown() ? -.2F : 0F;
            if (!isFlying() && !isHovering()) vertical = (float) input.f_82480_;
            m_20256_(m_20184_().m_82520_(0, vertical, 0));
        }
    }

    @Override
    protected float m_245547_(Player player) {
        return !isFlying() && !isHovering() ? (float) m_21133_(Attributes.f_22279_) * .75F : (float) m_21133_(Attributes.f_22280_);
    }

    /** The rider's feet 1.05 above the mount's (rig seat). */
    @Override
    protected void m_19956_(Entity passenger, Entity.MoveFunction move) {
        super.m_19956_(passenger, move);
        if (m_20363_(passenger)) {
            f_20883_ = m_146908_();
            m_5616_(passenger.m_6080_());
            m_5618_(passenger.m_146908_());
        }
        passenger.m_6034_(m_20185_(), m_20186_() + 1.05F, m_20189_());
    }

    /** No fall damage (Ice and Fire's hippogryph never counted its falls). */
    @Override
    protected void m_7840_(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    /** The melee goal's hit starts a bite or a rake; the hit lands 6 ticks in (aiStep). */
    @Override
    public boolean m_7327_(Entity target) {
        Action action = getAnimation();
        if (action != ANIMATION_SCRATCH && action != ANIMATION_BITE) {
            startAction(m_217043_().m_188499_() ? ANIMATION_SCRATCH : ANIMATION_BITE);
            return false;
        }
        return true;
    }

    @Override
    public InteractionResult m_6071_(Player player, InteractionHand hand) {
        ItemStack held = player.m_21120_(hand);
        boolean client = m_9236_().f_46443_;
        if (m_21824_() && m_21830_(player)) {
            if (held.m_204117_(MountContent.VEILWING_BREED) && m_146764_() == 0 && !m_27593_()) {
                m_27595_(player);
                m_5496_(bons.spaceprogram.voices.Voices.own(this, SoundEvents.f_11912_), 1F, 1F);
                if (!player.m_7500_()) held.m_41774_(1);
                return InteractionResult.SUCCESS;
            }
            if (held.m_150930_(Items.f_42398_)) {
                if (!client) {
                    if (player.m_6144_()) {
                        if (hasHomePosition) {
                            hasHomePosition = false;
                            player.m_5661_(Component.m_237110_("bons_space_program.mount.home_removed", m_5446_()), true);
                        } else {
                            homePos = BlockPos.m_274446_(bons.spaceprogram.companions.CompanionNav.spot(this));   // 2.14.0: aboard a ship, a place of the ship
                            hasHomePosition = true;
                            player.m_5661_(Component.m_237110_("bons_space_program.mount.home_set", m_5446_(), m_20183_().m_123341_(),
                                    m_20183_().m_123342_(), m_20183_().m_123343_()), true);
                        }
                    } else {
                        setCommand(getCommand() == 1 ? 0 : 1);
                        player.m_5661_(Component.m_237110_("bons_space_program.mount." + (getCommand() == 1 ? "sit" : "stand"), m_5446_()), true);
                    }
                }
                return InteractionResult.m_19078_(client);
            }
            FoodProperties food = held.m_41720_().m_41472_() ? held.m_41720_().m_41473_() : null;
            if (food != null && food.m_38746_() && m_21223_() < m_21233_()) {
                if (!client) {
                    m_5634_(5F);
                    m_5496_(bons.spaceprogram.voices.Voices.own(this, SoundEvents.f_11912_), 1F, 1F);
                    crumbs(held);
                    if (!player.m_7500_()) held.m_41774_(1);
                }
                return InteractionResult.m_19078_(client);
            }
            if (held.m_41619_()) {
                if (player.m_6144_()) {
                    openInventory(player);
                    return InteractionResult.m_19078_(client);
                }
                if (m_6254_() && !m_6162_() && !player.m_20159_()) {
                    if (!client) player.m_7998_(this, true);
                    return InteractionResult.m_19078_(client);
                }
            }
        }
        return super.m_6071_(player, hand);
    }

    // ------------------------------------------------------------------ save / load (Ice and Fire's keys)

    @Override
    public void m_7380_(CompoundTag tag) {
        super.m_7380_(tag);
        tag.m_128379_("Hovering", isHovering());
        tag.m_128379_("Flying", isFlying());
        tag.m_128405_("Feedings", feedings);
        tag.m_128379_("HasHomePosition", hasHomePosition);
        if (homePos != null && hasHomePosition) {
            tag.m_128405_("HomeAreaX", homePos.m_123341_());
            tag.m_128405_("HomeAreaY", homePos.m_123342_());
            tag.m_128405_("HomeAreaZ", homePos.m_123343_());
        }
        tag.m_128405_("Command", getCommand());
        if (roost != null) {   // 2.6.18 (lane herds): a wild one's roost
            tag.m_128405_("BonsRoostX", roost.m_123341_());
            tag.m_128405_("BonsRoostY", roost.m_123342_());
            tag.m_128405_("BonsRoostZ", roost.m_123343_());
        }
    }

    /** 2.6.18 (lane herds): a tamed Veilwing forgets its wild roost (its owner's home, set with a stick, is its own). */
    @Override
    public void m_7105_(boolean tame) {
        super.m_7105_(tame);
        if (tame) {
            roost = null;
            perched = false;
        }
    }

    @Override
    public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
        setHovering(tag.m_128471_("Hovering"));
        setFlying(tag.m_128471_("Flying"));
        // 2.6.17 (bug sweep A1): Entity.load restored NoGravity before this. A Veilwing saved in the tick between landing
        // and its switch back to the ground navigator kept the flag with neither Flying nor Hovering, and nothing would
        // clear it again (the clear happens only at that switch): it would hang in the air. One that loads in flight gets
        // the flag back from its switch to the air navigator.
        if (!isFlying() && !isHovering()) m_20242_(false);
        feedings = tag.m_128451_("Feedings");
        hasHomePosition = tag.m_128471_("HasHomePosition");
        homePos = hasHomePosition && tag.m_128441_("HomeAreaX")
                ? new BlockPos(tag.m_128451_("HomeAreaX"), tag.m_128451_("HomeAreaY"), tag.m_128451_("HomeAreaZ")) : null;
        if (homePos == null) hasHomePosition = false;
        setCommand(tag.m_128451_("Command"));
        if (m_21827_()) sitProgress = 20F;
        roost = !m_21824_() && tag.m_128441_("BonsRoostX")
                ? new BlockPos(tag.m_128451_("BonsRoostX"), tag.m_128451_("BonsRoostY"), tag.m_128451_("BonsRoostZ")) : null;
        roostChecked = roost != null;
    }

    @Override
    public AgeableMob m_142606_(ServerLevel level, AgeableMob mate) {
        return Strains.inherit(this, mate, MountContent.VEILWING.get().m_20615_(level));
    }

    @Override
    public boolean m_7848_(net.minecraft.world.entity.animal.Animal other) {
        return other instanceof Veilwing && super.m_7848_(other);
    }

    @Nullable
    @Override
    protected SoundEvent m_7515_() {
        return MountContent.VEILWING_AMBIENT.get();
    }

    @Nullable
    @Override
    protected SoundEvent m_7975_(DamageSource source) {
        return MountContent.VEILWING_HURT.get();
    }

    @Nullable
    @Override
    protected SoundEvent m_5592_() {
        return MountContent.VEILWING_DEATH.get();
    }

    /** A tame Veilwing may attack a target unless it is a villager, a golem, a player or someone's pet. */
    /**
     * 2.14.0: what a tame one goes for because its owner hit it, or was hit by it (vanilla's default is anything: one stray hit, and
     * it killed the owner's own horse). Whatever is after the owner; players as a wolf does; else what its hunts may take, no tame horse.
     */
    @Override
    public boolean m_7757_(LivingEntity target, LivingEntity owner) {
        if (m_7307_(target)) return false;
        if (target instanceof Player p) return !(owner instanceof Player o) || o.m_7099_(p);
        if (target instanceof net.minecraft.world.entity.Mob m && m.m_5448_() == owner) return true;
        return tameMayAttack(target) && !(target instanceof AbstractHorse h && h.m_30614_());
    }

    static boolean tameMayAttack(Entity e) {
        if (e instanceof AbstractVillager || e instanceof AbstractGolem || e instanceof Player) return false;
        return !(e instanceof TamableAnimal t) || !t.m_21824_();
    }

    // ------------------------------------------------------------------ 2.6.18 (space sweep 7, lane herds): the roost

    /** A12 h, once a tick on the server for a wild one (cheap: the work runs once every 2 s): pick the roost at the first
     *  tick (nine heightmap reads of loaded columns), fly there when away from it (its own take-off and flight), sit while on
     *  it. A hunt has the say (the perch waits); ridden, sitting or in Glacio's ice fall it does nothing. Twenty flights
     *  that never arrive (40 s) give the roost up for a new one. How often it attacks a player is unchanged (Prey). */
    private void roost(Level level, boolean iceFall) {
        if (!roostChecked) {
            roostChecked = true;
            if (roost == null) roost = pickRoost(level);
        }
        boolean wasPerched = perched;
        perched = false;
        LivingEntity prey = m_5448_();
        // from the perch it drops onto its prey: a ground path cannot leave a spire, so it takes off when the prey is below
        if (prey != null && wasPerched && m_20096_() && prey.m_20186_() < m_20186_() - 3 && !isHovering() && !isFlying() && canMove()) {
            setHovering(true);
            hoverTicks = 0;
            flyTicks = 0;
        }
        if (roost == null || m_6688_() != null || m_21827_() || prey != null || m_6162_()) return;
        double dx = roost.m_123341_() + .5 - m_20185_(), dz = roost.m_123343_() + .5 - m_20189_(), dy = roost.m_123342_() - m_20186_();
        double flat = dx * dx + dz * dz;
        if (flat < 9 && dy > -2.5 && dy < 1.5 && m_20096_()) {
            roostTries = 0;
            perched = true;
            m_21573_().m_26573_();
            return;
        }
        // in the air it steers itself to the spire (no path): a flying Veilwing gets 0.08 of lift a tick, so a path to the
        // spire's top climbed past it (rigs 1 and 2); level with it 2.5 over the top it closes in, and over its centre it
        // stops flying and drops onto it. A hunt takes over at once (the roost waits, above).
        if ((isFlying() || isHovering()) && !iceFall) {
            m_21573_().m_26573_();
            flyTicks = Math.min(flyTicks, 150);   // it lands where it means to, not after 200 flying ticks
            double dist = Math.sqrt(flat);
            if (dist < .9 && dy > -4 && dy < 1) {
                setFlying(false);
                setHovering(false);
                m_20256_(new Vec3(dx * .2, -.15, dz * .2));
                return;
            }
            double h = Math.min(.3, dist * .1) / Math.max(dist, 1e-3);
            double vy = dist < 3 ? Math.max(-.25, Math.min(.1, (dy + .5) * .1)) : Math.max(-.25, Math.min(.25, (dy + 2.5) * .08));
            m_20256_(new Vec3(dx * h, vy, dz * h));
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            m_146922_(yaw);
            f_20883_ = yaw;
            return;
        }
        if (iceFall || (f_19797_ + m_19879_()) % 20 != 0) return;
        // on the ground away from its roost: take off for it (every 20 ticks a try; 40 tries on the ground give it up)
        if (++roostTries > 40) {
            roost = pickRoost(level);
            roostTries = 0;
            return;
        }
        if (m_20096_() && canMove()) {
            setHovering(true);
            hoverTicks = 0;
            flyTicks = 0;
        }
    }

    /** The highest of nine ground samples within 24 blocks (a 3 x 3 grid 24 apart), at least 4 blocks over the Veilwing,
     *  on a sturdy top with room for it; null when none is (it lives as before). Loaded columns only. */
    @Nullable
    private BlockPos pickRoost(Level level) {
        BlockPos best = null;
        int bx = m_146903_(), bz = m_146907_();
        for (int ox = -24; ox <= 24; ox += 24) {
            for (int oz = -24; oz <= 24; oz += 24) {
                int x = bx + ox, z = bz + oz;
                BlockPos column = new BlockPos(x, m_146904_(), z);
                if (!level.m_46749_(column)) continue;
                int top = level.m_6924_(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockPos feet = new BlockPos(x, top, z);
                BlockPos floor = feet.m_7495_();
                if (top < m_146904_() + 4 || !level.m_8055_(floor).m_60783_(level, floor, net.minecraft.core.Direction.UP)
                        || !level.m_6425_(floor).m_76178_() || !level.m_46859_(feet.m_6630_(2))) continue;
                if (best == null || top > best.m_123342_()) best = feet;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ goals (Ice and Fire's hippogryph AI)

    /** On the ground, now and then (1 in 20 checks): a stroll within 10 blocks; with a home, back within 32 of it. */
    static final class GroundWander extends Goal {
        private final Veilwing v;
        private final double speed;
        private double x, y, z;

        GroundWander(Veilwing v, double speed) {
            this.v = v;
            this.speed = speed;
            m_7021_(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean m_8036_() {
            if (!v.canMove() || v.isFlying() || v.isHovering() || v.perched || v.m_217043_().m_188503_(20) != 0) return false;
            Vec3 t = DefaultRandomPos.m_148403_(v, 10, 7);
            if (t == null) return false;
            if (v.hasHomePosition && v.homePos != null) {
                Vec3 home = bons.spaceprogram.companions.CompanionNav.world(v.m_9236_(), Vec3.m_82512_(v.homePos), "");
                if (home != null && t.m_82557_(home) > HOME_RANGE * HOME_RANGE) t = v.m_20182_().m_82549_(home.m_82546_(v.m_20182_()).m_82541_().m_82490_(8));
            }
            x = t.f_82479_;
            y = t.f_82480_;
            z = t.f_82481_;
            return true;
        }

        @Override
        public boolean m_8045_() {
            return !v.m_21573_().m_26571_();
        }

        @Override
        public void m_8056_() {
            v.m_21573_().m_26519_(x, y, z, speed);
        }
    }

    /** Ice and Fire's hippogryph target rule: never its own kind, only something no wider than itself; a player only when
     *  wild; otherwise an animal (a tame one: only what tameMayAttack allows). */
    static final class Prey<T extends LivingEntity> extends NearestAttackableTargetGoal<T> {
        private final Veilwing v;

        Prey(Veilwing v, Class<T> type, int chance, Predicate<LivingEntity> rule) {
            super(v, type, chance, false, false, rule);
            this.v = v;
        }

        @Override
        public boolean m_8036_() {
            // 2.6.18 (lane herds, A12 h / j): a wild one hunts animals twice as often at dusk and by night (from its roost);
            // the player rule (its own Prey goal, 1 in 350) is not touched
            boolean found = super.m_8036_();
            if (!found && f_26048_ != Player.class && !v.m_21824_() && WildConfig.behaviour() && WildLife.duskOrNight(v.m_9236_())) found = super.m_8036_();
            if (!found || f_26050_ == null || f_26050_.getClass() == v.getClass() || v.m_20205_() < f_26050_.m_20205_()) return false;
            if (f_26050_ instanceof Player) return !v.m_21824_();
            if (!v.m_21830_(f_26050_) && v.canMove() && f_26050_ instanceof Animal) return !v.m_21824_() || tameMayAttack(f_26050_);
            return false;
        }
    }

    /** Taming: a wild Veilwing goes for rabbit's feet lying within its follow range, eats them (+4 health); after more than
     *  3 feedings (always after 8, else 1 in 3 each time) it accepts the player who dropped the foot and sits. */
    static final class TameFeeding extends TargetGoal {
        private final Veilwing v;
        @Nullable
        private ItemEntity item;

        TameFeeding(Veilwing v) {
            super(v, false, false);
            this.v = v;
        }

        @Override
        public boolean m_8036_() {
            if (v.m_217043_().m_188503_(20) != 0 || !v.canMove()) return false;
            return find();
        }

        private boolean find() {
            double r = m_7623_();
            List<ItemEntity> items = v.m_9236_().m_6443_(ItemEntity.class, v.m_20191_().m_82377_(r, 4, r),
                    i -> !i.m_32055_().m_41619_() && i.m_32055_().m_204117_(MountContent.VEILWING_TAME));
            if (items.isEmpty()) return false;
            items.sort(Comparator.comparingDouble(v::m_20280_));
            item = items.get(0);
            return true;
        }

        @Override
        public void m_8056_() {
            if (item != null) v.m_21573_().m_26519_(item.m_20185_(), item.m_20186_(), item.m_20189_(), 1.0);
            super.m_8056_();
        }

        @Override
        public void m_8037_() {
            super.m_8037_();
            if (item == null || !item.m_6084_()) {
                m_8041_();
                return;
            }
            double reach = v.m_20205_() * 2F * v.m_20205_() * 2F + item.m_20205_();
            if (reach >= v.m_20280_(item)) {
                // a copy set back, so the clients see the stack shrink (Ice and Fire shrank it in place: not synced)
                ItemStack rest = item.m_32055_().m_41777_();
                rest.m_41774_(1);
                item.m_32045_(rest);
                v.m_5496_(bons.spaceprogram.voices.Voices.own(v, SoundEvents.f_11912_), 1F, 1F);
                v.startAction(ANIMATION_EAT);
                v.feedings++;
                v.m_5634_(4F);
                if (v.feedings > 3 && (v.feedings > 7 || v.m_217043_().m_188503_(3) == 0) && !v.m_21824_()
                        && item.m_19749_() instanceof Player owner && v.tryTame(owner)) {
                    v.m_6710_(null);
                    v.setCommand(1);
                }
                m_8041_();
            } else {
                find();
            }
        }

        @Override
        public boolean m_8045_() {
            return !v.m_21573_().m_26571_();
        }
    }
}
