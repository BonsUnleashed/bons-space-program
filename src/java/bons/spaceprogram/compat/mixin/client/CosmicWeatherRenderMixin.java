package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.client.PlanetWeatherRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * W12 client: Cosmic Horizons' weather renderer (DisableWeatherProcedure, its CUSTOM_WEATHER predicate in place of
 * vanilla's renderSnowAndRain, every frame in the overworld and its own worlds) drew vanilla rain/snow with one draw
 * call per column (up to 441 a frame) wherever a world's "weather" is not false. PlanetWeatherRenderer draws the same
 * thing by the same rule in one batch per texture (planet storms from weather_data come from the AFTER_WEATHER stage).
 * The predicate stored the frame's ticks and partial tick in these two statics just before calling execute. Its only
 * effects are reads and its renderWeather calls, and it returns true for any non-null entity (tools/compat_javap_proofs.py checks with javap).
 */
@Mixin(targets = "net.lointain.cosmos.procedures.DisableWeatherProcedure", remap = false)
public abstract class CosmicWeatherRenderMixin {
    @Shadow(remap = false)
    private static float partialTick;
    @Shadow(remap = false)
    private static int ticks;

    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$draw(Event event, LevelAccessor world, Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (PlanetWeatherRenderer.render(world, entity, partialTick, ticks)) {
            cir.setReturnValue(true);
        }
    }
}
