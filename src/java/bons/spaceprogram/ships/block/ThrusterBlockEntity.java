package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.client.ClientHooks;
import bons.spaceprogram.ships.ship.ForceSource;
import bons.spaceprogram.ships.ship.ThrusterSource;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.joml.Vector3d;

/** One thruster block (see ThrusterGroup for how a group shares input, energy and fuel). */
public class ThrusterBlockEntity extends ShipBlockEntity implements Wrenchable {
    private static final int CREATIVE_STEP = 100_000;
    private static final int CREATIVE_MAX = 500_000;

    ThrusterGroup group;
    /** The group this block last belonged to (kept through re-forming): what computer-thread getters read. */
    volatile ThrusterGroup lastGroup;
    boolean global;
    int energy;
    final FluidStack[] tanks;
    volatile boolean peripheralMode;
    volatile double peripheralPower;
    int creativeMax = CREATIVE_MAX;
    int signal;
    /** 2.10.0: the ship channel this engine follows ("" = none); the whole group shares it, like the computer settings. */
    String channel = "";
    private long syncedAt;
    private boolean redstoneDirty = true;
    private ThrusterSource source;
    private int syncedStep = -1;
    private int syncedRequested = -1;
    private ThrusterGroup.Limit syncedLimit;
    /** Client: the group's achieved power (0..1), from the last sync. */
    public float clientPower;
    /** Client: the power asked for (0..1), what held it back, and whether a computer drives the group (Jade). */
    public float clientRequested;
    public ThrusterGroup.Limit clientLimit = ThrusterGroup.Limit.NONE;
    public boolean clientPeripheral;
    /** 2.12.0 (N1), client: a burning group's propellant (or steam) is running out; what ShipSounds heard last tick. */
    public boolean clientLow;
    public float heardPower = -1.0F;
    private boolean syncedLow;
    /** The clients were told a power too small for one step, as from the last drop of fuel: they have to hear of its end, too. */
    private boolean syncedWhisper;
    private long glowUntil;
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> new GroupEnergy(this));
    private LazyOptional<IFluidHandler> fluidCap = LazyOptional.of(() -> new GroupFluids(this));
    /** 2.6.1 (C8), nuclear thrusters: this block's share of its group's steam and the water waiting to leave (mB). */
    long steam;
    int water;
    /** 2.6.1 (C8), big thrusters: a part is missing (checked once a second, unloaded parts count as there). */
    boolean incomplete;
    private int shapeCheck;
    private LazyOptional<?> steamCap;
    private LazyOptional<IFluidHandler> waterCap = LazyOptional.of(() -> new GroupWater(this));

    public ThrusterBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.thrusterType(((ThrusterBlock) state.m_60734_()).kind()), pos, state);
        tanks = new FluidStack[kind().tanks];
        java.util.Arrays.fill(tanks, FluidStack.EMPTY);
        global = ShipsConfig.get(ShipsConfig.THRUSTER_DEFAULT_MODE) == ShipsConfig.ThrusterMode.GLOBAL;
    }

    public ThrusterKind kind() {
        return ((ThrusterBlock) m_58900_().m_60734_()).kind();
    }

    public Direction facing() {
        return m_58900_().m_61143_(DirectionalBlock.f_52588_);
    }

    public boolean global() {
        return global;
    }

    public ThrusterGroup group() {
        return group;
    }

    /** The creative thruster's most newtons per block (the client copy is synced; Jade shows it). */
    public int creativeMaxForDisplay() {
        return creativeMax;
    }

    @Override
    protected ForceSource source() {
        if (source == null) {
            Direction f = facing();
            // a big thruster pushes at the middle of the whole engine (POSITION mode), not at its core block
            source = new ThrusterSource(new Vector3d(f.m_122429_(), f.m_122430_(), f.m_122431_()),
                    ThrusterShape.centre(f_58858_, m_58900_()));
        }
        return source;
    }

    /**
     * 2.6.12 (space sweep 6 B3): a thruster turned in place (debug stick, /setblock, a wrench or turntable that keeps the
     * block entity) kept pushing the old way until its chunk was loaded again: the force source keeps the facing it was
     * made with, and the group was formed for the old facing. A new facing makes a new source, put on the ship in place of
     * the old one, and forms the group again. LIT changes (the same call) leave both alone.
     */
    @Override
    public void m_155250_(BlockState state) {
        BlockState before = m_58900_();
        super.m_155250_(state);
        Direction was = before.m_61138_(DirectionalBlock.f_52588_) ? before.m_61143_(DirectionalBlock.f_52588_) : null;
        Direction now = state.m_61138_(DirectionalBlock.f_52588_) ? state.m_61143_(DirectionalBlock.f_52588_) : null;
        if (was == now) {
            return;
        }
        source = null;
        if (f_58857_ != null && !f_58857_.f_46443_) {
            sourceReplaced();
            if (group != null) {
                group.invalidate();
            }
        }
    }

    void adoptComputerSettings(ThrusterBlockEntity from) {
        // a member a computer has just written to keeps its values and hands them to the group on its own tick
        if (from != this && !computerPending() && (peripheralMode != from.peripheralMode || peripheralPower != from.peripheralPower)) {
            peripheralMode = from.peripheralMode;
            peripheralPower = from.peripheralPower;
            m_6596_();
        }
    }

    // ---- 2.10.0: channels (ships.helm.ShipBus) ------------------------------------------------------------------------

    public String channel() {
        return channel;
    }

    /** Put the whole group on {@code name} ("" = off). */
    public void setChannel(String name) {
        ThrusterGroup g = liveGroup();
        for (ThrusterBlockEntity m : g == null ? java.util.List.of(this) : java.util.List.copyOf(g.members)) {
            if (!m.channel.equals(name)) {
                m.channel = name;
                m.m_6596_();
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        shapeCheck = 0;
        if (f_58857_ != null && !f_58857_.f_46443_ && !kind().big()) {
            // a neighbour group across a chunk border must re-form to include this block
            Direction.Axis axis = facing().m_122434_();
            for (Direction d : Direction.values()) {
                if (d.m_122434_() != axis && f_58857_.m_46805_(f_58858_.m_121945_(d))
                        && f_58857_.m_7702_(f_58858_.m_121945_(d)) instanceof ThrusterBlockEntity n && n.group != null) {
                    n.group.invalidate();
                }
            }
        }
    }

    void neighborChanged(BlockPos from) {
        redstoneDirty = true;
        if (group == null || f_58857_ == null || kind().big()) {
            return;
        }
        int along = switch (facing().m_122434_()) {
            case X -> from.m_123341_() - f_58858_.m_123341_();
            case Y -> from.m_123342_() - f_58858_.m_123342_();
            case Z -> from.m_123343_() - f_58858_.m_123343_();
        };
        if (along != 0) {
            return;
        }
        boolean wasMember = false;
        for (ThrusterBlockEntity m : group.members) {
            if (m.f_58858_.equals(from)) {
                wasMember = true;
                break;
            }
        }
        boolean isCompatible = f_58857_.m_7702_(from) instanceof ThrusterBlockEntity t && ThrusterGroup.compatible(this, t);
        if (wasMember != isCompatible) {
            group.invalidate();
        }
    }

    /** A part of this big thruster saw a neighbour change: read the redstone around the engine again. */
    void partNeighborChanged() {
        redstoneDirty = true;
    }

    /**
     * 2.8.7.4: forget what the client was last told, so the next tick sends the power again. Every group calls this for each
     * member when it forms. An update sent while there was no group said 0 power (a wrench's mode switch, a turned engine and
     * a /data merge each send one), and the group that formed again at the same power sent nothing: a running engine lost its
     * flame, and Jade read 0 %, until its throttle changed.
     */
    void resync() {
        syncedStep = -1;
    }

    void serverTick(ServerLevel level) {
        boolean big = kind().big();
        if (big && --shapeCheck <= 0) {
            shapeCheck = 20;
            incomplete = !complete(level);
            // 2.6.8 (space sweep 5 review S6): a lone core (a schematicannon prints it without its parts) builds them, once
            if (incomplete && m_58900_().m_60734_() instanceof BigThrusterBlock b && b.lone(level, f_58858_, m_58900_())) {
                b.placeParts(level, f_58858_, m_58900_());
                incomplete = !complete(level);
            }
        }
        if (redstoneDirty) {
            redstoneDirty = false;
            signal = big ? engineSignal(level) : level.m_277086_(f_58858_);
        }
        if (group == null || !group.valid()) {
            group = ThrusterGroup.form(level, this);
        }
        if (takeComputerChange()) {
            shareComputerSettings();
        }
        // 2.6.12 (space sweep 6 B1): the flame may hurt something that explodes inside hurt() (an End Crystal), and the
        // blast can remove a member of this group (invalidate() then clears every member's group field, this one's too:
        // the next read of the field threw a NullPointerException, "Ticking block entity", and again after each restart
        // while the engines fired) or this thruster itself. The group stays in a local, and a thruster the blast removed
        // stops here (writing its state back would put the destroyed block back).
        ThrusterGroup g = group;
        g.tick(level);
        if (m_58901_()) {
            return;
        }
        // 2.14.0: the helm holds a ship with short whispers of its engines: the nozzle glows from 1/32 of its power on and
        // goes out ten ticks after the last of it, not with every one
        long time = level.m_46467_();
        if (g.power >= 1.0 / 32.0) {
            glowUntil = time + 10L;
        }
        BlockState state = m_58900_();
        boolean lit = time < glowUntil && time >= glowUntil - 10L;
        // 2.6.12 (space sweep 6 B9): only the two nuclear thrusters have a lit model (their glowing nozzle). For the others
        // every on / off was a block change sent to every client and a rebuilt chunk section, with nothing to see.
        if (kind().nuclear() && state.m_61143_(ThrusterBlock.LIT) != lit) {
            level.m_7731_(f_58858_, state.m_61124_(ThrusterBlock.LIT, lit), 2 | 16);
        }
        keepRegistered(level);
        ((ThrusterSource) source()).set(g.throttle, global);
        // the client sees power and request in 1/32 steps and the reason for a shortfall (Jade); sent only when one changes
        int step = (int) Math.round(g.power * 32.0);
        int requestedStep = (int) Math.round(g.requested * 32.0);
        ThrusterGroup.Limit limit = g.limit;
        if (group != g) {
            // the group fell apart during its own tick (B1): the next tick forms it again and syncs (the sync reads the field)
            syncedStep = -1;
        } else if ((step != syncedStep || requestedStep != syncedRequested || limit != syncedLimit || g.low != syncedLow || syncedWhisper && g.power <= 0.0)
                // 2.10.0: a helm or a channel changes the power every tick; the clients hear of it five times a second,
                // and at once when an engine starts or stops
                && (g.taken() && channel.isEmpty() || !g.helmDriven(level.m_46467_()) && channel.isEmpty() || syncedStep < 0
                || step == 0 != (syncedStep == 0) || level.m_46467_() - syncedAt >= 4L || level.m_46467_() < syncedAt)) {
            syncedAt = level.m_46467_();
            syncedStep = step;
            syncedRequested = requestedStep;
            syncedLimit = limit;
            syncedLow = g.low;
            syncedWhisper = step == 0 && g.power > 0.0;
            sendSync();
        }
        if (water > 0) {
            pushWater(level);
        }
    }

    // ---- 2.6.1 (C8): big thrusters (multiblocks) and nuclear thrusters (steam in, water out) ---------------------------

    /** Every part in its place and finding this core; a part in an unloaded chunk counts as there. */
    private boolean complete(ServerLevel level) {
        if (!(m_58900_().m_60734_() instanceof BigThrusterBlock big)) {
            return false;
        }
        for (BlockPos off : ThrusterShape.parts(m_58900_())) {
            BlockPos p = f_58858_.m_121955_(off);
            if (!level.m_46805_(p)) {
                continue;
            }
            if (!level.m_8055_(p).m_60713_(big.part()) || !(level.m_7702_(p) instanceof ThrusterPartBlockEntity part)
                    || part.core() != this) {
                return false;
            }
        }
        return true;
    }

    /** The strongest redstone signal reaching any block of the engine. */
    private int engineSignal(ServerLevel level) {
        int best = level.m_277086_(f_58858_);
        for (BlockPos off : ThrusterShape.parts(m_58900_())) {
            if (best >= 15) {
                break;
            }
            BlockPos p = f_58858_.m_121955_(off);
            if (level.m_46805_(p)) {
                best = Math.max(best, level.m_277086_(p));
            }
        }
        return best;
    }

    /**
     * Push the water this block holds into whatever takes water beside the engine (every outside face but the exhaust):
     * a pipe back to the reactor closes the loop. What nobody takes stays until the store is full; then it vents.
     */
    private void pushWater(ServerLevel level) {
        int left = water;
        for (ThrusterShape.Face face : ThrusterShape.surface(m_58900_())) {
            if (left <= 0) {
                break;
            }
            BlockPos n = f_58858_.m_121955_(face.offset()).m_121945_(face.side());
            if (!level.m_46805_(n)) {
                continue;
            }
            BlockEntity be = level.m_7702_(n);
            if (be == null || be instanceof ThrusterBlockEntity || be instanceof ThrusterPartBlockEntity) {
                continue;
            }
            IFluidHandler h = be.getCapability(ForgeCapabilities.FLUID_HANDLER, face.side().m_122424_()).orElse(null);
            if (h != null) {
                left -= Math.max(0, h.fill(new FluidStack(net.minecraft.world.level.material.Fluids.f_76193_, left), IFluidHandler.FluidAction.EXECUTE));
            }
        }
        if (left != water) {
            water = Math.max(0, left);
            markUnsaved();
        }
    }

    public long groupSteam() {
        ThrusterGroup g = liveGroup();
        return g == null ? steam : g.totalSteam();
    }

    public long groupSteamCapacity() {
        ThrusterGroup g = liveGroup();
        return g == null ? kind().steamBuffer() : g.steamCapacity();
    }

    /** Main thread: put up to {@code max} mB of steam into the group's store; returns what it took. */
    public long receiveSteam(long max, boolean simulate) {
        ThrusterGroup g = liveGroup();
        return g == null || max <= 0 ? 0L : g.receiveSteam(max, simulate);
    }

    private LazyOptional<?> steamCap() {
        LazyOptional<?> c = steamCap;
        if (c == null || !c.isPresent()) {
            c = SteamPort.handler(this);
            steamCap = c;
        }
        return c;
    }

    void clientTick() {
        if (clientPower > 0.0F && f_58857_ != null) {
            ClientHooks.thrusterParticles(f_58857_, f_58858_, facing().m_122424_(), kind(), clientPower);
        }
        bons.spaceprogram.sound.ShipSounds.engine(this);   // 2.12.0 (N1)
    }

    // ---- wrench ---------------------------------------------------------------------------------------------------------

    @Override
    public InteractionResult onUseWrench(UseOnContext ctx) {
        if (ctx.m_43724_() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        Player player = ctx.m_43723_();
        // the sneak key, not the crouching pose: a flying player never has that pose, and a low ceiling gives it to everybody
        if (kind() == ThrusterKind.CREATIVE && player != null && player.m_6144_()) {
            int next = creativeMax + CREATIVE_STEP;
            next = next > CREATIVE_MAX ? CREATIVE_STEP : next;
            // the whole group takes the new maximum (SHIPS-08: the group pushes with its first member's value, so setting
            // only the clicked block changed the readout but not the thrust)
            ThrusterGroup g = group;
            java.util.List<ThrusterBlockEntity> all = g == null ? java.util.List.of(this) : java.util.List.copyOf(g.members);
            for (ThrusterBlockEntity m : all) {
                if (m.creativeMax != next || m == this) {
                    m.creativeMax = next;
                    m.m_6596_();
                    m.sendSync();
                }
            }
            player.m_5661_(Component.m_237110_("bons_space_program.message.creative_throttle", new Object[] {next}), true);
            return InteractionResult.SUCCESS;
        }
        if (!ShipsConfig.on(ShipsConfig.THRUSTER_MODE_TOGGLE)) {
            if (player != null) {
                player.m_5661_(Component.m_237115_("bons_space_program.error.thruster_modes_disabled").m_130940_(ChatFormatting.RED), true);
            }
            return InteractionResult.PASS;
        }
        setGroupMode(!global);
        if (player != null) {
            player.m_5661_(Component.m_237115_("bons_space_program.message.toggle").m_7220_(modeName(global)), true);
        }
        return InteractionResult.SUCCESS;
    }

    /** Switch the whole group (and only this group) to GLOBAL or POSITION. */
    public void setGroupMode(boolean toGlobal) {
        ThrusterGroup g = group;
        java.util.List<ThrusterBlockEntity> all = g == null ? java.util.List.of(this) : java.util.List.copyOf(g.members);
        for (ThrusterBlockEntity m : all) {
            if (m.global != toGlobal) {
                m.global = toGlobal;
                m.m_6596_();
                m.sendSync();
            }
        }
        if (g != null) {
            g.invalidate();
        }
    }

    public static Component modeName(boolean global) {
        return Component.m_237115_(global ? "bons_space_program.global" : "bons_space_program.position");
    }

    @Override
    public void onFocusWithWrench(ItemStack wrench, Level level, Player player) {
        if (level.f_46443_) {
            ClientHooks.overlay(kind() == ThrusterKind.CREATIVE
                    ? Component.m_237115_("bons_space_program.message.mode").m_7220_(modeName(global)).m_130946_("  ")
                    .m_7220_(Component.m_237110_("bons_space_program.message.creative_throttle", new Object[] {creativeMax}))
                    : Component.m_237115_("bons_space_program.message.mode").m_7220_(modeName(global)));
        }
    }

    // ---- computer control -----------------------------------------------------------------------------------------------

    // Computer threads write this block's two volatile settings and return at once (as in Starlance); the block's next
    // server tick saves them and hands them to the rest of its group. Getters read the group's last published numbers.

    public boolean peripheralMode() {
        return peripheralMode;
    }

    public void setPeripheralMode(boolean on) {
        peripheralMode = on;
        computerChanged();
    }

    public void setPeripheralPower(double p) {
        peripheralPower = Double.isFinite(p) ? Math.max(0.0, Math.min(1.0, p)) : 0.0;
        computerChanged();
    }

    private void shareComputerSettings() {
        boolean mode = peripheralMode;
        double power = peripheralPower;
        java.util.List<ThrusterBlockEntity> all = group == null ? java.util.List.of(this) : java.util.List.copyOf(group.members);
        for (ThrusterBlockEntity m : all) {
            if (m == this || m.peripheralMode != mode || m.peripheralPower != power) {
                m.peripheralMode = mode;
                m.peripheralPower = power;
                m.redstoneDirty = true;
                m.m_6596_();
            }
        }
    }

    /** The power asked for (0..1): the computer's in peripheral mode, else the group's strongest redstone signal / 15. */
    public double requestedPower() {
        if (peripheralMode) {
            return peripheralPower;
        }
        ThrusterGroup g = lastGroup;
        return g == null ? 0.0 : g.requested;
    }

    public int groupSize() {
        ThrusterGroup g = lastGroup;
        return g == null ? 1 : Math.max(1, g.publishedSize);
    }

    /** Newtons each block pushed with last tick. */
    public double eachThrottle() {
        ThrusterGroup g = lastGroup;
        return g == null ? 0.0 : g.throttle;
    }

    /** Newtons each block pushes at full power on its current ship. */
    public double eachMaxThrottle() {
        ThrusterGroup g = lastGroup;
        return g == null ? 0.0 : g.maxEach;
    }

    // ---- main thread: the group's stock -------------------------------------------------------------------------------

    public long groupEnergy() {
        ThrusterGroup g = liveGroup();
        return g == null ? energy : g.totalEnergy();
    }

    public long groupEnergyCapacity() {
        ThrusterGroup g = liveGroup();
        return g == null ? kind().energyRate() : g.energyCapacity();
    }

    /** The group's tanks as one fill-only handler (null for the creative thruster, which has none). */
    public IFluidHandler groupFluids() {
        return kind().tanks > 0 ? new GroupFluids(this) : null;
    }

    // ---- data -------------------------------------------------------------------------------------------------------------

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128344_("Mode", (byte) (global ? 1 : 0));
        tag.m_128405_("Energy", energy);
        ListTag list = new ListTag();
        for (FluidStack s : tanks) {
            list.add(s.writeToNBT(new CompoundTag()));
        }
        tag.m_128365_("Tanks", list);
        tag.m_128379_("PeripheralMode", peripheralMode);
        tag.m_128347_("PeripheralPower", peripheralPower);
        if (kind() == ThrusterKind.CREATIVE) {
            tag.m_128405_("CreativeMax", creativeMax);
        }
        if (!channel.isEmpty()) {
            tag.m_128359_("Channel", channel);
        }
        if (kind().nuclear()) {
            tag.m_128356_("Steam", steam);
            tag.m_128405_("Water", water);
        }
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        global = tag.m_128445_("Mode") == 1;
        CompoundTag stock = tag;
        if (tag.m_128425_("BrainData", Tag.f_178203_)) {
            // a Starlance group's data block: its whole group stock lands here and is shared again once the group forms
            stock = tag.m_128469_("BrainData");
            peripheralMode = stock.m_128471_("PeripheralMode");
            peripheralPower = Math.max(0.0, Math.min(1.0, stock.m_128459_("Power")));
        } else {
            peripheralMode = tag.m_128471_("PeripheralMode");
            peripheralPower = Math.max(0.0, Math.min(1.0, tag.m_128459_("PeripheralPower")));
        }
        channel = bons.spaceprogram.ships.helm.ShipBus.clean(tag.m_128461_("Channel"));
        energy = Math.max(0, stock.m_128451_("Energy"));
        ListTag list = stock.m_128437_("Tanks", Tag.f_178203_);
        for (int i = 0; i < tanks.length; i++) {
            tanks[i] = i < list.size() ? FluidStack.loadFluidStackFromNBT(list.m_128728_(i)) : FluidStack.EMPTY;
        }
        if (tag.m_128441_("CreativeMax")) {
            creativeMax = Math.max(CREATIVE_STEP, Math.min(CREATIVE_MAX, tag.m_128451_("CreativeMax")));
        }
        steam = Math.max(0L, tag.m_128454_("Steam"));
        water = Math.max(0, tag.m_128451_("Water"));
        redstoneDirty = true;
        shapeCheck = 0;
        if (group != null) {
            group.invalidate();
        }
    }

    @Override
    protected void syncTag(CompoundTag tag) {
        tag.m_128344_("Mode", (byte) (global ? 1 : 0));
        // what rounds to no step is no power: a last whisper would stay on the clients, the step to 0 is never sent
        tag.m_128350_("CurrentPower", group == null || group.power < 1.0 / 64.0 ? 0.0F : (float) group.power);
        tag.m_128350_("RequestedPower", group == null ? 0.0F : (float) group.requested);
        tag.m_128344_("Limit", (byte) (group == null ? ThrusterGroup.Limit.NONE : group.limit).ordinal());
        tag.m_128379_("LowFuel", group != null && group.low);
        tag.m_128379_("Peripheral", peripheralMode);
        if (kind() == ThrusterKind.CREATIVE) {
            tag.m_128405_("CreativeMax", creativeMax);
        }
    }

    @Override
    protected void readSync(CompoundTag tag) {
        global = tag.m_128445_("Mode") == 1;
        clientPower = tag.m_128457_("CurrentPower");
        clientRequested = tag.m_128457_("RequestedPower");
        int limit = tag.m_128445_("Limit");
        ThrusterGroup.Limit[] limits = ThrusterGroup.Limit.values();
        clientLimit = limit >= 0 && limit < limits.length ? limits[limit] : ThrusterGroup.Limit.NONE;
        clientPeripheral = tag.m_128471_("Peripheral");
        clientLow = tag.m_128471_("LowFuel");
        if (tag.m_128441_("CreativeMax")) {
            creativeMax = tag.m_128451_("CreativeMax");
        }
    }

    @Override
    public void m_7651_() {
        super.m_7651_();
        if (group != null) {
            group.invalidate();
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (group != null) {
            group.invalidate();
        }
    }

    // ---- capabilities: the group's buffer and tanks through any member -------------------------------------------------

    private ThrusterGroup liveGroup() {
        if ((group == null || !group.valid()) && f_58857_ != null && !f_58857_.f_46443_ && !m_58901_()) {
            group = ThrusterGroup.form(f_58857_, this);
        }
        return group;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (kind().nuclear()) {
            // 2.6.1 (C8): steam in (Mekanism's gas capability, only with Mekanism), water out; no Forge Energy
            if (SteamPort.isGas(cap)) {
                return steamCap().cast();
            }
            if (cap == ForgeCapabilities.FLUID_HANDLER) {
                return waterCap.cast();
            }
            return super.getCapability(cap, side);
        }
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCap.cast();
        }
        if (cap == ForgeCapabilities.FLUID_HANDLER && kind().tanks > 0) {
            return fluidCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
        fluidCap.invalidate();
        waterCap.invalidate();
        if (steamCap != null) {
            steamCap.invalidate();
        }
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> new GroupEnergy(this));
        fluidCap = LazyOptional.of(() -> new GroupFluids(this));
        waterCap = LazyOptional.of(() -> new GroupWater(this));
        steamCap = null;
    }

    /** 2.6.1 (C8): a nuclear thruster group's water as one drain-only tank (pipes may pull it; the thrusters also push it). */
    static final class GroupWater implements IFluidHandler {
        private final ThrusterBlockEntity be;

        GroupWater(ThrusterBlockEntity be) {
            this.be = be;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            ThrusterGroup g = be.liveGroup();
            long n = g == null ? be.water : g.totalWater();
            return tank != 0 || n <= 0 ? FluidStack.EMPTY
                    : new FluidStack(net.minecraft.world.level.material.Fluids.f_76193_, (int) Math.min(Integer.MAX_VALUE, n));
        }

        @Override
        public int getTankCapacity(int tank) {
            ThrusterGroup g = be.liveGroup();
            return (int) Math.min(Integer.MAX_VALUE, g == null ? be.kind().steamBuffer() : g.steamCapacity());
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || resource.getFluid() != net.minecraft.world.level.material.Fluids.f_76193_) {
                return FluidStack.EMPTY;
            }
            return drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            ThrusterGroup g = be.liveGroup();
            if (g == null || maxDrain <= 0) {
                return FluidStack.EMPTY;
            }
            int took = g.drainWater(maxDrain, action.simulate());
            return took <= 0 ? FluidStack.EMPTY : new FluidStack(net.minecraft.world.level.material.Fluids.f_76193_, took);
        }
    }

    /** Receive-only FE storage of the whole group. */
    static final class GroupEnergy implements IEnergyStorage {
        private final ThrusterBlockEntity be;

        GroupEnergy(ThrusterBlockEntity be) {
            this.be = be;
        }

        @Override
        public int receiveEnergy(int max, boolean simulate) {
            ThrusterGroup g = be.liveGroup();
            return g == null || max <= 0 ? 0 : g.receiveEnergy(max, simulate);
        }

        @Override
        public int extractEnergy(int max, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            ThrusterGroup g = be.liveGroup();
            return g == null ? be.energy : (int) Math.min(Integer.MAX_VALUE, g.totalEnergy());
        }

        @Override
        public int getMaxEnergyStored() {
            ThrusterGroup g = be.liveGroup();
            return g == null ? be.kind().energyRate() : (int) Math.min(Integer.MAX_VALUE, g.energyCapacity());
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return be.kind().energyRate() > 0;
        }
    }

    /** Fill-only tanks of the whole group (nothing can be pumped out, as in Starlance). */
    static final class GroupFluids implements IFluidHandler {
        private final ThrusterBlockEntity be;

        GroupFluids(ThrusterBlockEntity be) {
            this.be = be;
        }

        @Override
        public int getTanks() {
            return be.kind().tanks;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            ThrusterGroup g = be.liveGroup();
            return g == null || tank < 0 || tank >= getTanks() ? FluidStack.EMPTY : g.view(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            ThrusterGroup g = be.liveGroup();
            return ThrusterKind.TANK_PER_BLOCK * (g == null ? 1 : g.size());
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return be.kind().accepts(tank, stack.getFluid());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            ThrusterGroup g = be.liveGroup();
            if (g == null || resource.isEmpty()) {
                return 0;
            }
            for (int slot = 0; slot < getTanks(); slot++) {
                if (be.kind().accepts(slot, resource.getFluid())) {
                    return g.fill(slot, resource, action.simulate());
                }
            }
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }
}
