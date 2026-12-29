package bons.spaceprogram.lifesupport.mixin;

import bons.spaceprogram.lifesupport.CosmicSpace;
import bons.spaceprogram.lifesupport.LifeConfig;
import bons.spaceprogram.ships.helm.HelmSeat;
import earth.terrarium.adastra.common.items.armor.SpaceSuitItem;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cosmic Horizons gives its zero-gravity suit thrust only to a full set of its own suits. Any full Ad Astra space suit
 * set (its space, netherite and jet suits, and the Cosmic Horizons suits this mod adds to that tag) works the same way
 * in Cosmic Horizons' space worlds, so one suit can carry oxygen and fly.
 *
 * Starlance replaces the same check at HEAD and always returns (its own list of Cosmic Horizons suit classes), so a hook
 * at RETURN never runs. This one sits at HEAD too, with a lower priority value than Starlance's default 1000: Mixin
 * applies lower values first and later HEAD callbacks land after earlier ones, so this answer comes first. It only ever
 * answers "yes"; every other case falls through to Starlance (or Cosmic Horizons). Plugin checks the order at load.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.SpacesuitwornLogicProcedure", remap = false, priority = 500)
public abstract class CosmicSuitThrustMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"),
            cancellable = true, remap = false)
    private static void bsp_life$adAstraSuits(LevelAccessor world, Entity entity, CallbackInfoReturnable<Boolean> cir) {
        // cheapest test first: this runs on the client every frame for the camera entity
        if (!(entity instanceof LivingEntity living) || !SpaceSuitItem.hasFullSet(living) || !LifeConfig.adSuitsFly()) {
            return;
        }
        Entity vehicle = entity.m_20202_();
        if (vehicle != null && (vehicle.getClass().getName().equals("net.lointain.cosmos.entity.RocketSeatEntity") || vehicle instanceof HelmSeat)) {
            return;
        }
        if (CosmicSpace.isSpace(world, entity)) {
            cir.setReturnValue(true);
        }
    }
}
