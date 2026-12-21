package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.lifesupport.LifeConfig;
import bons.spaceprogram.lifesupport.ShipSpace;
import earth.terrarium.adastra.common.handlers.PlanetHandler;
import earth.terrarium.adastra.common.tags.ModEntityTypeTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An oxygen distributor on a Valkyrien Skies ship fills the ship's interior in ship coordinates (its shipyard), while
 * the people on board stand at world coordinates. When Ad Astra checks an entity (ShipSpace.ENTITY) at a position with
 * no air (or no livable temperature), also look at the positions it maps to inside the ships around it. Only the
 * answer for unsafe positions changes, and only where a ship is (VS's own lookup of nearby ships). Block questions are
 * left alone: Ad Astra's block ticks ask thousands of times a tick in airless worlds.
 */
@Mixin(targets = "earth.terrarium.adastra.common.handlers.PlanetHandler", remap = false)
public abstract class ShipBubbleMixin {
    @Unique
    private static final ThreadLocal<Boolean> bsp_life$inShip = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Inject(method = "hasOxygen(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Z", at = @At("RETURN"),
            cancellable = true, remap = false)
    private static void bsp_life$shipAir(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || !ShipSpace.ENTITY.get() || !LifeConfig.shipBubbles() || bsp_life$inShip.get()) {
            return;
        }
        bsp_life$inShip.set(Boolean.TRUE);
        try {
            for (BlockPos p : ShipSpace.shipPositions(level, pos)) {
                if (PlanetHandler.hasOxygen(level, p)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        } finally {
            bsp_life$inShip.set(Boolean.FALSE);
        }
    }

    @Inject(method = "getTemperature(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)S", at = @At("RETURN"),
            cancellable = true, remap = false)
    private static void bsp_life$shipWarmth(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Short> cir) {
        short t = cir.getReturnValueS();
        if ((t >= -50 && t <= 70) || !ShipSpace.ENTITY.get() || !LifeConfig.shipBubbles() || bsp_life$inShip.get()) {
            return;
        }
        // 2.6.12 (space sweep 6 L3-06): inside Ad Astra's freeze / burn tick, an entity whose type survives this extreme is
        // spared right after the question whatever the answer, so no ship is looked at for it (every cold-proof creature in a
        // cold world paid two full ship lookups a tick, 14 scans of every ship a second)
        if (ShipSpace.TICK.get() && ShipSpace.SUBJECT.get() instanceof LivingEntity living && living.m_6095_().m_204039_(
                t < -50 ? ModEntityTypeTags.CAN_SURVIVE_EXTREME_COLD : ModEntityTypeTags.CAN_SURVIVE_EXTREME_HEAT)) {
            return;
        }
        bsp_life$inShip.set(Boolean.TRUE);
        try {
            for (BlockPos p : ShipSpace.shipPositions(level, pos)) {
                short s = PlanetHandler.getTemperature(level, p);
                if (s >= -50 && s <= 70) {
                    cir.setReturnValue(s);
                    return;
                }
            }
        } finally {
            bsp_life$inShip.set(Boolean.FALSE);
        }
    }
}
