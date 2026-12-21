package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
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
 * 1.3.0: Cosmic Horizons' gravity procedures for non-living entities skip their work outside its gravity dimensions
 * (see GravityGate; LivingEntityProcedure is gated in CosmicFlyerGravityMixin together with G1). Each target's public
 * execute(LevelAccessor, Entity) and its event handler both call this private one, so one hook per class covers both.
 * 1.4.0 T3/T4: inside an Ad Astra gravity normalizer bubble they step aside too (items, minecarts, TNT, boats, arrows
 * and thrown things fall at the normalizer's setting through Ad Astra's own hooks; GravityBubbles).
 */
@Mixin(targets = {"net.lointain.cosmos.procedures.TNTITEMMINECARTProcedure", "net.lointain.cosmos.procedures.AbstractArrowProcedure",
        "net.lointain.cosmos.procedures.BoatProcedure", "net.lointain.cosmos.procedures.ThrowableProjectileProcedure",
        "net.lointain.cosmos.procedures.FishingHookProcedure", "net.lointain.cosmos.procedures.ThrownPotionProcedure",
        "net.lointain.cosmos.procedures.ThrownExperienceBottleProcedure"}, remap = false)
public abstract class CosmicGravityGateMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$gate(Event event, LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (CompatConfig.gateCosmicGravityHooks() && !GravityGate.applies(world, entity)) {
            ci.cancel();
            return;
        }
        if (GravityBubbles.stepAside(world, entity)) {
            ci.cancel();
        }
    }
}
