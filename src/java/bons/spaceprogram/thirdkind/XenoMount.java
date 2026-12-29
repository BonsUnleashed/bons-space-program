package bons.spaceprogram.thirdkind;

import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.util.GeckoLibUtil;

/** 2.6.10: the Bellback's and the Veilwing's own mount base (before: Ice and Fire's EntityHippocampus / EntityHippogryph).
 *  What both shared there lives here: a tameable mount (TamableAnimal) with an 18-slot inventory (0 saddle, 1 chest, 2
 *  armour, 3-17 chest storage), the rider's input and rotation, the rider's control byte (up / down / attack / dismount
 *  keys, MountControls -> MountNet), Citadel-style actions (getAnimation() == a public static Action field, which
 *  XenoClient.LegacyAnimator reads by name for the rigs' "animation == SPEAK" states) and the GeckoLib controllers.
 *  Saves under Ice and Fire's keys (Variant, Chested, Saddled, Armor, Items with Slot; Owner / Sitting are TamableAnimal's),
 *  so a mount saved by 2.6.8 loads with its owner, saddle, chest and items, and a rollback reads 2.6.10's saves.
 *  Differences from Ice and Fire, on purpose: persistent only when tame (wild ones count toward the creature cap), armour =
 *  the registered base or the armour item's, whichever is higher (Ice and Fire overwrote the base with 0 / 10 / 20 / 30),
 *  the sitting pose is synced (the client never knew a hippocampus sat), the inventory is dropped once from dropEquipment,
 *  taming goes through Forge's animal-tame event with hearts / smoke. */
public abstract class XenoMount extends TamableAnimal implements Saddleable, ContainerListener, GeoEntity, XenoVariant {
    public static final int SLOT_SADDLE = 0, SLOT_CHEST = 1, SLOT_ARMOR = 2, FIRST_STORAGE = 3, SLOTS = 18;
    private static final EntityDataAccessor<Boolean> SADDLED = SynchedEntityData.m_135353_(XenoMount.class, EntityDataSerializers.f_135035_);
    private static final EntityDataAccessor<Boolean> CHESTED = SynchedEntityData.m_135353_(XenoMount.class, EntityDataSerializers.f_135035_);
    private static final EntityDataAccessor<Integer> ARMOR_TIER = SynchedEntityData.m_135353_(XenoMount.class, EntityDataSerializers.f_135028_);
    private static final EntityDataAccessor<Byte> CONTROL = SynchedEntityData.m_135353_(XenoMount.class, EntityDataSerializers.f_135027_);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.m_135353_(XenoMount.class, EntityDataSerializers.f_135028_);
    private static final EntityDataAccessor<Integer> XENO_VARIANT = SynchedEntityData.m_135353_(XenoMount.class, EntityDataSerializers.f_135028_);

    /** One timed action (an attack, a call): its synced id is its index in actions() + 1. */
    public static final class Action {
        final String name;
        final int length;

        Action(String name, int length) {
            this.name = name;
            this.length = length;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public final SimpleContainer inventory = new SimpleContainer(SLOTS);
    /** 0..20, half a step a tick towards sitting (the rigs' "sitProgress > 10"). */
    public float sitProgress;
    private final double armorBase;
    private int actionTick;
    private int legacyCoat;   // Ice and Fire's "Variant" (its own coat): kept so a rollback finds it again
    private LazyOptional<?> itemHandler;
    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);

    protected XenoMount(EntityType<? extends XenoMount> type, Level level) {
        super(type, level);
        inventory.m_19164_(this);
        itemHandler = LazyOptional.of(() -> new InvWrapper(inventory));
        var armor = m_21051_(Attributes.f_22284_);
        armorBase = armor == null ? 0 : armor.m_22115_();
    }

    /** The rig / model / animation id. */
    protected abstract String rigId();

    /** Every action this mount can play, in synced-id order. */
    protected abstract Action[] actions();

    /** The call played with the ambient and hurt sounds. */
    protected abstract Action speakAction();

    // ------------------------------------------------------------------ synced state

    @Override
    protected void m_8097_() {
        super.m_8097_();
        f_19804_.m_135372_(SADDLED, false);
        f_19804_.m_135372_(CHESTED, false);
        f_19804_.m_135372_(ARMOR_TIER, 0);
        f_19804_.m_135372_(CONTROL, (byte) 0);
        f_19804_.m_135372_(ACTION, 0);
        f_19804_.m_135372_(XENO_VARIANT, -1);
    }

    @Override
    public void m_7350_(EntityDataAccessor<?> key) {
        super.m_7350_(key);
        if (ACTION.equals(key)) actionTick = 0;
    }

