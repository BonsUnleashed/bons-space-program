package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.assembly.AssembleResult;
import bons.spaceprogram.ships.assembly.RocketAssemblerBlockEntity;
import bons.spaceprogram.ships.block.DragInducerBlockEntity;
import bons.spaceprogram.ships.block.GyroBlockEntity;
import bons.spaceprogram.ships.block.MagnetBlockEntity;
import bons.spaceprogram.ships.block.ThrusterBlockEntity;
import bons.spaceprogram.ships.block.ThrusterPartBlockEntity;
import dan200.computercraft.api.ForgeComputerCraftAPI;
import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.ILuaCallback;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * CC: Tweaked peripherals with Starlance's names and methods, so existing Lua programs keep working:
 * starlance_thruster, starlance_gyro, starlance_drag_inducer, starlance_magnet, starlance_rocket_assembler.
 *
 * <p>Threads as in Starlance, without its off-thread world changes: the quick getters and setters run on the computer
 * thread and return at once (the blocks keep those settings in volatile fields and save, sync or spread them to the
 * group on their next server tick); energy, tanks, modes and assembly run on the server thread (mainThread).
 */
public final class ComputerPeripherals {
    private ComputerPeripherals() {
    }

    public static void register() {
        ForgeComputerCraftAPI.registerPeripheralProvider((level, pos, side) -> {
            BlockEntity be = level.m_7702_(pos);
            if (be instanceof ThrusterPartBlockEntity part) {
                // 2.6.1 (C8): a computer beside any block of a big thruster talks to the engine
                be = part.core();
            }
            IPeripheral p = null;
            if (be instanceof ThrusterBlockEntity t) {
                p = new Thruster(t);
            } else if (be instanceof bons.spaceprogram.ships.engine.ManeuveringThrusterBlockEntity m) {
                p = new Maneuvering(m);   // 2.17.0
            } else if (be instanceof GyroBlockEntity g) {
                p = new Gyro(g);
            } else if (be instanceof DragInducerBlockEntity d) {
                p = new Drag(d);
            } else if (be instanceof MagnetBlockEntity m) {
                p = new Magnet(m);
            } else if (be instanceof RocketAssemblerBlockEntity a) {
                p = (Assembler) a.peripheral(Assembler::new);
            }
            IPeripheral found = p;
            return found == null ? LazyOptional.empty() : LazyOptional.of(() -> found);
        });
    }

    private static LuaException redstoneOnly() {
        return new LuaException("Peripheral mode is off, redstone control only");
    }

    /** CC's own tank lookup: a peripheral's target that is, or offers, a fluid handler. */
    private static IFluidHandler tankOf(IPeripheral p) {
        Object target = p == null ? null : p.getTarget();
        if (target instanceof BlockEntity be && be.m_58901_()) {
            return null;
        }
        if (target instanceof ICapabilityProvider provider) {
            LazyOptional<IFluidHandler> cap = provider.getCapability(ForgeCapabilities.FLUID_HANDLER);
            if (cap.isPresent()) {
                return cap.orElseThrow(IllegalStateException::new);
            }
        }
        return target instanceof IFluidHandler h ? h : null;
    }

    /** CC's moveFluid: drain (simulated) at most limit, fill what the target takes, then drain exactly that. */
    private static int moveFluid(IFluidHandler from, FluidStack extracted, int limit, IFluidHandler to) {
        if (extracted == null || extracted.isEmpty()) {
            return 0;
        }
        FluidStack stack = extracted.copy();
        stack.setAmount(Math.min(stack.getAmount(), limit));
        int inserted = to.fill(stack.copy(), IFluidHandler.FluidAction.EXECUTE);
        if (inserted <= 0) {
            return 0;
        }
        stack.setAmount(inserted);
        from.drain(stack, IFluidHandler.FluidAction.EXECUTE);
        return inserted;
    }

    private static int move(IFluidHandler from, IFluidHandler to, int limit, Fluid only) {
        if (only == null) {
            return moveFluid(from, from.drain(limit, IFluidHandler.FluidAction.SIMULATE), limit, to);
        }
        return moveFluid(from, from.drain(new FluidStack(only, limit), IFluidHandler.FluidAction.SIMULATE), limit, to);
    }

