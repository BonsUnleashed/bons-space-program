package bons.spaceprogram.logistics.scoop;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import bons.spaceprogram.logistics.advancement.SpaceTriggers;
import bons.spaceprogram.standin.CosmicPower;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Gas scoop logic (server). Every 5 ticks: find the gas ahead (ScoopIntake, ship-aware), look up its fluid
 * (ScoopYields: per block, per-dimension overrides), and if there is energy and tank room add 5 x mb_per_tick x
 * multiplier mB for 5 x fe_per_tick FE. Every tick: push up to push_mb_per_tick into fluid handlers on every face but
 * the intake. The intake face exposes no fluid handler; the other faces drain only.
 */
public class GasScoopBlockEntity extends BlockEntity {
    private static final int CYCLE = 5;
    /** 2.6.12 (space sweep 6 LG2): a changed tank is sent to the players nearby at most this often (ticks). */
    private static final int SYNC_TICKS = 10;
    private static final String[] STATUS = {"idle", "working", "no_gas", "not_scoopable", "no_power", "tank_full", "hull", "off"};
    private static final int IDLE = 0, WORKING = 1, NO_GAS = 2, NOT_SCOOPABLE = 3, NO_POWER = 4, TANK_FULL = 5, HULL = 6, OFF = 7;

    private final FluidTank tank = new FluidTank(SpaceConfig.scoopTank()) {
        @Override
        protected void onContentsChanged() {
            GasScoopBlockEntity.this.m_6596_();
            GasScoopBlockEntity.this.syncDue = true;
        }
    };
    private boolean syncDue;
    private long nextSync;
    private final Energy energy = new Energy(Math.max(SpaceConfig.scoopEnergy(), SpaceConfig.scoopFe() * CYCLE));   // 2.14.0: room for one cycle, whatever the settings
    private final IFluidHandler drainOnly = new IFluidHandler() {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int t) {
            return tank.getFluid();
        }

        @Override
        public int getTankCapacity(int t) {
            return tank.getCapacity();
        }

        @Override
        public boolean isFluidValid(int t, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return tank.drain(resource, action);
        }

