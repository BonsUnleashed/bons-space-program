package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.ship.ForceSource;
import bons.spaceprogram.ships.ship.GyroSource;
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
        double x = t[0];
        double y = t[1];
        double z = t[2];
        double paid = 1.0;
        boolean idle = x == 0.0 && y == 0.0 && z == 0.0;
        if (onShip && !idle) {
            paid = energy.pay((Math.abs(x) + Math.abs(y) + Math.abs(z)) / 3.0);
        } else if (onShip && holdLevel) {
            paid = energy.pay(LEVEL_SHARE);
        }
        double strength = ShipsConfig.get(ShipsConfig.GYRO_STRENGTH) * paid;
        source.setTorque(x * strength, y * strength, z * strength);
        source.setLevel(onShip && holdLevel && idle ? strength * percentPower / 100.0 : 0.0);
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
        if (player != null && player.m_6047_()) {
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

    // ---- client: the core spins against the torque (a reaction wheel), from the synced command -------------------

    void clientTick() {
        rotationO.set(rotation);
        if (spin.lengthSquared() > 0.0F) {
            float angle = spin.length();
            rotation.premul(step.rotationAxis(angle, spin.x / angle, spin.y / angle, spin.z / angle)).normalize();
        }
    }

    private void updateSpin() {
        // Starlance: v = command x (-gyro_strength x pi x 1e-6) radians per tick, about the ship axes
        double k = -ShipsConfig.get(ShipsConfig.GYRO_STRENGTH) * Math.PI * 1.0e-6;
        double[] t = torque;
        spin.set((float) (t[0] * k), (float) (t[1] * k), (float) (t[2] * k));
    }

    // ---- data ---------------------------------------------------------------------------------------------------------

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128405_("Energy", energy.stored());
        tag.m_128379_("PeripheralMode", peripheralMode);
        tag.m_128379_("Level", holdLevel);
        syncTag(tag);
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        energy.set(tag.m_128451_("Energy"));
        peripheralMode = tag.m_128471_("PeripheralMode");
        holdLevel = tag.m_128471_("Level");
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
    }

    @Override
    protected void readSync(CompoundTag tag) {
        torque = new double[] {clamp(tag.m_128459_("TorqueX")), clamp(tag.m_128459_("TorqueY")), clamp(tag.m_128459_("TorqueZ"))};
        percentPower = tag.m_128441_("PercentPower") ? Math.max(10, Math.min(100, Math.round(tag.m_128451_("PercentPower") / 10.0f) * 10)) : 100;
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