    private static Fluid fluidNamed(Optional<String> name) throws LuaException {
        if (name.isEmpty()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.m_135820_(name.get());
        Fluid f = id == null ? null : ForgeRegistries.FLUIDS.getValue(id);
        if (f == null || !id.equals(ForgeRegistries.FLUIDS.getKey(f))) {
            throw new LuaException("Unknown fluid '" + name.get() + "'");
        }
        return f;
    }

    /** starlance_thruster: the whole group of the block it is attached to. */
    public static final class Thruster implements IPeripheral {
        /**
         * Starlance's order (CC's generic peripheral adds fluid_storage before energy_storage); peripheral.getType returns
         * the set in its iteration order, and Set.of's order of two elements changes from one JVM start to the next.
         */
        private static final Set<String> TYPES = Collections.unmodifiableSet(new LinkedHashSet<>(List.of("fluid_storage", "energy_storage")));
        private final ThrusterBlockEntity be;

        Thruster(ThrusterBlockEntity be) {
            this.be = be;
        }

        @Override
        public String getType() {
            return "starlance_thruster";
        }

        @Override
        public Set<String> getAdditionalTypes() {
            return TYPES;
        }

        @Override
        public Object getTarget() {
            return be;
        }

        @Override
        public boolean equals(IPeripheral other) {
            return other instanceof Thruster t && t.be == be;
        }

        @LuaFunction
        public final String getThrusterType() {
            return be.kind().id;
        }

        @LuaFunction(mainThread = true)
        public final Object[] getMode() {
            return be.global() ? new Object[] {"GLOBAL", 2} : new Object[] {"POSITION", 1};
        }

        @LuaFunction(mainThread = true)
        public final void setMode(IArguments args) throws LuaException {
            if (!ShipsConfig.on(ShipsConfig.THRUSTER_MODE_TOGGLE)) {
                throw new LuaException("Thruster mode toggle disabled in server config");
            }
            Object a = args.get(0);
            boolean global;
            if (a instanceof String s) {
                if (s.equalsIgnoreCase("GLOBAL")) {
                    global = true;
                } else if (s.equalsIgnoreCase("POSITION")) {
                    global = false;
                } else {
                    throw new LuaException("Unknown thruster mode");
                }
            } else if (a instanceof Number n) {
                if (n.doubleValue() == 1.0) {
                    global = false;
                } else if (n.doubleValue() == 2.0) {
                    global = true;
                } else {
                    throw new LuaException("Unknown thruster mode");
                }
            } else {
                throw new LuaException("bad argument #1 (string or number expected)");
            }
            be.setGroupMode(global);
        }

        @LuaFunction
        public final boolean getPeripheralMode() {
            return be.peripheralMode();
        }

        @LuaFunction
        public final void setPeripheralMode(boolean on) {
            be.setPeripheralMode(on);
        }

        @LuaFunction
        public final double getPower() {
            return be.requestedPower();
        }

        @LuaFunction
        public final void setPower(double power) throws LuaException {
            if (!be.peripheralMode()) {
                throw redstoneOnly();
            }
            be.setPeripheralPower(power);
        }

        @LuaFunction
        public final int getThrusters() {
            return be.groupSize();
        }

        @LuaFunction
        public final double getTotalMaxThrottle() {
            return be.eachMaxThrottle() * be.groupSize();
        }

        @LuaFunction
        public final double getTotalThrottle() {
            return be.eachThrottle() * be.groupSize();
        }

        @LuaFunction
        public final double getEachMaxThrottle() {
            return be.eachMaxThrottle();
        }

        @LuaFunction
        public final double getEachThrottle() {
            return be.eachThrottle();
        }

        // energy_storage (CC's method names; the group's buffer)

        @LuaFunction(mainThread = true)
        public final long getEnergy() {
            return be.groupEnergy();
        }

        @LuaFunction(mainThread = true)
        public final long getEnergyCapacity() {
            return be.groupEnergyCapacity();
        }

        // fluid_storage (CC's method names; the group's fill-only tanks, none on the creative thruster)

        @LuaFunction(mainThread = true)
        public final Map<Integer, Map<String, ?>> tanks() {
            Map<Integer, Map<String, ?>> out = new HashMap<>();
            IFluidHandler h = be.groupFluids();
            for (int i = 0; h != null && i < h.getTanks(); i++) {
                FluidStack s = h.getFluidInTank(i);
                if (!s.isEmpty()) {
                    Map<String, Object> row = new HashMap<>(4);
                    row.put("name", String.valueOf(ForgeRegistries.FLUIDS.getKey(s.getFluid())));
                    row.put("amount", s.getAmount());
                    out.put(i + 1, row);
                }
            }
            return out;
        }

        @LuaFunction(mainThread = true)
        public final int pushFluid(IComputerAccess computer, String toName, Optional<Integer> limit, Optional<String> fluidName)
                throws LuaException {
            fluidNamed(fluidName);
            IPeripheral location = computer.getAvailablePeripheral(toName);
            if (location == null) {
                throw new LuaException("Target '" + toName + "' does not exist");
            }
            if (tankOf(location) == null) {
                throw new LuaException("Target '" + toName + "' is not an tank");
            }
            if (limit.orElse(Integer.MAX_VALUE) <= 0) {
                throw new LuaException("Limit must be > 0");
            }
            return 0; // the tanks give nothing back (Starlance's rule)
        }

        @LuaFunction(mainThread = true)
        public final int pullFluid(IComputerAccess computer, String fromName, Optional<Integer> limit, Optional<String> fluidName)
                throws LuaException {
            Fluid only = fluidNamed(fluidName);
            IPeripheral location = computer.getAvailablePeripheral(fromName);
            if (location == null) {
                throw new LuaException("Source '" + fromName + "' does not exist");
            }
            IFluidHandler from = tankOf(location);
            if (from == null) {
                throw new LuaException("Source '" + fromName + "' is not an tank");
            }
            int actual = limit.orElse(Integer.MAX_VALUE);
            if (actual <= 0) {
                throw new LuaException("Limit must be > 0");
            }
            IFluidHandler to = be.groupFluids();
            return to == null ? 0 : move(from, to, actual, only);
        }
    }

    /** maneuvering_thruster (2.17.0): directions are the shipyard's (north, up, ...), the way the ship is pushed. */
    public static final class Maneuvering implements IPeripheral {
        private final bons.spaceprogram.ships.engine.ManeuveringThrusterBlockEntity be;

        Maneuvering(bons.spaceprogram.ships.engine.ManeuveringThrusterBlockEntity be) {
            this.be = be;
        }

        @Override
        public String getType() {
            return "maneuvering_thruster";
        }

        @Override
        public Object getTarget() {
            return be;
        }

        @Override
        public boolean equals(IPeripheral other) {
            return other instanceof Maneuvering m && m.be == be;
        }

        private net.minecraft.core.Direction way(String name) throws LuaException {
            net.minecraft.core.Direction d = net.minecraft.core.Direction.m_122402_(name);
            if (d == null || d.m_122434_() == be.facing().m_122434_()) {
                throw new LuaException("No jet pushes to '" + name + "'");
            }
            return d;
        }

        /** The four ways it can push. */
        @LuaFunction
        public final List<String> getDirections() {
            List<String> out = new java.util.ArrayList<>(4);
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                if (d.m_122434_() != be.facing().m_122434_()) {
                    out.add(d.m_122433_());
                }
            }
            return out;
        }

        @LuaFunction
        public final boolean getPeripheralMode() {
            return be.peripheralMode();
        }

        @LuaFunction
        public final void setPeripheralMode(boolean on) {
            be.setPeripheralMode(on);
        }

        @LuaFunction
        public final double getPower(String direction) throws LuaException {
            return be.power(way(direction));
        }

        @LuaFunction
        public final void setPower(String direction, double power) throws LuaException {
            if (!be.peripheralMode()) {
                throw redstoneOnly();
            }
            be.setPower(way(direction), power);
        }

        @LuaFunction
        public final double getEachMaxThrottle() {
            return be.fullNewtons();
        }

        @LuaFunction(mainThread = true)
        public final int getEnergy() {
            return be.energyStored();
        }

        @LuaFunction(mainThread = true)
        public final int getWater() {
            return be.waterStored();
        }
    }

