package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.CosmicScanGate;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Projector-table hologram renderer: its per-frame block-entity scan runs only while a projector table is loaded (CosmicScanGate). */
@Mixin(targets = "net.lointain.cosmos.procedures.ProjectionRendererProcedure", remap = false)
public abstract class CosmicProjectorScanMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DD)V", at = @At("HEAD"),
            cancellable = true, remap = false)
    private static void bsp_compat$gate(Event event, LevelAccessor world, double partialTick, double ticks, CallbackInfo ci) {
        if (!CosmicScanGate.allows(CosmicScanGate.PROJECTOR)) {
            ci.cancel();
        }
    }
}
