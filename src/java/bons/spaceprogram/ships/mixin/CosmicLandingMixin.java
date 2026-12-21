package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.CosmicLandingHold;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.6.8 (T1): a player's Cosmic Horizons landing waits until the landing spot is loaded (CosmicLandingHold). Both hooks
 * read the planet object Cosmic Horizons lands on, its local Target_object (slot 9); Plugin checks that bytecode before
 * applying this, and leaves it off (a WARN) for any other Cosmic Horizons. 2.6.9: the landing height over high ground
 * (Plugin also checks for the one 550 after the landing step).
 */
@Mixin(targets = "net.lointain.cosmos.procedures.CollisionDetectorProcedure", remap = false)
public abstract class CosmicLandingMixin {
    private static final String EXECUTE = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V";

    /** The landing menu is about to open: the planet's origin and landing pads start loading. */
    @Inject(method = EXECUTE, at = @At(value = "INVOKE", target = "Lnet/minecraftforge/network/NetworkHooks;openScreen("
            + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/MenuProvider;Lnet/minecraft/core/BlockPos;)V"), remap = false)
    private static void bsp_ships$menuOpening(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci,
                                              @Local(index = 9) CompoundTag target) {
        CosmicLandingHold.menuOpening(world, entity, target);
    }

    /** The landing step (Cosmic Horizons' "new $2", before it reads the picked spot): skipped while the spot loads. */
    @Inject(method = EXECUTE, at = @At(value = "NEW", target = "net/lointain/cosmos/procedures/CollisionDetectorProcedure$2"),
            cancellable = true, remap = false)
    private static void bsp_ships$holdLanding(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci,
                                              @Local(index = 9) CompoundTag target) {
        if (CosmicLandingHold.hold(world, entity, target)) {
            ci.cancel();
        }
    }

    /** Every return of the step: a player landed by it keeps the place Cosmic Horizons put them (see stepDone). */
    @Inject(method = EXECUTE, at = @At("RETURN"), remap = false)
    private static void bsp_ships$stepDone(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        CosmicLandingHold.stepDone(entity);
    }

    /** 2.6.9: Cosmic Horizons' landing height (its one 550, before it adds -8..8), raised over high ground. */
    @ModifyConstant(method = EXECUTE, constant = @Constant(intValue = 550), remap = false)
    private static int bsp_ships$landingHeight(int original) {
        return CosmicLandingHold.landingHeight(original);
    }
}