    /** starlance_gyro. */
    public static final class Gyro implements IPeripheral {
        private final GyroBlockEntity be;

        Gyro(GyroBlockEntity be) {
            this.be = be;
        }

        @Override
        public String getType() {
            return "starlance_gyro";
        }

        @Override
        public Object getTarget() {
            return be;
        }

        @Override
        public boolean equals(IPeripheral other) {
            return other instanceof Gyro g && g.be == be;
        }

        @LuaFunction
        public final boolean getPeripheralMode() {
            return be.peripheralMode();
        }

        @LuaFunction
        public final void setPeripheralMode(boolean on) {
            be.setPeripheralMode(on);
        }

        @LuaFunction
        public final void stop() throws LuaException {
            if (!be.peripheralMode()) {
                throw new LuaException("Peripheral mode is off");
            }
            be.setTorque(0.0, 0.0, 0.0);
        }

        @LuaFunction
        public final double getTorqueForce() {
            return ShipsConfig.get(ShipsConfig.GYRO_STRENGTH);
        }

        @LuaFunction
        public final Object[] getTorque() {
            double[] t = be.torque();
            return new Object[] {t[0], t[1], t[2]};
        }

        @LuaFunction
        public final void setTorque(double x, double y, double z) throws LuaException {
            if (!be.peripheralMode()) {
                throw new LuaException("Peripheral mode is off");
            }
            be.setTorque(x, y, z);
        }
    }

