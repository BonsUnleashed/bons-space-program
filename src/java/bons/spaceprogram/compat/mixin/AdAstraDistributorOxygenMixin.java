package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sweep item T15. Ad Astra's distributor serverTick does, per working tick:
 * <pre>
 *   accumulatedFluid += f;                          // f = max(1, bubble blocks / 1500) mB, what its screen shows
 *   int whole = (int) (accumulatedFluid / 1000.0);
 *   if (whole > 0) { consumeDistribution(max(1, whole / 1000)); accumulatedFluid -= whole; }
 * </pre>
 * so after a free warm-up of 1000 / f ticks it takes 1 mB a tick for any bubble. With 1000.0 -> 1.0 and 1000 -> 1 the
 * same lines take exactly f mB every tick (f is a whole number, so the accumulator returns to 0), which is also the
 * amount its availability check (canCraftDistribution) already demands. The bug's backlog in the saved
 * "AccumulatedFluid" (about 1000 x f) is dropped on the first tick in fixed mode, so it is never consumed at once; that
 * also covers turning the switch on while the server runs. With the switch off Ad Astra's accounting is untouched.
 */
@Mixin(targets = "earth.terrarium.adastra.common.blockentities.machines.OxygenDistributorBlockEntity", remap = false)
public abstract class AdAstraDistributorOxygenMixin {
    @Shadow(remap = false)
    private double accumulatedFluid;

    @Inject(method = "serverTick(Lnet/minecraft/server/level/ServerLevel;JLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V",
            at = @At("HEAD"), remap = false)
    private void bsp_compat$backlog(ServerLevel level, long time, BlockState state, BlockPos pos, CallbackInfo ci) {
        // in fixed mode the accumulator is 0 after every tick; 1 or more can only be the old accounting's backlog
        if (this.accumulatedFluid >= 1.0 && CompatConfig.distributorFixedOxygenUse()) {
            this.accumulatedFluid = 0.0;
        }
    }

    @ModifyConstant(method = "serverTick(Lnet/minecraft/server/level/ServerLevel;JLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V",
            constant = @Constant(doubleValue = 1000.0), remap = false)
    private double bsp_compat$wholeMb(double perBucket) {
        return CompatConfig.distributorFixedOxygenUse() ? 1.0 : perBucket;
    }

    @ModifyConstant(method = "serverTick(Lnet/minecraft/server/level/ServerLevel;JLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V",
            constant = @Constant(intValue = 1000), remap = false)
    private int bsp_compat$noDivide(int divisor) {
        return CompatConfig.distributorFixedOxygenUse() ? 1 : divisor;
    }
}