        @Override
        public FluidStack drain(int max, FluidAction action) {
            return tank.drain(max, action);
        }
    };
    private final LazyOptional<IFluidHandler> fluidCap = LazyOptional.of(() -> drainOnly);
    private final LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> energy);
    private UUID owner;
    private int status = IDLE;
    private String gas = "";
    private FluidStack demand=FluidStack.EMPTY;
    /** Shared server verdict for inspection and Jade. Partial cycles still work. */
    public Component verdict(){
        if(status==TANK_FULL && !demand.isEmpty() && !tank.isEmpty()){
            var existing=tank.getFluid();
            if(!existing.isFluidEqual(demand))return Component.m_237110_("bsp8.scoop.mixed",existing.getDisplayName(),demand.getDisplayName());
            return Component.m_237110_("bsp8.scoop.full",existing.getDisplayName(),demand.getAmount());
        }
        return Component.m_237115_("text.bons_space_program.scoop."+STATUS[status]);
    }
    private int timer;
    private long lastAward = -1000;

    public GasScoopBlockEntity(BlockPos pos, BlockState state) {
        super(Logistics.GAS_SCOOP_BE.get(), pos, state);
    }

    void setOwner(UUID owner) {
        this.owner = owner;
        m_6596_();
    }

    void serverTick(BlockState state) {
        Level level = this.f_58857_;
        if (level == null) {
            return;
        }
        if (level instanceof ServerLevel server) {
            CosmicPower.draw(server, this, energy);
        }
        Direction intake = state.m_61143_(DirectionalBlock.f_52588_);
        if (++timer % CYCLE == 0) {
            scoop(level, intake);
        }
        push(level, intake);
        // 2.6.12 (LG2): the block update carries this block entity's update packet (the tank) to the players nearby
        if (syncDue && level.m_46467_() >= nextSync) {
            syncDue = false;
            nextSync = level.m_46467_() + SYNC_TICKS;
            level.m_7260_(this.f_58858_, state, state, 2);
        }
    }

    private void scoop(Level level, Direction intake) {
        if (!SpaceConfig.scoop()) {
            status = OFF;
            return;
        }
        ScoopIntake.Hit hit = ScoopIntake.look(level, this.f_58858_, intake, SpaceConfig.scoopReach());
        if (hit == null) {
            status = NO_GAS;
            return;
        }
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(hit.state().m_60734_());
        gas = id == null ? "" : id.toString();
        ScoopYields.Yield yield = hit.state().m_204336_(ScoopYields.SCOOPABLE) ? ScoopYields.resolve(level.m_46472_(), hit.state().m_60734_()) : null;
        if (yield == null) {
            status = hit.ownHull() ? HULL : NOT_SCOOPABLE;
            return;
        }
        int mb = (int) Math.round(SpaceConfig.scoopMb() * yield.multiplier() * CYCLE);
        int fe = SpaceConfig.scoopFe() * CYCLE;
        if (mb <= 0) {
            status = NOT_SCOOPABLE;
            return;
        }
        if (fe > 0 && energy.getEnergyStored() < fe) {
            status = NO_POWER;
            return;
        }
        FluidStack out = new FluidStack(yield.fluid(), mb);
        demand=out;
        int room = tank.fill(out, IFluidHandler.FluidAction.SIMULATE);
        if (room <= 0) {
            status = TANK_FULL;
            return;
        }
        tank.fill(out, IFluidHandler.FluidAction.EXECUTE);
        energy.use((int) Math.ceil(fe * (double) room / mb));
        status = WORKING;
        award(level, out);
    }

    /** Space Program "gas harvest": the placer, if online, at most every 100 ticks per scoop. */
    private void award(Level level, FluidStack out) {
        if (owner == null || level.m_46467_() - lastAward < 100 || level.m_7654_() == null) {
            return;
        }
        lastAward = level.m_46467_();
        ServerPlayer player = level.m_7654_().m_6846_().m_11259_(owner);
        if (player != null) {
            ResourceLocation fluid = ForgeRegistries.FLUIDS.getKey(out.getFluid());
            SpaceTriggers.GAS_HARVEST.fire(player, Map.of("fluid", fluid == null ? "" : fluid.toString(), "gas", gas,
                    "dimension", level.m_46472_().m_135782_().toString()));
        }
    }

    private void push(Level level, Direction intake) {
        int max = SpaceConfig.scoopPush();
        if (tank.isEmpty() || max <= 0) {
            return;
        }
        for (Direction d : Direction.values()) {
            if (d == intake || tank.isEmpty()) {
                continue;
            }
            BlockEntity be = level.m_7702_(this.f_58858_.m_121945_(d));
            if (be == null || be instanceof GasScoopBlockEntity) {
                continue;
            }
            IFluidHandler target = be.getCapability(ForgeCapabilities.FLUID_HANDLER, d.m_122424_()).orElse(null);
            if (target == null) {
                continue;
            }
            FluidStack offer = tank.drain(max, IFluidHandler.FluidAction.SIMULATE);
            int taken = target.fill(offer, IFluidHandler.FluidAction.EXECUTE);
            if (taken > 0) {
                tank.drain(taken, IFluidHandler.FluidAction.EXECUTE);
            }
        }
    }

    /** The status word, as in the lang keys text.bons_space_program.scoop.&lt;status&gt; (Jade line, server side). */
    public String statusName() {
        return STATUS[status];
    }

    /** The block id of the gas last seen ahead ("" before the first look). */
    public String gas() {
        return gas;
    }

    Component status() {
        FluidStack f = tank.getFluid();
        MutableComponent line = Component.m_237115_("block.bons_space_program.gas_scoop").m_130940_(ChatFormatting.AQUA)
                .m_130946_(": ").m_7220_(verdict());
        if (!gas.isEmpty() && status != NO_GAS && status != OFF) {
            line.m_130946_(" (" + gas + ")");
        }
        line.m_130946_(" | ").m_7220_(f.isEmpty() ? Component.m_237115_("text.bons_space_program.scoop.empty")
                : f.getDisplayName().m_6881_().m_130946_(" " + f.getAmount()));
        line.m_130946_(" / " + tank.getCapacity() + " mB | " + energy.getEnergyStored() + " / " + energy.getMaxEnergyStored() + " FE");
        return line;
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        tank.readFromNBT(tag.m_128469_("Tank"));
        energy.set(tag.m_128451_("Energy"));
        owner = tag.m_128403_("Owner") ? tag.m_128342_("Owner") : null;
        gas = tag.m_128461_("Gas");
    }

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128365_("Tank", tank.writeToNBT(new CompoundTag()));
        tag.m_128405_("Energy", energy.getEnergyStored());
        if (owner != null) {
            tag.m_128362_("Owner", owner);
        }
        tag.m_128359_("Gas", gas);
    }

    // ---- 2.6.12 (space sweep 6 LG2): the client's copy of the tank (chunk data, then the block updates of serverTick) ----

    @Override
    public CompoundTag m_5995_() {
        CompoundTag tag = new CompoundTag();
        tag.m_128365_("Tank", tank.writeToNBT(new CompoundTag()));
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> m_58483_() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.m_195640_(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        tank.readFromNBT(tag.m_128469_("Tank"));
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket pkt) {
        CompoundTag tag = pkt.m_131708_();
        if (tag != null) {
            tank.readFromNBT(tag.m_128469_("Tank"));
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCap.cast();
        }
        if (cap == ForgeCapabilities.FLUID_HANDLER && (side == null || side != m_58900_().m_61143_(DirectionalBlock.f_52588_))) {
            return fluidCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        fluidCap.invalidate();
        energyCap.invalidate();
    }

    /** Receive-only Forge Energy buffer the scoop spends from. */
    private final class Energy extends EnergyStorage {
        Energy(int capacity) {
            super(capacity, capacity, 0);
        }

        void use(int fe) {
            this.energy = Math.max(0, this.energy - fe);
            GasScoopBlockEntity.this.m_6596_();
        }

        void set(int fe) {
            this.energy = Math.max(0, Math.min(this.capacity, fe));
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            int got = super.receiveEnergy(maxReceive, simulate);
            if (got > 0 && !simulate) {
                GasScoopBlockEntity.this.m_6596_();
            }
            return got;
        }
    }
}
