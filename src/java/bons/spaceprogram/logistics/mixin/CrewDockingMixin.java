package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.stations.CrewFlights;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Land on a station from the planet menu: only on those of the world the crew left and of its moon or planet, or a station at Neptune would be the old jump again. */
@Mixin(targets = "earth.terrarium.adastra.common.network.messages.ServerboundLandOnSpaceStationPacket", remap = false)
public abstract class CrewDockingMixin {
    @Inject(method = "isAllowed(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/ChunkPos;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_logistics$crewDocking(ServerPlayer player, ServerLevel system, ChunkPos station, CallbackInfoReturnable<Boolean> cir) {
        if (!CrewFlights.mayDock(player, system, station)) {
            cir.setReturnValue(false);
        }
    }
}
