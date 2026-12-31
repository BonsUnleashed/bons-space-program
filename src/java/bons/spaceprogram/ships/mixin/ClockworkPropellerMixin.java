package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.helm.OutsideEngines;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import kotlin.Pair;
import net.minecraft.core.BlockPos;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.valkyrienskies.clockwork.content.contraptions.propeller.data.PropData;
import org.valkyrienskies.clockwork.content.forces.PropellerController;
import org.valkyrienskies.core.api.ships.PhysShip;

/**
 * 2.17.0 (EN8): the helm flies Clockwork's propellers. Where a propeller's push for this physics step has been worked out
 * (both ways it has: brass at the ship's centre of mass, blades at the bearing), the helm sees it and lets through its share.
 */
@Mixin(value = PropellerController.class, remap = false)
public abstract class ClockworkPropellerMixin {
    @ModifyReturnValue(method = "computeForce", at = @At("RETURN"), remap = false)
    private Pair<Vector3dc, Vector3dc> bsp_ships$brass(Pair<Vector3dc, Vector3dc> push, @Local(argsOnly = true) PhysShip ship,
                                                       @Local(argsOnly = true) PropData prop) {
        return bsp_ships$let(push, ship, prop, true);
    }

    @ModifyReturnValue(method = "computeBladeForce", at = @At("RETURN"), remap = false)
    private Pair<Vector3dc, Vector3dc> bsp_ships$blades(Pair<Vector3dc, Vector3dc> push, @Local(argsOnly = true) PhysShip ship,
                                                        @Local(argsOnly = true) PropData prop) {
        return bsp_ships$let(push, ship, prop, false);
    }

    @org.spongepowered.asm.mixin.Unique
    private static Pair<Vector3dc, Vector3dc> bsp_ships$let(Pair<Vector3dc, Vector3dc> push, PhysShip ship, PropData prop, boolean atCentre) {
        Vector3ic at = prop.getPosition();
        if (push == null || at == null || push.getFirst() == null || push.getSecond() == null) {
            return push;
        }
        double k = OutsideEngines.share(ship.getId(), BlockPos.m_121882_(at.x(), at.y(), at.z()), ship.getTransform().getShipToWorldRotation(),
                push.getFirst(), push.getSecond(), atCentre);
        return k >= 1.0 ? push : new Pair<>(push.getFirst().mul(k, new Vector3d()), push.getSecond().mul(k, new Vector3d()));
    }
}
