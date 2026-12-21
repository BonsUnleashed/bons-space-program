package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.ShipsConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Cosmic Horizons' "/unlock" hint after every dimension change (GravityRefreshProcedure), off with supressess_unlock_hint. */
@Mixin(targets = "net.lointain.cosmos.procedures.GravityRefreshProcedure", remap = false)
public abstract class CosmicUnlockHintMixin {
    @WrapOperation(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/entity/Entity;)V", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/entity/player/Player;m_5661_(Lnet/minecraft/network/chat/Component;Z)V"))
    private static void bsp_ships$unlockHint(Player player, Component message, boolean overlay, Operation<Void> original) {
        if (!ShipsConfig.on(ShipsConfig.SUPPRESS_UNLOCK_HINT)) {
            original.call(player, message, overlay);
        }
    }
}
