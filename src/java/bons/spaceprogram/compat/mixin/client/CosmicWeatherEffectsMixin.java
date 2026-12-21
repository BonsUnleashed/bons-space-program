package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.PlanetWeatherRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * W12 client: Cosmic Horizons' weather effects (PlayJellyProcedure, its CUSTOM_EFFECTS predicate in place of vanilla's
 * tickRain, every client tick). In a world with weather_data it walks 21 x 21 columns with a biome lookup each and then
 * stores a constant false before playing the data's sounds, so nothing ever played (tools/compat_javap_proofs.py proves it with javap), and
 * returns true. That walk is skipped (returning true, as it does); PlanetWeatherRenderer plays the data's sounds from the
 * client tick by the world's rain level. Worlds without weather_data keep Cosmic Horizons' own effects.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.PlayJellyProcedure", remap = false)
public abstract class CosmicWeatherEffectsMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$effects(Event event, LevelAccessor world, Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (PlanetWeatherRenderer.skipDeadEffects(world, entity)) {
            cir.setReturnValue(true);
        }
    }
}
