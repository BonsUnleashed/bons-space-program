package bons.spaceprogram.planets.mixin;

import bons.spaceprogram.planets.RoundConfig;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Cosmic Horizons' CollisionDetectorProcedure (players and rockets flying into a planet) tests a rotated cube:
 * toPlayer = position - centre, then for each rotated axis |axis * dot(toPlayer, axis)|^2 <= (scale / 2)^2. Its three
 * lengthSqr() calls are the only ones in the method and feed only that test, so answering each with |toPlayer|^2
 * turns it into the sphere test |toPlayer| <= scale / 2. The pre-check above it (distance <= 0.72 scale) already
 * covers that radius. Runs on the server and the client player threads, hence the thread-local.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.CollisionDetectorProcedure", remap = false)
public abstract class CollisionSphereMixin {
    @Unique
    private static final ThreadLocal<Vec3> bsp_planets$toPlayer = new ThreadLocal<>();

    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/Vec3;m_82546_(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"), remap = false)
    private static Vec3 bsp_planets$offset(Vec3 position, Vec3 centre) {
        Vec3 offset = position.m_82546_(centre);
        bsp_planets$toPlayer.set(offset);
        return offset;
    }

    @Redirect(method = "execute", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;m_82556_()D"), remap = false)
    private static double bsp_planets$sphere(Vec3 projected) {
        Vec3 offset = bsp_planets$toPlayer.get();
        return offset != null && RoundConfig.sphereCollision() ? offset.m_82556_() : projected.m_82556_();
    }
}
