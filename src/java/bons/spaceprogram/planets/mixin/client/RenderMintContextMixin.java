package bons.spaceprogram.planets.mixin.client;

import bons.spaceprogram.planets.client.PlanetContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells SphereBatch which planet Cosmic Horizons' space renderer is on: its per-planet loop stores the locals objPos,
 * objRot and objScale (names from the class's local variable table) before building that planet's layers. The level
 * of detail and the true lighting need them; without them a batch is still made round with fixed detail.
 *
 * <p>This mixin starts each render pass. The three stores are hooked by the planets mixin plugin (Plugin.mintLocals)
 * when this mixin is applied: until 2.6.10 three {@code @ModifyVariable(at = @At("STORE"), name = ...)} handlers
 * stood here, and Mixin 0.8.5 rebuilds a method's whole local variable frame for every candidate store of such a
 * handler. The method has 6,934 instructions and 565 object stores, so loading this one class took 9 to 19 seconds
 * of every client start. The plugin places the same calls after the same stores in one pass over the method.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.RenderMINTProcedure", remap = false)
public abstract class RenderMintContextMixin {
    private static final String EXECUTE =
            "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;DD)V";

    @Inject(method = EXECUTE, at = @At("HEAD"), remap = false)
    private static void bsp_planets$pass(Event event, LevelAccessor world, Entity entity, double partialTick, double ticks, CallbackInfo ci) {
        PlanetContext.reset(world, entity);
    }
}
