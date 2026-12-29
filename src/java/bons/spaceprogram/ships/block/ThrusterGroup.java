package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ShipsConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Thrusters that act as one (Starlance's "brain", rebuilt): same kind, same facing, same mode, edge-connected in the
 * plane across their facing. The group shares one input (the strongest redstone signal on any member, or a computer in
 * peripheral mode), one energy buffer and one set of tanks (each member keeps its own share, so splitting or merging a
 * group never loses energy or fuel: Starlance lost the fluid of split-off groups and could freeze a group's thrust when
 * the block holding its data vanished). Groups are re-formed whenever a member or a neighbour changes; whichever member
 * ticks first runs the group for that tick.
 *
 * <p>Thrust: p = requested power (0..1) scaled down by what energy and fuel allow, without Starlance's rounding up of
 * every need to whole FE/mB (which gave far more thrust than asked at low signals); resources are taken exactly, with the
 * fractions carried to the next tick. Each member then pushes with p x strength x (ship scale volume) newtons.
 * {@link #limit} names what held the power below the request (Jade shows it, 2.1.0).
 */
public final class ThrusterGroup {
    /** Why a group pushed less than it was asked to (or not at all). */
    public enum Limit {
        // 2.6.1 (C8) appends NO_STEAM (a nuclear thruster's steam store ran dry) and INCOMPLETE (a big thruster misses a
        // part); the client gets the ordinal, so new reasons only ever go at the end
        NONE, NO_SIGNAL, NO_ENERGY, NO_FUEL, NEEDS_WATER, NO_STEAM, INCOMPLETE;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    final List<ThrusterBlockEntity> members = new ArrayList<>();
    final ThrusterKind kind;
    final Direction facing;
    final boolean global;
    private boolean valid = true;
    private long tickedAt = Long.MIN_VALUE;
    // published every tick; volatile because computers read them from their own threads
    /** Achieved power last tick (0..1). */
    volatile double power;
    /** Newtons per member last tick. */
    volatile double throttle;
    /** Asked-for power last tick (0..1). */
    volatile double requested;
    /** Newtons per member at full power on the current ship. */
    volatile double maxEach;
    volatile int publishedSize;
    /** What held the power below the request last tick. */
    volatile Limit limit = Limit.NONE;
    /** 2.12.0 (N1): the engines burn (or are asked to) and their propellant is nearly gone: the alarm aboard. */
    boolean low;
    /** Set by afford(): the resource that capped this tick's share. */
    private Limit capped = Limit.NONE;
    // 2.10.0 (the helm): what a helm asks for, and until which game time it holds; redstone, a computer or a channel win
    private double helmPower;
    private long helmUntil = Long.MIN_VALUE;
    private long helmWatch = Long.MIN_VALUE;
    private double available = 1.0;
    private boolean taken;
    private double energyDebt;
    private final double[] fluidDebt = new double[2];
    private double steamDebt;

    private ThrusterGroup(ThrusterKind kind, Direction facing, boolean global) {
        this.kind = kind;
        this.facing = facing;
        this.global = global;
    }

    boolean valid() {
        return valid;
    }

    void invalidate() {
        if (valid) {
            valid = false;
            for (ThrusterBlockEntity m : members) {
                if (m.group == this) {
                    m.group = null;
                }
            }
        }
    }

    int size() {
        return members.size();
    }

    /** Can {@code other} join a group started by {@code start}? */
    static boolean compatible(ThrusterBlockEntity start, ThrusterBlockEntity other) {
        return other.kind() == start.kind() && other.facing() == start.facing() && other.global == start.global && !other.m_58901_();
    }

    /** Collect the group of {@code start} (breadth first through loaded chunks only) and adopt start's computer settings. */
    static ThrusterGroup form(Level level, ThrusterBlockEntity start) {
        ThrusterGroup g = new ThrusterGroup(start.kind(), start.facing(), start.global);
        if (start.kind().big()) {
            // 2.6.1 (C8): a big (3 x 3 x 3) thruster is a unit of its own (its parts are not thruster block entities)
            if (start.group != null && start.group != g) {
                start.group.invalidate();
            }
            start.group = g;
            start.lastGroup = g;
            g.members.add(start);
            start.resync();
            return g;
        }
        ArrayDeque<ThrusterBlockEntity> queue = new ArrayDeque<>();
        java.util.HashSet<BlockPos> seen = new java.util.HashSet<>();
        queue.add(start);
        seen.add(start.m_58899_());
        Direction.Axis axis = g.facing.m_122434_();
        while (!queue.isEmpty()) {
            ThrusterBlockEntity m = queue.poll();
            if (m.group != null && m.group != g) {
                m.group.invalidate();
            }
            m.group = g;
            m.lastGroup = g;
            g.members.add(m);
            m.resync();
            for (Direction d : Direction.values()) {
                if (d.m_122434_() == axis) {
                    continue;
                }
                BlockPos n = m.m_58899_().m_121945_(d);
                if (!seen.add(n) || !level.m_46805_(n)) {
                    continue;
                }
                if (level.m_7702_(n) instanceof ThrusterBlockEntity other && compatible(start, other)) {
                    queue.add(other);
                }
            }
        }
        for (ThrusterBlockEntity m : g.members) {
            m.adoptComputerSettings(start);
        }
        // 2.10.0: one channel for the whole group, whichever member brings it (a block added to the group has none yet)
        String on = "";
        for (ThrusterBlockEntity m : g.members) {
            on = on.isEmpty() ? m.channel : on;
        }
        for (ThrusterBlockEntity m : g.members) {
            if (!m.channel.equals(on)) {
                m.channel = on;
                m.m_6596_();
            }
        }
        return g;
    }

    /** Run the group once per game tick (the first member to tick does it). */
    void tick(ServerLevel level) {
        long now = level.m_46467_();
        if (tickedAt == now) {
            return;
        }
        tickedAt = now;
        members.removeIf(ThrusterBlockEntity::m_58901_);
        if (members.isEmpty()) {
            invalidate();
            return;
        }
        ThrusterBlockEntity lead = members.get(0);
        double requested;
        if (lead.peripheralMode) {
            requested = lead.peripheralPower;
        } else {
            int signal = 0;
            for (ThrusterBlockEntity m : members) {
                signal = Math.max(signal, m.signal);
            }
            requested = signal / 15.0;
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, lead.m_58899_());
        double scale = shipScale(ship);
        int n = members.size();
        // 2.10.0: an engine on a channel follows it; one that nothing else drives may be driven by the ship's helm
        taken = lead.peripheralMode || requested > 0.0 || !lead.channel.isEmpty();
        if (!lead.peripheralMode && !lead.channel.isEmpty()) {
            requested = Math.max(requested, Math.max(0.0, bons.spaceprogram.ships.helm.ShipBus.read(ship, lead.channel, now)));
        } else if (!taken && now <= helmUntil) {
            requested = helmPower;
        }
        if (now <= helmWatch) {
            available = affordable(level, scale, n);
        }
        double p = requested;
        double strength;
        Limit why = requested <= 0.0 ? Limit.NO_SIGNAL : Limit.NONE;
        if (kind == ThrusterKind.CREATIVE) {
            strength = lead.creativeMax;
        } else if (kind.big() && lead.incomplete) {
            // said even without a signal: Jade shows a broken engine before it is asked to push
            strength = kind.strength();
            p = 0.0;
            why = Limit.INCOMPLETE;
        } else {
            strength = kind.strength();
            p = afford(level, p, scale, n);
            if (why == Limit.NONE && p < requested) {
                why = capped;
            }
        }
        if (p > 0.0 && kind.hasFlame() && ShipsConfig.on(ShipsConfig.THRUSTER_FLAME_IMPACT)) {
            FlameImpact.tick(level, this, p, scale, ship);
        }
        power = p;
        throttle = p * strength * scale;
        this.requested = requested;
        maxEach = strength * scale;
        publishedSize = n;
        limit = why;
        if (now % 10L == 0L) {
            low = runningLow(why);
        }
    }

    // ---- 2.10.0: the helm ---------------------------------------------------------------------------------------------

    /** The ship's helm asks for {@code power} (0..1) until game time {@code until}; it must keep asking. */
    public void helm(double power, long until) {
        helmPower = Math.max(0.0, Math.min(1.0, power));
        helmUntil = until;
    }

    /** A helm looks at this group: {@link #available} is kept up to date until {@code until}. */
    public void helmWatch(long until) {
        helmWatch = until;
    }

    public boolean helmDriven(long now) {
        return !taken && now <= helmUntil;
    }

    /** Redstone, a computer or a channel drives this group: the helm leaves it alone. */
    public boolean taken() {
        return taken;
    }

    public boolean alive() {
        return valid && !members.isEmpty();
    }

    /** Share of full power the stock pays for (0..1), as of the last tick. */
    public double available() {
        return available;
    }

    /** Newtons of the whole group at full power on its ship. */
    public double fullNewtons() {
        return maxEach * members.size();
    }

    public Direction pushes() {
        return facing;
    }

    public ThrusterKind kind() {
        return kind;
    }

    public boolean pushesAtCentreOfMass() {
        return global;
    }

    public Limit held() {
        return limit;
    }

    public double currentPower() {
        return power;
    }

    /** Where the group pushes (shipyard coordinates): the middle of its members. */
    public org.joml.Vector3d centre(org.joml.Vector3d out) {
        out.set(0.0, 0.0, 0.0);
        for (ThrusterBlockEntity m : members) {
            out.add(ThrusterShape.centre(m.m_58899_(), m.m_58900_()));
        }
        return out.div(Math.max(1, members.size()));
    }

    /** How full the group's own fuel stores are (0..1); -1 for engines that keep none. */
    public double stock() {
        int n = members.size();
        if (n == 0) {
            return -1.0;
        }
        if (kind.nuclear() && kind.steamBuffer() > 0) {
            return Math.min(1.0, totalSteam() / (double) steamCapacity());
        }
        if (kind == ThrusterKind.POWERFUL && ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL) > 0) {
            double room = (double) ThrusterKind.TANK_PER_BLOCK * n;
            return Math.min(1.0, Math.min(view(0).getAmount(), view(1).getAmount()) / room);
        }
        return -1.0;
    }

    /** The share of full power this tick's stock pays for; as {@link #afford} without paying. */
    private double affordable(ServerLevel level, double scale, int n) {
        if (kind == ThrusterKind.CREATIVE) {
            return 1.0;
        }
        double full = scale * n;
        if (full <= 0.0 || kind.big() && members.get(0).incomplete) {
            return 0.0;
        }
        double share = 1.0;
        if (kind.energyRate() > 0) {
            share = Math.min(share, totalEnergy() / (kind.energyRate() * full));
        }
        if (kind.nuclear() && kind.steamRate() > 0) {
            share = Math.min(share, totalSteam() / (kind.steamRate() * full));
        }
        if (kind == ThrusterKind.AIR) {
            double thin = 1.0 - AirDensity.of(level);
            int w = ShipsConfig.get(ShipsConfig.AIR_THRUSTER_WATER);
            if (thin > 0.0 && w > 0) {
                share = Math.min(share, total(0, Fluids.f_76193_) / (w * thin * full));
            }
        } else if (kind == ThrusterKind.POWERFUL) {
            int f = ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL);
            if (f > 0) {
                Fluid h = dominantFluid(0);
                Fluid o = dominantFluid(1);
                share = h == null || o == null ? 0.0 : Math.min(share, Math.min(total(1, o) / (f * full * ThrusterKind.volume(o)),
                        total(0, h) / (2.0 * f * full * ThrusterKind.volume(h))));
            }
        }
        return Math.max(0.0, Math.min(1.0, share));
    }

    /**
     * 2.12.0 (N1): asked to burn, and the scarcer of the two propellants is down to a quarter of the tanks (said until it is
     * back over a third), or a nuclear engine's steam does not keep up.
     */
    private boolean runningLow(Limit why) {
        if (requested <= 0.0) {
            return false;
        }
        if (kind.nuclear()) {
            return why == Limit.NO_STEAM;
        }
        if (kind != ThrusterKind.POWERFUL || ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL) <= 0) {
            return false;
        }
        Fluid h = dominantFluid(0);
        Fluid o = dominantFluid(1);
        long left = h == null || o == null ? 0L : Math.min(total(0, h), total(1, o));
        return left * (low ? 3L : 4L) < (long) ThrusterKind.TANK_PER_BLOCK * members.size();
    }

    /** What the group can pay for this tick, and pay it; {@link #capped} names the resource that limited it. */
    private double afford(ServerLevel level, double p, double scale, int n) {
        capped = Limit.NONE;
        if (p <= 0.0) {
            return 0.0;
        }
        double share = 1.0;
        Limit why = Limit.NONE;
        int rate = kind.energyRate();
        double needEnergy = rate * p * scale * n;
        if (rate > 0) {
            double s = needEnergy <= 0.0 ? 1.0 : totalEnergy() / needEnergy;
            if (s < share) {
                share = s;
                why = Limit.NO_ENERGY;
            }
        }
        Fluid fuel = null;
        Fluid hydrogen = null;
        double needFuel = 0.0;
        double needHydrogen = 0.0;
        double needSteam = 0.0;
        if (kind.nuclear() && kind.steamRate() > 0) {
            needSteam = kind.steamRate() * p * scale * n;
            double s = totalSteam() / needSteam;
            if (s < share) {
                share = s;
                why = Limit.NO_STEAM;
            }
        }
        switch (kind) {
            case AIR -> {
                double density = AirDensity.of(level);
                int w = ShipsConfig.get(ShipsConfig.AIR_THRUSTER_WATER);
                if (density < 1.0 && w > 0) {
                    fuel = Fluids.f_76193_;
                    needFuel = w * (1.0 - density) * p * scale * n;
                    double s = total(0, fuel) / needFuel;
                    if (s < share) {
                        share = s;
                        why = Limit.NEEDS_WATER;
                    }
                }
            }
            case POWERFUL -> {
                int f = ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL);
                if (f > 0) {
                    Fluid h = dominantFluid(0);
                    Fluid o = dominantFluid(1);
                    if (h == null || o == null) {
                        share = 0.0;
                        why = Limit.NO_FUEL;
                    } else {
                        needFuel = f * p * scale * n * ThrusterKind.volume(o);   // 2.12.0 (N4): fluorine, half
                        needHydrogen = 2.0 * f * p * scale * n * ThrusterKind.volume(h);   // methane, half
                        double s = Math.min(total(1, o) / needFuel, total(0, h) / needHydrogen);
                        if (s < share) {
                            share = s;
                            why = Limit.NO_FUEL;
                        }
                        fuel = o;
                        hydrogen = h;
                    }
                }
            }
            default -> {
            }
        }
        share = Math.max(0.0, Math.min(1.0, share));
        capped = share < 1.0 ? why : Limit.NONE;
        if (share <= 0.0) {
            return 0.0;
        }
        // pay exactly share x need; whole units leave the buffers, the fraction waits for the next tick
        if (rate > 0) {
            energyDebt += needEnergy * share;
            int take = (int) energyDebt;
            energyDebt -= drainEnergy(take);
        }
        if (fuel != null && needFuel > 0.0) {
            int slot = kind == ThrusterKind.POWERFUL ? 1 : 0;
            fluidDebt[slot] += needFuel * share;
            int take = (int) fluidDebt[slot];
            fluidDebt[slot] -= drainFluid(slot, fuel, take);
            if (kind == ThrusterKind.POWERFUL) {
                fluidDebt[0] += needHydrogen * share;
                int takeH = (int) fluidDebt[0];
                fluidDebt[0] -= hydrogen == null ? 0 : drainFluid(0, hydrogen, takeH);
            }
        }
        if (needSteam > 0.0) {
            // closed loop: every mB of steam the thrusters use leaves them as 1 mB of water
            steamDebt += needSteam * share;
            long take = (long) steamDebt;
            long got = drainSteam(take);
            steamDebt -= got;
            addWater(got);
        }
        return p * share;
    }

    private static double shipScale(LoadedServerShip ship) {
        if (ship == null) {
            return 1.0;
        }
        Vector3dc s = ship.getTransform().getShipToWorldScaling();
        return s.x() * s.y() * s.z();
    }

    // ---- shared stock (each member holds its own share) -----------------------------------------------------------------

    long totalEnergy() {
        long t = 0;
        for (ThrusterBlockEntity m : members) {
            t += m.energy;
        }
        return t;
    }

    long energyCapacity() {
        return (long) kind.energyRate() * members.size();
    }

    int receiveEnergy(int max, boolean simulate) {
        int rate = kind.energyRate();
        int left = max;
        for (ThrusterBlockEntity m : members) {
            if (left <= 0) {
                break;
            }
            int room = rate - m.energy;
            if (room <= 0) {
                continue;
            }
            int put = Math.min(room, left);
            if (!simulate) {
                m.energy += put;
                m.markUnsaved();
            }
            left -= put;
        }
        return max - left;
    }

    private int drainEnergy(int amount) {
        int left = amount;
        for (ThrusterBlockEntity m : members) {
            if (left <= 0) {
                break;
            }
            int take = Math.min(m.energy, left);
            if (take > 0) {
                m.energy -= take;
                m.markUnsaved();
                left -= take;
            }
        }
        return amount - left;
    }

    // ---- 2.6.1 (C8): steam in and water out of nuclear thrusters (each member holds its share) ------------------------

    long totalSteam() {
        long t = 0;
        for (ThrusterBlockEntity m : members) {
            t += m.steam;
        }
        return t;
    }

    long steamCapacity() {
        return kind.steamBuffer() * members.size();
    }

    long receiveSteam(long max, boolean simulate) {
        long cap = kind.steamBuffer();
        long left = max;
        for (ThrusterBlockEntity m : members) {
            if (left <= 0) {
                break;
            }
            long room = cap - m.steam;
            if (room <= 0) {
                continue;
            }
            long put = Math.min(room, left);
            if (!simulate) {
                m.steam += put;
                m.markUnsaved();
            }
            left -= put;
        }
        return max - left;
    }

    private long drainSteam(long amount) {
        long left = amount;
        for (ThrusterBlockEntity m : members) {
            if (left <= 0) {
                break;
            }
            long take = Math.min(m.steam, left);
            if (take > 0) {
                m.steam -= take;
                m.markUnsaved();
                left -= take;
            }
        }
        return amount - left;
    }

    long totalWater() {
        long t = 0;
        for (ThrusterBlockEntity m : members) {
            t += m.water;
        }
        return t;
    }

    /** Water into the members' stores (each holds as much as its steam store); what does not fit is vented. */
    private void addWater(long amount) {
        long cap = kind.steamBuffer();
        long left = amount;
        for (ThrusterBlockEntity m : members) {
            if (left <= 0) {
                break;
            }
            long room = cap - m.water;
            if (room <= 0) {
                continue;
            }
            int put = (int) Math.min(room, left);
            m.water += put;
            m.markUnsaved();
            left -= put;
        }
    }

    int drainWater(int max, boolean simulate) {
        int left = max;
        for (ThrusterBlockEntity m : members) {
            if (left <= 0) {
                break;
            }
            int take = Math.min(m.water, left);
            if (take > 0) {
                if (!simulate) {
                    m.water -= take;
                    m.markUnsaved();
                }
                left -= take;
            }
        }
        return max - left;
    }

    /** The fluid most of the slot's stock is made of (null if the slot is empty everywhere). */
    Fluid dominantFluid(int slot) {
        // one pass when every member holds the same fluid (the normal case)
        Fluid only = null;
        boolean mixed = false;
        for (ThrusterBlockEntity m : members) {
            FluidStack s = m.tanks[slot];
            if (!s.isEmpty()) {
                if (only == null) {
                    only = s.getFluid();
                } else if (s.getFluid() != only) {
                    mixed = true;
                    break;
                }
            }
        }
        if (!mixed) {
            return only;
        }
        Fluid best = null;
        long bestAmount = 0;
        for (ThrusterBlockEntity m : members) {
            FluidStack s = m.tanks[slot];
            if (!s.isEmpty()) {
                long a = total(slot, s.getFluid());
                if (a > bestAmount) {
                    bestAmount = a;
                    best = s.getFluid();
                }
            }
        }
        return best;
    }

    long total(int slot, Fluid fluid) {
        long t = 0;
        for (ThrusterBlockEntity m : members) {
            FluidStack s = m.tanks[slot];
            if (!s.isEmpty() && s.getFluid() == fluid) {
                t += s.getAmount();
            }
        }
        return t;
    }

    int fill(int slot, FluidStack stack, boolean simulate) {
        if (stack.isEmpty() || !kind.accepts(slot, stack.getFluid())) {
            return 0;
        }
        int left = stack.getAmount();
        for (ThrusterBlockEntity m : members) {
            if (left <= 0) {
                break;
            }
            FluidStack s = m.tanks[slot];
            if (!s.isEmpty() && !s.isFluidEqual(stack)) {
                continue;
            }
            int room = ThrusterKind.TANK_PER_BLOCK - s.getAmount();
            if (room <= 0) {
                continue;
            }
            int put = Math.min(room, left);
            if (!simulate) {
                if (s.isEmpty()) {
                    m.tanks[slot] = new FluidStack(stack, put);
                } else {
                    s.grow(put);
                }
                m.markUnsaved();
            }
            left -= put;
        }
        return stack.getAmount() - left;
    }

    private int drainFluid(int slot, Fluid fluid, int amount) {
        int left = amount;
        for (ThrusterBlockEntity m : members) {
            if (left <= 0) {
                break;
            }
            FluidStack s = m.tanks[slot];
            if (s.isEmpty() || s.getFluid() != fluid) {
                continue;
            }
            int take = Math.min(s.getAmount(), left);
            s.shrink(take);
            if (s.isEmpty()) {
                m.tanks[slot] = FluidStack.EMPTY;
            }
            m.markUnsaved();
            left -= take;
        }
        return amount - left;
    }

    /** One slot of the group as a single tank: the dominant fluid and its total amount. */
    FluidStack view(int slot) {
        Fluid f = dominantFluid(slot);
        return f == null ? FluidStack.EMPTY : new FluidStack(f, (int) Math.min(Integer.MAX_VALUE, total(slot, f)));
    }

    // ---- air density for the air thruster -------------------------------------------------------------------------------

    /**
     * air_thruster_density: "dimension=density" entries, "namespace:*" and "*" allowed; first match wins. Answers are kept
     * per dimension until the config list changes (Forge hands out a new list object on every config reload).
     */
    static final class AirDensity {
        private static final java.util.Map<ResourceKey<Level>, Double> CACHE = new java.util.concurrent.ConcurrentHashMap<>();
        private static volatile List<? extends String> cachedFor;

        private AirDensity() {
        }

        static double of(Level level) {
            List<? extends String> entries = ShipsConfig.get(ShipsConfig.AIR_DENSITY);
            if (entries != cachedFor) {
                CACHE.clear();
                cachedFor = entries;
            }
            ResourceKey<Level> key = level.m_46472_();
            Double d = CACHE.get(key);
            if (d == null) {
                d = parse(key, entries);
                CACHE.put(key, d);
            }
            return d;
        }

        private static double parse(ResourceKey<Level> key, List<? extends String> entries) {
            String id = key.m_135782_().toString();
            String ns = key.m_135782_().m_135827_() + ":*";
            for (String entry : entries) {
                int eq = entry.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = entry.substring(0, eq).trim();
                if (k.equals(id) || k.equals(ns) || k.equals("*")) {
                    try {
                        return Double.parseDouble(entry.substring(eq + 1).trim());
                    } catch (NumberFormatException bad) {
                        return 1.0;
                    }
                }
            }
            return 1.0;
        }
    }

    Direction exhaust() {
        return facing.m_122424_();
    }

    static Direction facingOf(ThrusterBlockEntity be) {
        return be.m_58900_().m_61143_(DirectionalBlock.f_52588_);
    }
}
