package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.ship.ForceSource;
import bons.spaceprogram.ships.ship.MagnetSource;
import bons.spaceprogram.standin.CosmicPower;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Magnet block, Starlance's force law with a working search. Each magnet on a moving ship feels every other powered
 * magnet within magnet_block_distance + 1 blocks that is in the world or on another ship: poles at +-0.4 blocks along
 * the facing, pole-to-pole force magnet_block_max_force x |cos(angle between the facings)| / d^2 (d at least 0.25),
 * p = own power x other power: like poles repel for p > 0, attract for p < 0. The forces act on the magnet's own ship at
 * its front and back faces. Redstone: power = -1 unpowered (Starlance's rule: an unpowered magnet runs reversed), else
 * (s - 1) / 14 x 2 - 1 (level 8 = off, 15 = +1). Magnets find each other through a per-level list of loaded magnets
 * (Starlance used hidden marker entities whose search box never followed a moving ship, so magnets on ships mostly could
 * not see each other). Forces are computed on the server thread from current positions; the physics thread only applies
 * them. Generator mode (off in this pack, marked buggy by Starlance) leaves a magnet inert.
 */
public class MagnetBlockEntity extends ShipBlockEntity implements Wrenchable {
    private static final Map<ServerLevel, Loaded> LOADED = new WeakHashMap<>();
    private static final MagnetBlockEntity[] NONE = new MagnetBlockEntity[0];
    private static final double POLE = 0.4;
    private static final double MIN_DISTANCE = 0.25;

    /** The loaded magnets of one level; {@code array} is replaced (never changed) whenever one loads or unloads. */
    private static final class Loaded {
        final Set<MagnetBlockEntity> set = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        volatile MagnetBlockEntity[] array = NONE;
    }

    private volatile float power = -1.0F;
    private float tickPower;
    private volatile boolean peripheralMode;
    /** A generator-mode switch asked for by a computer, done on the next server tick (it changes the block state). */
    private final java.util.concurrent.atomic.AtomicReference<Boolean> pendingGenerator = new java.util.concurrent.atomic.AtomicReference<>();
    private boolean redstoneDirty = true;
    private final MagnetSource source = new MagnetSource();
    private final EnergyBuffer energy = new EnergyBuffer(() -> ShipsConfig.get(ShipsConfig.MAGNET_BLOCK_ENERGY), this::markUnsaved);
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> energy);
    // world-space snapshot of this magnet, refreshed every server tick
    private final Vector3d worldPos = new Vector3d();
    private final Vector3d worldFacing = new Vector3d();
    private long shipId = -1;
    private boolean live;
    /** The list this magnet is in (server side, while loaded). */
    private Loaded loaded;
    // server-thread scratch for computeForces
    private final Vector3d front = new Vector3d();
    private final Vector3d back = new Vector3d();
    private final Vector3d frontPos = new Vector3d();
    private final Vector3d backPos = new Vector3d();

    public MagnetBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.MAGNET_BE.get(), pos, state);
    }

    @Override
    protected ForceSource source() {
        return source;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (f_58857_ instanceof ServerLevel level) {
            synchronized (LOADED) {
                Loaded l = LOADED.computeIfAbsent(level, k -> new Loaded());
                if (l.set.add(this)) {
                    l.array = l.set.toArray(NONE);
                }
                loaded = l;
            }
        }
    }

    @Override
    public void m_7651_() {
        super.m_7651_();
        forget();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        forget();
    }

    private void forget() {
        if (f_58857_ instanceof ServerLevel level) {
            synchronized (LOADED) {
                Loaded l = LOADED.get(level);
                if (l != null && l.set.remove(this)) {
                    l.array = l.set.toArray(NONE);
                }
                loaded = null;
            }
        }
        live = false;
    }

    void neighborChanged() {
        if (!peripheralMode) {
            redstoneDirty = true;
        }
    }

    public boolean generator() {
        Boolean pending = pendingGenerator.get();
        return pending != null ? pending : m_58900_().m_61143_(MagnetBlock.GENERATOR);
    }

    public float power() {
        return power;
    }

    /** Any thread (computers); saved on the next tick. */
    public void setPower(float p) {
        p = Float.isFinite(p) ? Math.max(-1.0F, Math.min(1.0F, p)) : 0.0F;
        if (p != power) {
            power = p;
            computerChanged();
        }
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

    /** Any thread: switch generator mode (the block state changes on the server thread). */
    public void setGenerator(boolean on) {
        pendingGenerator.set(on);
        computerChanged();
    }

    void serverTick(ServerLevel level) {
        CosmicPower.draw(level, this, energy);
        if (takeComputerChange()) {
            m_6596_();
            if (!peripheralMode) {
                redstoneDirty = true;
            }
            Boolean gen = pendingGenerator.getAndSet(null);
            BlockState state = m_58900_();
            if (gen != null && state.m_61143_(MagnetBlock.GENERATOR) != gen) {
                level.m_46597_(f_58858_, state.m_61124_(MagnetBlock.GENERATOR, gen));
            }
        }
        if (redstoneDirty) {
            redstoneDirty = false;
            if (!peripheralMode) {
                int s = level.m_277086_(f_58858_);
                setPower(s == 0 ? -1.0F : (s - 1) / 14.0F * 2.0F - 1.0F);
            }
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, f_58858_);
        Direction facing = m_58900_().m_61143_(DirectionalBlock.f_52588_);
        worldPos.set(f_58858_.m_123341_() + 0.5, f_58858_.m_123342_() + 0.5, f_58858_.m_123343_() + 0.5);
        worldFacing.set(facing.m_122429_(), facing.m_122430_(), facing.m_122431_());
        shipId = -1;
        if (ship != null) {
            Matrix4dc toWorld = ship.getShipToWorld();
            toWorld.transformPosition(worldPos);
            toWorld.transformDirection(worldFacing).normalize();
            shipId = ship.getId();
        }
        // energy (Starlance: |power| x magnet_block_consume_energy per tick; free in this pack)
        tickPower = power;
        int rate = energy.capacity();
        if (rate > 0 && power != 0.0F) {
            tickPower = (float) (power * energy.pay(Math.abs(power)));
        }
        live = !generator() && tickPower != 0.0F;
        keepRegistered(ship);
        if (ship == null || ship.isStatic() || !live) {
            source.clear();
            return;
        }
        computeForces(ship);
    }

    private void computeForces(LoadedServerShip ship) {
        double range = ShipsConfig.get(ShipsConfig.MAGNET_BLOCK_DISTANCE) + 1.0;
        double range2 = range * range;
        double maxF = ShipsConfig.get(ShipsConfig.MAGNET_BLOCK_MAX_FORCE);
        front.set(0.0, 0.0, 0.0);
        back.set(0.0, 0.0, 0.0);
        // this magnet's poles: north (front face side) and south, POLE blocks from the centre along the facing
        double nx = worldPos.x + worldFacing.x * POLE;
        double ny = worldPos.y + worldFacing.y * POLE;
        double nz = worldPos.z + worldFacing.z * POLE;
        double sx = worldPos.x - worldFacing.x * POLE;
        double sy = worldPos.y - worldFacing.y * POLE;
        double sz = worldPos.z - worldFacing.z * POLE;
        Loaded l = loaded;
        for (MagnetBlockEntity o : l == null ? NONE : l.array) {
            if (o == this || !o.live || o.m_58901_() || o.shipId == shipId && shipId != -1 || o.worldPos.distanceSquared(worldPos) > range2) {
                continue;
            }
            double cos = Math.abs(worldFacing.dot(o.worldFacing));
            if (cos == 0.0) {
                continue;
            }
            // p = own power x other power (like poles repel for p > 0); each pole is pulled toward the other's opposite pole
            // and pushed from its like pole
            double k = (double) tickPower * o.tickPower * maxF * cos;
            double onx = o.worldPos.x + o.worldFacing.x * POLE;
            double ony = o.worldPos.y + o.worldFacing.y * POLE;
            double onz = o.worldPos.z + o.worldFacing.z * POLE;
            double osx = o.worldPos.x - o.worldFacing.x * POLE;
            double osy = o.worldPos.y - o.worldFacing.y * POLE;
            double osz = o.worldPos.z - o.worldFacing.z * POLE;
            pull(nx, ny, nz, osx, osy, osz, k, front);
            pull(nx, ny, nz, onx, ony, onz, -k, front);
            pull(sx, sy, sz, onx, ony, onz, k, back);
            pull(sx, sy, sz, osx, osy, osz, -k, back);
        }
        // apply at the front and back faces, positions relative to the centre of mass in ship axes
        Direction facing = m_58900_().m_61143_(DirectionalBlock.f_52588_);
        Vector3dc com = ship.getTransform().getPositionInShip();
        frontPos.set(f_58858_.m_123341_() + 0.5 + facing.m_122429_() * 0.5, f_58858_.m_123342_() + 0.5 + facing.m_122430_() * 0.5,
                f_58858_.m_123343_() + 0.5 + facing.m_122431_() * 0.5).sub(com);
        backPos.set(frontPos).sub(facing.m_122429_(), facing.m_122430_(), facing.m_122431_());
        source.set(front, frontPos, back, backPos);
    }

    /**
     * Starlance's pole force on a from b, added to {@code out}: unit(b - a) x k / |b - a|^2 (k = power product x maxF x
     * |cos|; distance at least 0.25 here; nothing for coinciding poles).
     */
    private static void pull(double ax, double ay, double az, double bx, double by, double bz, double k, Vector3d out) {
        double dx = bx - ax;
        double dy = by - ay;
        double dz = bz - az;
        double len2 = dx * dx + dy * dy + dz * dz;
        if (len2 == 0.0) {
            return;
        }
        double len = Math.sqrt(len2);
        double d = Math.max(len, MIN_DISTANCE);
        double s = k / (d * d) / len;
        out.add(dx * s, dy * s, dz * s);
    }

    @Override
    public InteractionResult onUseWrench(UseOnContext ctx) {
        if (ctx.m_43724_() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        boolean next = !generator();
        if (f_58857_ != null && !f_58857_.f_46443_) {
            pendingGenerator.set(null);
            f_58857_.m_46597_(f_58858_, m_58900_().m_61124_(MagnetBlock.GENERATOR, next));
        }
        Player player = ctx.m_43723_();
        if (player != null) {
            player.m_5661_(Component.m_237115_(next ? "bons_space_program.message.magnet.generator" : "bons_space_program.message.magnet.motor"), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128350_("Power", power);
        tag.m_128405_("StoredEnergy", energy.stored());
        tag.m_128379_("PeripheralMode", peripheralMode);
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        power = tag.m_128441_("Power") ? Math.max(-1.0F, Math.min(1.0F, tag.m_128457_("Power"))) : -1.0F;
        energy.set(tag.m_128451_("StoredEnergy"));
        peripheralMode = tag.m_128471_("PeripheralMode");
        redstoneDirty = true;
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
}
