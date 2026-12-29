package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.helm.Aboard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 2.10.0: a chest or a machine aboard the fast ship one walks on stays open ({@link Aboard}). */
@Mixin(value = {ServerPlayer.class, Player.class}, remap = false)
public abstract class CrewMenuMixin {
    @WrapOperation(method = "m_8119_()V", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;m_6875_(Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean bsp_ships$menu(AbstractContainerMenu menu, Player player, Operation<Boolean> original) {
        return original.call(menu, player) || Aboard.staysOpen(player, () -> original.call(menu, player));
    }
}
