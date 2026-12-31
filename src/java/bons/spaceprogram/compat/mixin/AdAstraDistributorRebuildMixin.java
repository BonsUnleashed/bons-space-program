package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.compat.DistributorLog;
import bons.spaceprogram.standin.TheirDistributor;
import earth.terrarium.adastra.common.blockentities.machines.OxygenDistributorBlockEntity;
import earth.terrarium.adastra.common.config.MachineConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sweep item F15. An Ad Astra oxygen distributor rebuilds its bubble (flood fill, then air and 22 C on every cell) only
 * when (game time - position hash) is a multiple of distributionRefreshRate (100 ticks). A ship's jump (Bons Space Ships) to another
 * dimension moves the ship's chunks and creates a fresh block entity there with an empty bubble, so a sealed cabin had
 * neither air nor warmth for up to 99 ticks (oxygen 2 + cold 3 or heat 6 damage per second, through armour). A fresh
 * block entity is recognisable: MachineBlockEntity.initialized is not saved and Ad Astra's ticker runs serverTick before
 * firstTick sets it. So on that first server tick a distributor that was running (LIT travels in the block state) and
 * may run (redstone control) rebuilds at once; the normal tick right after decides as always (no energy or oxygen:
 * it clears the bubble and shuts down). Also after every chunk load, where it only refreshes the saved bubble early.
 * 2.21.0: in a world that was played without Ad Astra before, what fed the machine of ours that stood there goes on feeding it
 * (TheirDistributor), and that comes first.
 */
@Mixin(targets = "earth.terrarium.adastra.common.blockentities.machines.OxygenDistributorBlockEntity", remap = false)
public abstract class AdAstraDistributorRebuildMixin {
    @Shadow(remap = false)
    protected abstract void tickOxygen(ServerLevel level, BlockPos pos, BlockState state);

    @Inject(method = "serverTick(Lnet/minecraft/server/level/ServerLevel;JLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V",
            at = @At("HEAD"), remap = false)
    private void bsp_compat$rebuild(ServerLevel level, long time, BlockState state, BlockPos pos, CallbackInfo ci) {
        OxygenDistributorBlockEntity self = (OxygenDistributorBlockEntity) (Object) this;
        TheirDistributor.tick(level, pos, self);
        int rate = MachineConfig.distributionRefreshRate;
        // a refresh tick rebuilds anyway (no second flood fill in the same tick)
        if (!self.isInitialized() && self.isLit() && self.canFunction() && CompatConfig.distributorRebuildOnLoad()
                && (rate <= 0 || time % rate != 0L)) {
            tickOxygen(level, pos, state);
            DistributorLog.rebuilt(level, pos);
        }
    }
}
