package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.CosmicHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmic Horizons' CollisionDetectorProcedure sends a player or rocket that flies into a planet down to its world. A
 * rider whose vehicle sits in a ship's shipyard has shipyard coordinates (millions of blocks out) that mean nothing in
 * space: skipped; the ship carries it.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.CollisionDetectorProcedure", remap = false)
public abstract class CosmicCollisionMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_ships$shipyard(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (CosmicHooks.riderInShipyard(world, entity)) {
            ci.cancel();
        }
    }
}