    /** starlance_drag_inducer. */
    public static final class Drag implements IPeripheral {
        private final DragInducerBlockEntity be;

        Drag(DragInducerBlockEntity be) {
            this.be = be;
        }

        @Override
        public String getType() {
            return "starlance_drag_inducer";
        }

        @Override
        public Object getTarget() {
            return be;
        }

        @Override
        public boolean equals(IPeripheral other) {
            return other instanceof Drag d && d.be == be;
        }

        @LuaFunction
        public final boolean getPeripheralMode() {
            return be.peripheralMode();
        }

        @LuaFunction
        public final void setPeripheralMode(boolean on) {
            be.setPeripheralMode(on);
        }

        @LuaFunction
        public final boolean isEnabled() {
            return be.enabled();
        }

        @LuaFunction
        public final void setEnabled(boolean on) throws LuaException {
            if (!be.peripheralMode()) {
                throw redstoneOnly();
            }
            be.setEnabled(on);
        }
    }

    /** starlance_magnet. */
    public static final class Magnet implements IPeripheral {
        private final MagnetBlockEntity be;

        Magnet(MagnetBlockEntity be) {
            this.be = be;
        }

        @Override
        public String getType() {
            return "starlance_magnet";
        }

        @Override
        public Object getTarget() {
            return be;
        }

        @Override
        public boolean equals(IPeripheral other) {
            return other instanceof Magnet m && m.be == be;
        }

        @LuaFunction
        public final boolean isGenerator() {
            return be.generator();
        }

        @LuaFunction
        public final void setGenerator(boolean on) {
            be.setGenerator(on);
        }

        @LuaFunction
        public final boolean getPeripheralMode() {
            return be.peripheralMode();
        }

        @LuaFunction
        public final void setPeripheralMode(boolean on) {
            be.setPeripheralMode(on);
        }

        @LuaFunction
        public final double getPower() {
            return be.power();
        }

        @LuaFunction
        public final void setPower(double p) throws LuaException {
            if (!be.peripheralMode()) {
                throw redstoneOnly();
            }
            be.setPower((float) p);
        }
    }

    /**
     * starlance_rocket_assembler: assemble([slug]) waits until the assembly ends and returns true, or false and the
     * reason (no_block, chunk_unloaded, no_energy, ...). Events rocket_assemble_success(id) and
     * rocket_assemble_failed(id, false, reason) go to every attached computer, for redstone-started assemblies too. The
     * id is a small number per assembler: Starlance used the packed block position, which a Lua number cannot always
     * hold exactly, so its assemble() could wait forever far from 0,0; it also never cleared its busy flag after an
     * "Already assembling" error, so that peripheral refused every later assemble().
     */
    public static final class Assembler implements IPeripheral {
        private static final AtomicInteger IDS = new AtomicInteger();
        private final RocketAssemblerBlockEntity be;
        private final int id = IDS.incrementAndGet();
        private final Set<IComputerAccess> computers = ConcurrentHashMap.newKeySet();

        Assembler(RocketAssemblerBlockEntity be) {
            this.be = be;
            be.onFinish(this::finished);
        }