    @Override
    public boolean m_6254_() {
        return f_19804_.m_135370_(SADDLED);
    }

    public boolean isSaddled() {
        return m_6254_();
    }

    public boolean isChested() {
        return f_19804_.m_135370_(CHESTED);
    }

    public int armorTier() {
        return f_19804_.m_135370_(ARMOR_TIER);
    }

    public byte getControlState() {
        return f_19804_.m_135370_(CONTROL);
    }

    public void setControlState(byte state) {
        f_19804_.m_135381_(CONTROL, state);
    }

    /** The rider holds jump (the rigs' "isGoingUp"). */
    public boolean isGoingUp() {
        return (getControlState() & 1) != 0;
    }

    /** The rider holds the descend key (the rigs' "isGoingDown"). */
    public boolean isGoingDown() {
        return (getControlState() & 2) != 0;
    }

    public boolean riderAttacks() {
        return (getControlState() & 4) != 0;
    }

    public boolean riderDismounts() {
        return (getControlState() & 8) != 0;
    }

    @Override
    public int xenoVariant() {
        return f_19804_.m_135370_(XENO_VARIANT);
    }

    @Override
    public void setXenoVariant(int n) {
        f_19804_.m_135381_(XENO_VARIANT, Math.floorMod(n, 65536));
    }

    /** The playing action (synced), or null: compared by identity with the subclass's public static Action fields. */
    @Nullable
    public Action getAnimation() {
        int id = f_19804_.m_135370_(ACTION);
        Action[] all = actions();
        return id > 0 && id <= all.length ? all[id - 1] : null;
    }

    /** Ticks since the action began (both sides). */
    public int getAnimationTick() {
        return actionTick;
    }

    /** Server: start an action now (the client follows through the synced id). */
    public void startAction(Action action) {
        if (m_9236_().f_46443_) return;
        Action[] all = actions();
        for (int i = 0; i < all.length; i++) {
            if (all[i] == action) {
                f_19804_.m_135381_(ACTION, i + 1);
                actionTick = 0;
                return;
            }
        }
    }

    // ------------------------------------------------------------------ sitting: synced both ways

    /** Vanilla keeps "ordered to sit" on the server only; the client reads the synced sitting pose (bit 0, as Ice and
     *  Fire's hippogryph did), so the rigs' "sitting" works for both mounts. */
    @Override
    public boolean m_21827_() {
        return m_9236_().f_46443_ ? (f_19804_.m_135370_(f_21798_) & 1) != 0 : super.m_21827_();
    }

    @Override
    public void m_21839_(boolean sit) {
        super.m_21839_(sit);
        m_21837_(sit);
    }

    // ------------------------------------------------------------------ inventory

    /** Server: the flags follow the inventory (a 2.6.8 save's flags are rechecked against its items). */
    void updateEquipment() {
        if (m_9236_().f_46443_) return;
        f_19804_.m_135381_(SADDLED, inventory.m_8020_(SLOT_SADDLE).m_150930_(Items.f_42450_));
        boolean chest = inventory.m_8020_(SLOT_CHEST).m_150930_(Items.f_42009_);
        boolean had = isChested();
        f_19804_.m_135381_(CHESTED, chest);
        if (had && !chest) dropStorage();
        int tier = MountContent.armorTier(inventory.m_8020_(SLOT_ARMOR));
        f_19804_.m_135381_(ARMOR_TIER, tier);
        var armor = m_21051_(Attributes.f_22284_);
        if (armor != null) armor.m_22100_(Math.max(armorBase, tier == 1 ? 10 : tier == 2 ? 20 : tier == 3 ? 30 : 0));
    }

    /** The chest came off: what it held falls out (Ice and Fire's rule). */
    private void dropStorage() {
        for (int i = FIRST_STORAGE; i < SLOTS; i++) {
            ItemStack s = inventory.m_8016_(i);
            if (!s.m_41619_()) m_5552_(s, 1F);
        }
    }

    @Override
    public void m_5757_(Container container) {
        boolean was = m_6254_();
        updateEquipment();
        if (f_19797_ > 20 && !was && m_6254_()) m_5496_(bons.spaceprogram.voices.Voices.own(this, SoundEvents.f_12034_), .5F, 1F);
    }

    @Override
    public boolean m_6741_() {
        return m_6084_() && !m_6162_() && m_21824_();
    }

    @Override
    public void m_5853_(@Nullable SoundSource source) {
        inventory.m_6836_(SLOT_SADDLE, new ItemStack(Items.f_42450_));
    }

