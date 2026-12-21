package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.GravityBubbles;
import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * T3/T4: the gravity normalizer coverage registry (GravityBubbles). Ad Astra's per-position store cannot tell a
 * normalizer's entry at the dimension's own value from no entry, so every GravityApiImpl.setGravity is recorded and
 * every removeGravity (which calls setGravity with the level's value, flagged here) removes. In this pack only
 * GravityNormalizerBlockEntity calls them (tools/compat_javap_proofs.py counts the call sites in Ad Astra; census in NOTES_1.4.0.md).
 */
@Mixin(targets = "earth.terrarium.adastra.common.systems.GravityApiImpl", remap = false)
public abstract class AdAstraGravityCoverageMixin {
    @Inject(method = "setGravity(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;F)V", at = @At("TAIL"), remap = false)
    private void bsp_compat$coverOne(Level level, BlockPos pos, float gravity, CallbackInfo ci) {
        GravityBubbles.cover(level, pos, gravity);
    }

    @Inject(method = "setGravity(Lnet/minecraft/world/level/Level;Ljava/util/Collection;F)V", at = @At("TAIL"), remap = false)
    private void bsp_compat$coverMany(Level level, Collection<BlockPos> positions, float gravity, CallbackInfo ci) {
        GravityBubbles.cover(level, positions, gravity);
    }

    @Inject(method = "removeGravity(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V", at = @At("HEAD"), remap = false)
    private void bsp_compat$removeStart(Level level, BlockPos pos, CallbackInfo ci) {
        GravityBubbles.removing(true);
    }

    @Inject(method = "removeGravity(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V", at = @At("RETURN"), remap = false)
    private void bsp_compat$removeEnd(Level level, BlockPos pos, CallbackInfo ci) {
        GravityBubbles.removing(false);
    }

    @Inject(method = "removeGravity(Lnet/minecraft/world/level/Level;Ljava/util/Collection;)V", at = @At("HEAD"), remap = false)
    private void bsp_compat$removeStart(Level level, Collection<BlockPos> positions, CallbackInfo ci) {
        GravityBubbles.removing(true);
    }

    @Inject(method = "removeGravity(Lnet/minecraft/world/level/Level;Ljava/util/Collection;)V", at = @At("RETURN"), remap = false)
    private void bsp_compat$removeEnd(Level level, Collection<BlockPos> positions, CallbackInfo ci) {
        GravityBubbles.removing(false);
    }
}
