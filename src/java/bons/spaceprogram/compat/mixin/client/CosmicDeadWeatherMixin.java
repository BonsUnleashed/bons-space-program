package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.PlanetWeatherRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * W12 client: Cosmic Horizons' textured-weather renderer (RenderCHOCOProcedure.execute) walks 21 x 21 columns every
 * frame in each world with weather_data (Venus, Uranus, Neptune, Glacio) and per column builds a DecimalFormat and looks
 * up a block entity (YawspeedProcedure) and the biome, then stores a constant false right before its only draw: it can
 * never draw (tools/compat_javap_proofs.py proves that with javap). PlanetWeatherRenderer draws that weather now; the scan is skipped.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.RenderCHOCOProcedure", remap = false)
public abstract class CosmicDeadWeatherMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$skipDeadScan(Event event, LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (PlanetWeatherRenderer.skipDeadScan()) {
            ci.cancel();
        }
    }
}
