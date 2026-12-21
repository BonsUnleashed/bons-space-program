package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.ships.ShipsConfig;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmic Horizons' detonator beam renderer, off with disable_detonator_render (client config; on in this pack). */
@Mixin(targets = "net.lointain.cosmos.procedures.RayrendererProcedure", remap = false)
public abstract class CosmicRaySwitchMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DD)V", at = @At("HEAD"),
            cancellable = true, remap = false)
    private static void bsp_ships$detonator(Event event, LevelAccessor world, double partialTick, double ticks, CallbackInfo ci) {
        if (ShipsConfig.on(ShipsConfig.DISABLE_DETONATOR_RENDER)) {
            ci.cancel();
        }
    }
}
