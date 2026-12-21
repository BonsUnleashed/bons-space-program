package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.compat.FlyerGuard;
import bons.spaceprogram.compat.GravityBubbles;
import bons.spaceprogram.compat.GravityGate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmic Horizons' per-tick living-entity gravity (LivingEntityProcedure), one hook for three fixes, in this order. The
 * public execute(LevelAccessor, Entity) and the event handler both call this private one, so one hook covers both.
 * 1.3.0 gate first: outside Cosmic Horizons' gravity dimensions the procedure does nothing, so skip it there (GravityGate).
 * 1.4.0 T3/T4: inside an Ad Astra gravity normalizer bubble (or with Giselle's gravity gear) it steps aside, so the
 * normalizer's setting is absolute (GravityBubbles; clears the NoGravity it set in zero gravity, flyers excepted).
 * G1 (1.2.0): it leaves flying mobs alone (see FlyerGuard).
 */
@Mixin(targets = "net.lointain.cosmos.procedures.LivingEntityProcedure", remap = false)
public abstract class CosmicFlyerGravityMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$spareFlyers(Event event, LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (CompatConfig.gateCosmicGravityHooks() && !GravityGate.applies(world, entity)) {
            ci.cancel();
            return;
        }
        if (GravityBubbles.stepAside(world, entity)) {
            ci.cancel();
            return;
        }
        if (FlyerGuard.spare(entity)) {
            ci.cancel();
        }
    }
}
