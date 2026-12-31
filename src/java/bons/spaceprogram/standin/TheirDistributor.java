package bons.spaceprogram.standin;

import bons.spaceprogram.compat.mixin.AdAstraPlanetHandlerAccessor;
import bons.spaceprogram.lifesupport.Air;
import earth.terrarium.adastra.common.blockentities.machines.OxygenDistributorBlockEntity;
import earth.terrarium.adastra.common.blocks.base.MachineBlock;
import earth.terrarium.adastra.common.handlers.PlanetHandler;
import earth.terrarium.botarium.common.energy.impl.WrappedBlockEnergyContainer;
import earth.terrarium.botarium.common.fluid.base.FluidHolder;
import earth.terrarium.botarium.common.fluid.impl.WrappedBlockFluidContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.21.0, only with Ad Astra: its oxygen distributor, where one of ours stood while the world was played without it ({@link OldChunks} marks
 * it). What was built around ours goes on working: the chest of oxygen buckets beside it, and Cosmic Horizons' power ({@link CosmicPower}).
 * One that somebody puts down is Ad Astra's own in every way.
 */
public final class TheirDistributor {
    /** The tank an air machine of Ad Astra's gives from; the other one is for what comes in to be made into oxygen. */
    private static final int TANK = 1;

    private TheirDistributor() {
    }

    /** At the beginning of every tick of one (AdAstraDistributorRebuildMixin). */
    public static void tick(ServerLevel level, BlockPos pos, OxygenDistributorBlockEntity machine) {
        CosmicPower.draw(level, machine);
        CompoundTag own = machine.getPersistentData();
        if (!own.m_128471_(OldChunks.OURS)) {
            return;
        }
        BlockState state = machine.m_58900_();
        if (!machine.isInitialized() && state.m_61143_(MachineBlock.POWERED) != level.m_276867_(pos)) {   // ours does not mind redstone: this one may
            level.m_7731_(pos, state.m_61124_(MachineBlock.POWERED, level.m_276867_(pos)), 3);
        }
        WrappedBlockEnergyContainer power = machine.getEnergyStorage();
        int fe = some(own, OldChunks.POWER, power.getMaxCapacity() - power.getStoredEnergy(), power.getMaxCapacity());
        if (fe > 0) {
            left(own, OldChunks.POWER, power.internalInsert(fe, false));
        }
        WrappedBlockFluidContainer tanks = machine.getFluidContainer();
        long room = tanks.getTankCapacity(TANK) - tanks.getFluids().get(TANK).getFluidAmount();
        int mb = some(own, OldChunks.OXYGEN, room, tanks.getTankCapacity(TANK));
        if (mb > 0) {
            left(own, OldChunks.OXYGEN, fill(tanks, mb));
        } else if (room >= OxygenBuckets.FULL && machine.canFunction() && (level.m_46467_() + pos.hashCode()) % 20L == 0L
                && OxygenBuckets.take(level, pos, out(state, pos))) {
            fill(tanks, OxygenBuckets.FULL);
        }
    }

    /** How much of what is left it takes in now: nothing before a tenth of its store is free, each time tells everybody who sees it. */
    private static int some(CompoundTag own, String what, long room, long all) {
        int left = own.m_128451_(what);
        return left <= 0 || room < Math.min(left, Math.max(1L, all / 10L)) ? 0 : (int) Math.min(left, room);
    }

    private static void left(CompoundTag own, String what, long taken) {
        int left = taken <= 0L ? 0 : own.m_128451_(what) - (int) taken;   // it will not have it: no use asking for ever
        if (left > 0) {
            own.m_128405_(what, left);
        } else {
            own.m_128473_(what);
        }
    }

    private static long fill(WrappedBlockFluidContainer tanks, int mb) {
        return tanks.internalInsert(FluidHolder.ofMillibuckets(ForgeRegistries.FLUIDS.getValue(Air.fluid("oxygen")), mb), false);
    }

    /** The block its air comes out into. */
    private static BlockPos out(BlockState state, BlockPos pos) {
        return switch (state.m_61143_(BlockStateProperties.f_61376_)) {
            case FLOOR -> pos.m_7494_();
            case CEILING -> pos.m_7495_();
            default -> pos.m_121945_(state.m_61143_(MachineBlock.FACING));
        };
    }

    /**
     * The first start with Ad Astra after some without it: which block has air and warmth and how heavy one is there it keeps in a list of its
     * own, and that is as old as the last time it was here. The machines that still stand write theirs down again as soon as they run.
     */
    static void forgetAir(MinecraftServer server) {
        for (ServerLevel level : server.m_129785_()) {
            ((AdAstraPlanetHandlerAccessor) PlanetHandler.read(level)).bsp_compat$planetData().clear();
        }
    }
}