        @Override
        public String getType() {
            return "starlance_rocket_assembler";
        }

        @Override
        public Set<String> getAdditionalTypes() {
            return Set.of("energy_storage");
        }

        @Override
        public Object getTarget() {
            return be;
        }

        @Override
        public boolean equals(IPeripheral other) {
            return other instanceof Assembler a && a.be == be;
        }

        @Override
        public void attach(IComputerAccess computer) {
            computers.add(computer);
        }

        @Override
        public void detach(IComputerAccess computer) {
            computers.remove(computer);
            Waiter w = current.get();
            if (w != null && w.computer == computer) {
                // the computer stopped (or the modem went) while it waited: free the assembler for the next call
                current.compareAndSet(w, null);
            }
        }

        private void finished(AssembleResult r) {
            // the assembly is over, so is any assemble() call on it, even one whose coroutine will never read the event
            // (Ctrl+T, or a parallel.waitForAny branch that was dropped)
            current.set(null);
            for (IComputerAccess c : computers) {
                if (r == AssembleResult.SUCCESS) {
                    c.queueEvent("rocket_assemble_success", id);
                } else {
                    c.queueEvent("rocket_assemble_failed", id, false, r.id);
                }
            }
        }

        @LuaFunction
        public final boolean isAssembling() {
            return be.assembling();
        }

        /**
         * Computer thread (CC lets only computer-thread functions wait for events): the assembly starts on the server
         * thread at its next task, and the call waits for this assembler's finish event. A start refused because the block
         * is already assembling (redstone got there first) arrives as rocket_assemble_failed(id, true, "Already
         * assembling") for the asking computer and is raised as a Lua error.
         */
        @LuaFunction
        public final MethodResult assemble(IComputerAccess computer, Optional<String> slug) throws LuaException {
            Waiter waiter = new Waiter(computer);
            if (!current.compareAndSet(null, waiter)) {
                throw new LuaException("Already assembling");
            }
            net.minecraft.server.MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null) {
                current.compareAndSet(waiter, null);
                throw new LuaException("No server");
            }
            String name = slug.orElse(null);
            server.execute(() -> {
                boolean started;
                try {
                    started = !be.m_58901_() && be.start(name);
                } catch (RuntimeException e) {
                    started = false;
                }
                if (!started) {
                    computer.queueEvent("rocket_assemble_failed", id, true, "Already assembling");
                }
            });
            // raw: CC's pullEvent throws "Terminated" on Ctrl+T without calling the callback, which left this assembler
            // "Already assembling" until the computer rebooted (SHIPS-06); the Waiter sees the terminate and frees it
            return MethodResult.pullEventRaw(null, waiter);
        }

        /** The assemble() call in progress on this assembler (null: none); each call has its own Waiter. */
        private final java.util.concurrent.atomic.AtomicReference<Waiter> current = new java.util.concurrent.atomic.AtomicReference<>();

        private final class Waiter implements ILuaCallback {
            final IComputerAccess computer;

            Waiter(IComputerAccess computer) {
                this.computer = computer;
            }

            @Override
            public MethodResult resume(Object[] event) throws LuaException {
                if (event.length >= 1 && "terminate".equals(event[0])) {
                    // the assembly itself goes on (it is already running on the server); only this wait ends
                    current.compareAndSet(this, null);
                    throw new LuaException("Terminated");
                }
                if (event.length >= 2 && event[1] instanceof Number n && n.intValue() == id) {
                    if ("rocket_assemble_success".equals(event[0])) {
                        current.compareAndSet(this, null);
                        return MethodResult.of(true);
                    }
                    if ("rocket_assemble_failed".equals(event[0]) && event.length >= 4) {
                        current.compareAndSet(this, null);
                        if (Boolean.TRUE.equals(event[2])) {
                            throw new LuaException(String.valueOf(event[3]));
                        }
                        return MethodResult.of(false, event[3]);
                    }
                }
                return MethodResult.pullEventRaw(null, this);
            }
        }

        @LuaFunction(mainThread = true)
        public final int getEnergy() {
            return be.energy().getEnergyStored();
        }

        @LuaFunction(mainThread = true)
        public final int getEnergyCapacity() {
            return be.energy().getMaxEnergyStored();
        }
    }
}
