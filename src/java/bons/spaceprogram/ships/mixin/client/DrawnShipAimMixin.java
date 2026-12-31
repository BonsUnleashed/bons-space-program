package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.ships.helm.client.DrawnShips;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.Level;
import org.joml.primitives.AABBdc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.world.RaycastUtilsKt;

/** 2.21.0: the crosshair finds a ship where the picture shows it, also the last blocks of a fast one (see DrawnShips). */
@Mixin(value = RaycastUtilsKt.class, remap = false)
public abstract class DrawnShipAimMixin {
    @WrapOperation(method = "clipIncludeShips(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ClipContext;ZLjava/lang/Long;Z)Lnet/minecraft/world/phys/BlockHitResult;",
            require = 0, remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/valkyrienskies/mod/common/VSGameUtilsKt;getShipsIntersecting(Lnet/minecraft/world/level/Level;Lorg/joml/primitives/AABBdc;)Ljava/lang/Iterable;"))
    private static Iterable<Ship> bsp_ships$drawnShips(Level level, AABBdc line, Operation<Iterable<Ship>> original) {
        return DrawnShips.along(level, line, original.call(level, line));
    }

    @WrapOperation(method = "clipIncludeShips(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ClipContext;ZLjava/lang/Long;Z)Lnet/minecraft/world/phys/BlockHitResult;",
            require = 0, remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/valkyrienskies/core/api/ships/Ship;getWorldAABB()Lorg/joml/primitives/AABBdc;"))
    private static AABBdc bsp_ships$drawnBox(Ship ship, Operation<AABBdc> original) {
        return DrawnShips.box(ship, original.call(ship));
    }
}
