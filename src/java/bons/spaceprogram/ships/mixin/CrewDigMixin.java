package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.helm.Aboard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 2.10.0: a block of the fast ship one walks on can be mined ({@link Aboard}). */
@Mixin(value = ServerPlayerGameMode.class, remap = false)
public abstract class CrewDigMixin {
    @WrapOperation(method = "m_214168_(Lnet/minecraft/core/BlockPos;Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;Lnet/minecraft/core/Direction;II)V",
            remap = false,
            at = {@At(value = "INVOKE", remap = false, target = "Lnet/minecraft/server/level/ServerPlayer;canReach(Lnet/minecraft/core/BlockPos;D)Z"),
                    // 2.21.0: what counts where Forge 47.4 has a yes to the first question from both of its answers; an older Forge does not ask it
                    @At(value = "INVOKE", remap = false, target = "Lnet/minecraft/server/level/ServerPlayer;canReachRaw(Lnet/minecraft/core/BlockPos;D)Z")})
    private boolean bsp_ships$dig(ServerPlayer player, BlockPos pos, double pad, Operation<Boolean> original) {
        return original.call(player, pos, pad) || Aboard.reaches(player, pos, pad);
    }
}
