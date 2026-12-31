package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.frontier.machine.Cabins;
import earth.terrarium.adastra.common.blockentities.machines.OxygenDistributorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2.19.0 (DS4, the garden deck): the plants in an oxygen distributor's room give it oxygen each time it has gone through the room. */
@Mixin(value = OxygenDistributorBlockEntity.class, remap = false)
public abstract class DistributorGardenMixin {
    @Inject(method = "tickOxygen", at = @At("RETURN"), remap = false)
    private void bsp_life$plants(ServerLevel level, BlockPos pos, BlockState state, CallbackInfo ci) {
        Cabins.breathe((OxygenDistributorBlockEntity) (Object) this, level);
    }
}
