package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.CosmicScanGate;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Power-line spark renderer: its per-frame block-entity scan runs only while a cosmos:transmission block is loaded (CosmicScanGate). */
@Mixin(targets = "net.lointain.cosmos.procedures.EgraphicProcedure", remap = false)
public abstract class CosmicTransmissionScanMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;)V", at = @At("HEAD"),
            cancellable = true, remap = false)
    private static void bsp_compat$gate(Event event, LevelAccessor world, CallbackInfo ci) {
        if (!CosmicScanGate.allows(CosmicScanGate.TRANSMISSION)) {
            ci.cancel();
        }
    }
}
