package bons.spaceprogram.extras.mixin;

import bons.spaceprogram.extras.TemplateExtras;
import bons.spaceprogram.wonders.WonderGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Entities a structure template hands to the world during generation (WorldGenRegion.addFreshEntity): while one of our
 * template extras is active, its placed-entity rules may keep the entity from despawning or swap its type.
 */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionMixin {
    /** 2.11.0: the wonders in the chunks round this region's centre; found at the region's first block. */
    @Unique
    private WonderGuard bsp_extras$guard;

    // 2.6.12 (space sweep 6 L3-07): require 0 (was 1): a missing target is the extras Plugin's warning, not a stop at load
    @Inject(method = "m_7967_(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void bsp_extras$templateEntity(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        WorldGenRegion self = (WorldGenRegion) (Object) this;
        Entity replacement = TemplateExtras.onTemplateEntity(entity, self);
        if (replacement != entity) {
            cir.setReturnValue(self.m_7967_(replacement));   // re-enters once; the replacement matches no rule
        }
    }

    /** 2.11.0: a neighbour's feature (lava pool, crystal spire) does not write into a finished wonder. */
    @Inject(method = "m_6933_(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"),
            cancellable = true, require = 0)
    private void bsp_extras$wonderStays(BlockPos pos, BlockState state, int flags, int depth, CallbackInfoReturnable<Boolean> cir) {
        WonderGuard guard = bsp_extras$guard;
        if (guard == null) {
            bsp_extras$guard = guard = WonderGuard.of((WorldGenRegion) (Object) this);
        }
        if (!guard.idle() && guard.holds(pos)) {
            cir.setReturnValue(false);
        }
    }
}
