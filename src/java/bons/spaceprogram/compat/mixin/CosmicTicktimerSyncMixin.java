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
 * 1.3.0: the twin of CosmicTickproviderSyncMixin for TicktimerProcedure ("current_tick"): with the planet menu closed it
 * sets current_tick to 0 and resends the player's variables every tick; skip it when current_tick is already 0.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.TicktimerProcedure", remap = false)
public abstract class CosmicTicktimerSyncMixin {
    @Inject(method = "execute(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$skipIdleSync(Entity entity, CallbackInfo ci) {
        if (CompatConfig.cosmicTickerSyncSkip() && entity instanceof Player player && !(player.f_36096_ instanceof PlanetSelectorMenu)) {
            CosmosModVariables.PlayerVariables vars = entity.getCapability(CosmosModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
            if (vars != null && vars.current_tick == 0.0) {
                ci.cancel();
            }
        }
    }
}
