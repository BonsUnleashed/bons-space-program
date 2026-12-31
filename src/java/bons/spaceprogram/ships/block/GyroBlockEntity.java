package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.ship.ForceSource;
import bons.spaceprogram.ships.ship.GyroSource;
import bons.spaceprogram.standin.CosmicPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Gyroscope: an open-loop torque about the ship's own axes (Starlance's design, no target attitude). Redstone sets the
 * command per axis, (east - west, up - down, south - north) / 15 x the wrench strength (10 % steps, 100 % default);
 * in peripheral mode a computer sets it. Torque = command x gyro_strength (N m per axis). Energy per tick =
 * (|x| + |y| + |z|) / 3 x gyro_energy_consume_rate FE, paid only while the gyro is on a ship (Starlance also billed
 * gyros sitting in the world); a short buffer scales the torque down. The client turns the visible core from the
 * synced command (Starlance sent a block update every tick while it was on).
 */
public class GyroBlockEntity extends ShipBlockEntity implements Wrenchable {
    private static final double[] ZERO = new double[3];
    /** The command (x, y, z), each -1..1; replaced as a whole, never changed in place (computers write it). */
    private volatile double[] torque = ZERO;
    private int percentPower = 100;
    /** 2.6.0 (C1): LEVEL mode, paid at a third of full use while it holds (no command). */
    private boolean holdLevel;
    private static final double LEVEL_SHARE = 1.0 / 3.0;
    private volatile boolean peripheralMode;
    private boolean redstoneDirty = true;
    // 2.10.0 (the helm): the command a helm asks for and until when; the channel each axis follows; what the core shows
    private final double[] helm = new double[3];
    private double helmLoad;
    private long helmUntil = Long.MIN_VALUE;
    private final String[] channels = {"", "", ""};
    private double[] shown;
    private long shownAt;
    private double paidShare = 1.0;
    private final GyroSource source = new GyroSource();
    private final EnergyBuffer energy = new EnergyBuffer(() -> ShipsConfig.get(ShipsConfig.GYRO_ENERGY), this::markUnsaved);
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> energy);
    // client: the spinning core
    public final Quaternionf rotation = new Quaternionf();
    public final Quaternionf rotationO = new Quaternionf();
    private final Vector3f spin = new Vector3f();
    private final Quaternionf step = new Quaternionf();

    public GyroBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.GYRO_BE.get(), pos, state);
    }

    @Override
    protected ForceSource source() {
        return source;
    }

    void neighborChanged() {
        if (!peripheralMode) {
            redstoneDirty = true;
        }
    }

    void serverTick(ServerLevel level) {
        CosmicPower.draw(level, this, energy);
        if (takeComputerChange()) {
            m_6596_();
            sendSync();
            if (!peripheralMode) {
                redstoneDirty = true;
            }
        }
        if (redstoneDirty) {
            redstoneDirty = false;
            if (!peripheralMode) {
                readRedstone(level);
            }
        }
        boolean onShip = keepRegistered(level) != null;
        double[] t = torque;
        long now = level.m_46467_();
        boolean free = !peripheralMode && t[0] == 0.0 && t[1] == 0.0 && t[2] == 0.0;
        boolean led = free && onShip && !onChannel() && now <= helmUntil;
        if (led) {
            t = helm;
        } else if (onShip && !peripheralMode && onChannel()) {
            t = channelTorque(level, t, now);
        }
        showSpin(t == torque ? null : t, now);
        double x = t[0];
        double y = t[1];
        double z = t[2];
        double paid = 1.0;
        double use = led ? helmLoad : (Math.abs(x) + Math.abs(y) + Math.abs(z)) / 3.0;   // led: what the hold took of it
        boolean idle = led ? use < 0.001 : x == 0.0 && y == 0.0 && z == 0.0;
        if (onShip && !idle) {
            paid = energy.pay(use);
        } else if (onShip && holdLevel) {
            paid = energy.pay(LEVEL_SHARE);
        }
        double strength = ShipsConfig.get(ShipsConfig.GYRO_STRENGTH) * paid;
        if (led) {
            source.setTorque(0.0, 0.0, 0.0);
        } else {
            source.setTorque(x * strength, y * strength, z * strength);
        }
        source.setLevel(onShip && holdLevel && idle && !led ? strength * percentPower / 100.0 : 0.0);
        // at rest an empty buffer means that nothing feeds it: the helm must not count on it
        paidShare = !idle ? paid : energy.capacity() <= 0 || energy.stored() > 0 ? Math.min(1.0, paidShare + 0.05) : 0.0;
        source.setLed(led ? helmTorque() : 0.0);
    }

    // ---- 2.10.0: the helm and channels --------------------------------------------------------------------------------

    /**
     * The ship's helm turns with this gyro until game time {@code until}: ShipForces' hold uses it in every physics step, at
     * most what its wrench setting allows, and used {@code load} (0..1) of that lately. x, y, z (-1..1) is what the helm
     * expects of it for this tick, and what the core shows.
     */
    public void helm(double x, double y, double z, double load, long until) {
        double most = percentPower / 100.0;
        helmLoad = Math.abs(clamp(load)) * most;
        helm[0] = clamp(x) * most;
        helm[1] = clamp(y) * most;
        helm[2] = clamp(z) * most;
        helmUntil = until;
    }

    /** Redstone, a computer or a channel drives this gyro: the helm leaves it alone. */
    public boolean taken() {
        return peripheralMode || onChannel() || torque[0] != 0.0 || torque[1] != 0.0 || torque[2] != 0.0;
    }

    /** Newton-metres it can turn with on every axis at once, with its wrench setting and what it could pay lately. */
    public double helmTorque() {
        return ShipsConfig.get(ShipsConfig.GYRO_STRENGTH) * percentPower / 100.0 * paidShare;
    }

    /** No energy, or next to none, reaches it. */
    public boolean unpowered() {
        return paidShare < 0.1 && energy.capacity() > 0;
    }

    private boolean onChannel() {
        return !channels[0].isEmpty() || !channels[1].isEmpty() || !channels[2].isEmpty();
    }

    private double[] channelTorque(ServerLevel level, double[] base, long now) {
        org.valkyrienskies.core.api.ships.LoadedServerShip ship = org.valkyrienskies.mod.common.VSGameUtilsKt.getLoadedShipManagingPos(level, f_58858_);
        double[] t = base.clone();
        for (int i = 0; i < 3; i++) {
            if (!channels[i].isEmpty()) {
                t[i] = clamp(bons.spaceprogram.ships.helm.ShipBus.read(ship, channels[i], now)) * percentPower / 100.0;
            }
        }
        return t;
    }

    public String channel(Direction.Axis axis) {
        return channels[axis.ordinal()];
    }

    public void setChannel(Direction.Axis axis, String name) {
        if (!channels[axis.ordinal()].equals(name)) {
            channels[axis.ordinal()] = name;
            m_6596_();
        }
    }

    /** What the core turns with on the clients while a helm or a channel leads (null: the block's own command again). */
    private void showSpin(double[] now3, long now) {
        double[] was = shown;
        if (now3 == null) {
            if (was != null) {
                shown = null;
                sendSync();
            }
            return;
        }
        if (Math.max(Math.abs(now3[0]), Math.max(Math.abs(now3[1]), Math.abs(now3[2]))) < 0.01) {
            now3 = new double[3];   // at rest: said once, or the core creeps on and hums
        }
        boolean rests = was != null && now3[0] == 0.0 && now3[1] == 0.0 && now3[2] == 0.0 && (was[0] != 0.0 || was[1] != 0.0 || was[2] != 0.0);
        double d = was == null || rests ? 1.0 : Math.max(Math.abs(was[0] - now3[0]), Math.max(Math.abs(was[1] - now3[1]), Math.abs(was[2] - now3[2])));
        if (was == null || d > 0.08 && (now - shownAt >= 5L || now < shownAt)) {
            shown = now3.clone();
            shownAt = now;
            sendSync();
        }
    }

    /** 2.6.0 (C1): LEVEL mode (sneak + wrench): with no command the gyro keeps the ship upright; yaw stays free. */
    public void setLevel(boolean on) {
        if (on != holdLevel) {
            holdLevel = on;
            m_6596_();
        }
    }

    public boolean level() {
        return holdLevel;
    }

    private void readRedstone(Level level) {
        BlockPos p = f_58858_;
        double x = (level.m_277185_(p.m_122029_(), Direction.EAST) - level.m_277185_(p.m_122024_(), Direction.WEST)) / 15.0;
        double y = (level.m_277185_(p.m_7494_(), Direction.UP) - level.m_277185_(p.m_7495_(), Direction.DOWN)) / 15.0;
        double z = (level.m_277185_(p.m_122019_(), Direction.SOUTH) - level.m_277185_(p.m_122012_(), Direction.NORTH)) / 15.0;
        double scale = percentPower / 100.0;
        double[] next = {clamp(x * scale), clamp(y * scale), clamp(z * scale)};
        if (!java.util.Arrays.equals(next, torque)) {
            torque = next;
            m_6596_();
            sendSync();
        }
    }

    /** Any thread (computers): set the command, each axis clamped to -1..1; saved and synced on the next tick. */
    public void setTorque(double x, double y, double z) {
        double[] next = {clamp(x), clamp(y), clamp(z)};
        if (!java.util.Arrays.equals(next, torque)) {
            torque = next;
            computerChanged();
        }
    }

    private static double clamp(double v) {
        return Double.isFinite(v) ? Math.max(-1.0, Math.min(1.0, v)) : 0.0;
    }

    public double[] torque() {
        return torque.clone();
    }

    public int percentPower() {
        return percentPower;
    }

    public boolean peripheralMode() {
        return peripheralMode;
    }

    /** Any thread (computers); turning it off hands control back to redstone on the next tick. */
    public void setPeripheralMode(boolean on) {
        if (on != peripheralMode) {
            peripheralMode = on;
            computerChanged();
        }
    }

    @Override
    public InteractionResult onUseWrench(UseOnContext ctx) {
        if (ctx.m_43724_() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        Player player = ctx.m_43723_();
        if (player != null && player.m_6144_()) {   // the sneak key, not the crouching pose (see ThrusterBlockEntity)
            setLevel(!holdLevel);   // 2.6.0 (C1): sneak + wrench switches LEVEL
            player.m_5661_(Component.m_237115_(holdLevel ? "bons_space_program.message.gyro_level.on" : "bons_space_program.message.gyro_level.off"),
                    true);
            return InteractionResult.SUCCESS;
        }
        int next = (percentPower / 10 + 1) * 10;
        percentPower = next > 100 ? 10 : next;
        m_6596_();
        sendSync();
        if (player != null) {
            player.m_5661_(Component.m_237110_("bons_space_program.message.gyro", new Object[] {percentPower}), true);
        }
        if (!peripheralMode) {
            redstoneDirty = true;
        }
        return InteractionResult.SUCCESS;
    }

    /** 2.12.0 (N1): the strongest of the three torque commands, its own or its helm's or channel's, 0..1 (the hum follows it). */
    public double effort() {
        double[] t = shown != null ? shown : torque;
        return Math.max(Math.abs(t[0]), Math.max(Math.abs(t[1]), Math.abs(t[2])));
    }

    // ---- client: the core spins against the torque (a reaction wheel), from the synced command -------------------

    void clientTick() {
        bons.spaceprogram.sound.ShipSounds.gyro(this);   // 2.12.0 (N1)
        rotationO.set(rotation);
        if (spin.lengthSquared() > 0.0F) {
            float angle = spin.length();
            rotation.premul(step.rotationAxis(angle, spin.x / angle, spin.y / angle, spin.z / angle)).normalize();
        }
    }

    private void updateSpin() {
        // Starlance: v = command x (-gyro_strength x pi x 1e-6) radians per tick, about the ship axes
        double k = -ShipsConfig.get(ShipsConfig.GYRO_STRENGTH) * Math.PI * 1.0e-6;
        double[] t = shown != null ? shown : torque;
        spin.set((float) (t[0] * k), (float) (t[1] * k), (float) (t[2] * k));
    }

    // ---- data ---------------------------------------------------------------------------------------------------------

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128405_("Energy", energy.stored());
        tag.m_128379_("PeripheralMode", peripheralMode);
        tag.m_128379_("Level", holdLevel);
        for (int i = 0; i < 3; i++) {
            if (!channels[i].isEmpty()) {
                tag.m_128359_("Channel" + i, channels[i]);
            }
        }
        double[] led = shown;
        shown = null;   // the core's look is never saved
        syncTag(tag);
        shown = led;
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        energy.set(tag.m_128451_("Energy"));
        peripheralMode = tag.m_128471_("PeripheralMode");
        holdLevel = tag.m_128471_("Level");
        for (int i = 0; i < 3; i++) {
            channels[i] = bons.spaceprogram.ships.helm.ShipBus.clean(tag.m_128461_("Channel" + i));
        }
        readSync(tag);
        redstoneDirty = true;
    }

    @Override
    protected void syncTag(CompoundTag tag) {
        double[] t = torque;
        tag.m_128347_("TorqueX", t[0]);
        tag.m_128347_("TorqueY", t[1]);
        tag.m_128347_("TorqueZ", t[2]);
        tag.m_128405_("PercentPower", percentPower);
        double[] s = shown;
        if (s != null) {
            tag.m_128350_("SpinX", (float) s[0]);
            tag.m_128350_("SpinY", (float) s[1]);
            tag.m_128350_("SpinZ", (float) s[2]);
        }
    }

    @Override
    protected void readSync(CompoundTag tag) {
        torque = new double[] {clamp(tag.m_128459_("TorqueX")), clamp(tag.m_128459_("TorqueY")), clamp(tag.m_128459_("TorqueZ"))};
        percentPower = tag.m_128441_("PercentPower") ? Math.max(10, Math.min(100, Math.round(tag.m_128451_("PercentPower") / 10.0f) * 10)) : 100;
        shown = tag.m_128441_("SpinX") ? new double[] {clamp(tag.m_128457_("SpinX")), clamp(tag.m_128457_("SpinY")), clamp(tag.m_128457_("SpinZ"))} : null;
        updateSpin();
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> energy);
    }

    public IEnergyStorage energy() {
        return energy;
    }
}