    /** Server: the mount's inventory screen (MountMenu; the client finds the mount by the id in the buffer). The mount
     *  stops where it is at once (see inventoryOpen). */
    public void openInventory(Player player) {
        if (player instanceof ServerPlayer sp && (!m_20160_() || m_20363_(player))) {
            NetworkHooks.openScreen(sp, new SimpleMenuProvider((id, inv, p) -> new MountMenu(id, inv, this), m_5446_()),
                    buf -> buf.m_130130_(m_19879_()));
            m_21573_().m_26573_();
            m_8022_();
        }
    }

    /** A player has this mount's inventory screen open. The screen closes once the mount is 8 blocks away (MountMenu,
     *  vanilla's horse rule), and a tame mount that is not sitting wanders or takes off: in the 2.6.10 client rig the
     *  screen closed by itself within two seconds. Meanwhile its MOVE / JUMP goals pause, as a ridden mob's do (and the
     *  Veilwing does not take off). Read from the players' open menus, so nothing is left over when one disconnects. */
    public boolean inventoryOpen() {
        for (Player p : m_9236_().m_6907_())
            if (p.f_36096_ instanceof MountMenu m && m.mount == this) return true;
        return false;
    }

    @Override
    protected void m_8022_() {
        super.m_8022_();
        if (!m_9236_().f_46443_ && inventoryOpen()) {
            f_21345_.m_25360_(Goal.Flag.MOVE, false);
            f_21345_.m_25360_(Goal.Flag.JUMP, false);
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, @Nullable Direction side) {
        if (capability == ForgeCapabilities.ITEM_HANDLER && m_6084_() && itemHandler != null) return itemHandler.cast();
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        if (itemHandler != null) {
            var old = itemHandler;
            itemHandler = null;
            old.invalidate();
        }
    }

    /** Death: the inventory falls out once (vanishing-cursed items vanish), also with doMobLoot off. */
    @Override
    protected void m_5907_() {
        super.m_5907_();
        if (m_9236_().f_46443_) return;
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = inventory.m_8016_(i);
            if (!s.m_41619_() && !EnchantmentHelper.m_44924_(s)) m_19983_(s);
        }
    }

    // ------------------------------------------------------------------ save / load (Ice and Fire's keys)

    @Override
    public void m_7380_(CompoundTag tag) {
        super.m_7380_(tag);
        tag.m_128405_("Variant", legacyCoat);
        tag.m_128379_("Chested", isChested());
        tag.m_128379_("Saddled", m_6254_());
        tag.m_128405_("Armor", armorTier());
        ListTag items = new ListTag();
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = inventory.m_8020_(i);
            if (!s.m_41619_()) {
                CompoundTag t = new CompoundTag();
                t.m_128344_("Slot", (byte) i);
                s.m_41739_(t);
                items.add(t);
            }
        }
        tag.m_128365_("Items", items);
        if (xenoVariant() >= 0) tag.m_128405_("XenoVariant", xenoVariant());
    }

