package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.compat.SulfurDrain;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Ad Astra's sulfur creeper drains suit oxygen by the real distance to the blast (see SulfurDrain). Its explodeCreeper
 * computes {@code (7 - player.getPosition(0).distanceTo(player.getPosition(0))) * 125}: the two getPosition calls tell
 * which player is being drained, and the distance call returns the effective distance instead of 0.
 */
@Mixin(targets = "earth.terrarium.adastra.common.entities.mob.SulfurCreeper", remap = false)
public abstract class AdAstraSulfurDrainMixin {
    @Unique
    private Player bsp_compat$drained;

    @Redirect(method = "explodeCreeper()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;m_20318_(F)Lnet/minecraft/world/phys/Vec3;"), remap = false)
    private Vec3 bsp_compat$target(Player player, float partialTick) {
        this.bsp_compat$drained = player;
        return player.m_20318_(partialTick);
    }

    @Redirect(method = "explodeCreeper()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/Vec3;m_82554_(Lnet/minecraft/world/phys/Vec3;)D"), remap = false)
    private double bsp_compat$drain(Vec3 from, Vec3 to) {
        Player player = this.bsp_compat$drained;
        this.bsp_compat$drained = null;
        if (player == null || !CompatConfig.sulfurDrainByDistance()) {
            return from.m_82554_(to);
        }
        return SulfurDrain.effectiveDistance((Creeper) (Object) this, player);
    }
}
