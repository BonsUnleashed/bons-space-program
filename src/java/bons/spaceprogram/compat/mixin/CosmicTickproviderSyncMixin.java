package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import net.lointain.cosmos.network.CosmosModVariables;
import net.lointain.cosmos.world.inventory.PlanetSelectorMenu;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.3.0: Cosmic Horizons' player tick (TickerProcedure -> GuiEventProcedure) calls TickproviderProcedure every tick; with the
 * planet menu closed it sets the player's "ticks" variable to 0 and sends the player's whole variable set to the client,
 * even when "ticks" is already 0 (20 packets a second per player, plus TicktimerProcedure's 20). Every other write of a
 * player variable in Cosmic Horizons syncs at once (121 of 121 checked), so the resend carries nothing new: skip the
 * procedure when the menu is closed and "ticks" is already 0 (what Cosmic Horizons' own GuiDataResetProcedure does).
 */
@Mixin(targets = "net.lointain.cosmos.procedures.TickproviderProcedure", remap = false)
public abstract class CosmicTickproviderSyncMixin {
    @Inject(method = "execute(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$skipIdleSync(Entity entity, CallbackInfo ci) {
        if (CompatConfig.cosmicTickerSyncSkip() && entity instanceof Player player && !(player.f_36096_ instanceof PlanetSelectorMenu)) {
            CosmosModVariables.PlayerVariables vars = entity.getCapability(CosmosModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
            if (vars != null && vars.ticks == 0.0) {
                ci.cancel();
            }
        }
    }
}