    @Override
    public void m_7378_(CompoundTag tag) {
        super.m_7378_(tag);
        legacyCoat = tag.m_128451_("Variant");
        for (int i = 0; i < SLOTS; i++) inventory.m_8016_(i);
        ListTag items = tag.m_128437_("Items", 10);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag t = items.m_128728_(i);
            int slot = t.m_128445_("Slot") & 255;
            if (slot < SLOTS) inventory.m_6836_(slot, ItemStack.m_41712_(t));
        }
        updateEquipment();
        if (tag.m_128441_("XenoVariantSeed")) setXenoVariant(tag.m_128451_("XenoVariantSeed"));
        else if (tag.m_128441_("XenoVariant")) setXenoVariant(tag.m_128451_("XenoVariant"));
    }

    // ------------------------------------------------------------------ riding

    /** The tame owner on its saddle steers. */
    @Nullable
    @Override
    public LivingEntity m_6688_() {
        Entity first = m_146895_();
        if (first instanceof Player p && m_6254_() && m_21824_() && m_21830_(p)) return p;
        return null;
    }

    /** Mount the owner, face where the mount faces. */
    protected void ride(Player player) {
        m_21839_(false);
        if (!m_9236_().f_46443_) {
            player.m_146922_(m_146908_());
            player.m_146926_(m_146909_());
            player.m_20329_(this);
        }
    }

    @Override
    protected void m_274498_(Player player, Vec3 input) {
        super.m_274498_(player, input);
        m_19915_(player.m_146908_(), player.m_146909_() * .5F);
        f_19859_ = f_20883_ = f_20885_ = m_146908_();
    }

    /** Ice and Fire's: half strafe, a quarter going backwards. */
    @Override
    protected Vec3 m_274312_(Player player, Vec3 input) {
        float strafe = player.f_20900_ * .5F;
        float forward = player.f_20902_;
        if (forward <= 0) forward *= .25F;
        return new Vec3(strafe, 0, forward);
    }

    /** The rider's own hits never hurt the mount. */
    @Override
    public boolean m_6469_(DamageSource source, float amount) {
        if (m_20160_() && source.m_7639_() != null && source.m_7639_() == m_6688_()) return false;
        return super.m_6469_(source, amount);
    }

    /** Allies of a tame mount: its owner, the owner's other pets, whatever the owner is allied to (teams). Ice and Fire
     *  asked isOwnedBy(owner) with the owner offline too: getOwner() is null then, and so is every wild TamableAnimal's
     *  owner, so a mount whose owner had logged off counted all wild wolves, cats and parrots as allies. */
    @Override
    public boolean m_7307_(Entity other) {
        if (m_21824_()) {
            LivingEntity owner = m_269323_();
            if (other == owner) return true;
            if (owner != null) {
                if (other instanceof net.minecraft.world.entity.OwnableEntity o && owner.m_20148_().equals(o.m_21805_())) return true;   // 2.14.0: horses too
                return owner.m_7307_(other);
            }
        }
        return super.m_7307_(other);
    }

    // ------------------------------------------------------------------ life

    /** Persistent once tame; a wild one reports no persistence so the spawner counts it (CreatureEntity's 2.7.0 rule;
     *  Ice and Fire's mounts said true, so wild ones never counted toward the creature cap). */
    @Override
    public boolean m_21532_() {
        return m_21824_() || super.m_21532_();
    }

    @Override
    public boolean m_5545_(LevelAccessor level, MobSpawnType reason) {
        return true;   // WildLife's placement predicate is the rule (2.7.0)
    }

    @Override
    public Packet<ClientGamePacketListener> m_5654_() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void m_8119_() {
        super.m_8119_();
        if (!m_9236_().f_46443_) {
            if (xenoVariant() < 0) setXenoVariant(f_19796_.m_188503_(65536));
            if (!m_20160_() && getControlState() != 0) setControlState((byte) 0);
        }
    }

    @Override
    public void m_8107_() {
        super.m_8107_();
        Action action = getAnimation();
        if (action != null && ++actionTick >= action.length && !m_9236_().f_46443_) f_19804_.m_135381_(ACTION, 0);
        if (!m_9236_().f_46443_ && f_19796_.m_188503_(900) == 0 && f_20919_ == 0) m_5634_(1F);
    }

    @Override
    public void m_8032_() {
        if (getAnimation() == null) startAction(speakAction());
        super.m_8032_();
    }

    @Override
    protected void m_6677_(DamageSource source) {
        if (getAnimation() == null) startAction(speakAction());
        super.m_6677_(source);
    }

    /** 2.6.0: a death clip window (the vanilla body is removed at 20 ticks). */
    @Override
    protected void m_6153_() {
        if (f_20919_ < 63) {
            f_20919_++;
            return;
        }
        super.m_6153_();
    }

    /** A feeding: crumbs (the server sends them; Ice and Fire's spawned on the server level, where they never showed). */
    protected void crumbs(ItemStack food) {
        if (m_9236_() instanceof ServerLevel level) {
            level.m_8767_(new ItemParticleOption(ParticleTypes.f_123752_, food), m_20185_(), m_20186_() + m_20206_() * .6, m_20189_(),
                    6, m_20205_() * .4, m_20206_() * .25, m_20205_() * .4, .04);
        }
    }

    /** Server: tame to this player unless another mod refuses (Forge's animal-tame event); hearts or smoke. */
    protected boolean tryTame(Player player) {
        if (ForgeEventFactory.onAnimalTame(this, player)) {
            m_9236_().m_7605_(this, (byte) 6);
            return false;
        }
        m_21828_(player);
        m_9236_().m_7605_(this, (byte) 7);
        return true;
    }

    // ------------------------------------------------------------------ GeckoLib

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animationCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        String id = rigId();
        controllers.add(new AnimationController<XenoMount>(this, "movement", 5, event -> XenoClient.LegacyAnimator.animate(this, id, event))
                        .setSoundKeyframeHandler(e -> XenoClient.LegacyAnimator.sound(this, e.getKeyframeData().getSound())),
                new AnimationController<XenoMount>(this, "aux0", 5, event -> XenoClient.LegacyAnimator.aux(this, id, 0, event)),
                new AnimationController<XenoMount>(this, "aux1", 5, event -> XenoClient.LegacyAnimator.aux(this, id, 1, event)));
    }
}
