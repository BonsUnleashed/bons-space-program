package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.helm.OutsideEngines;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.valkyrienskies.clockwork.content.physicalities.gas_thruster.GasThrusterBlockEntity;
import org.valkyrienskies.core.api.ships.PhysShip;

/**
 * 2.17.0 (EN8): the helm flies Clockwork's gas thrusters: it sees the thrust of this physics step and lets through its share.
 * The gas goes on flowing as the pipes deliver it: what a thruster gives depends on the pressure that is left in it.
 */
@Mixin(value = GasThrusterBlockEntity.class, remap = false)
public abstract class ClockworkGasThrusterMixin {
    @ModifyExpressionValue(method = "physTick(Lorg/valkyrienskies/core/api/ships/PhysShip;Lorg/valkyrienskies/core/api/world/PhysLevel;)V",
            at = @At(value = "FIELD", target = "Lorg/valkyrienskies/clockwork/content/physicalities/gas_thruster/GasThrusterBlockEntity;thrust:D"),
            remap = false)
    private double bsp_ships$gas(double thrust, @Local(argsOnly = true) PhysShip ship) {
        BlockEntity self = (BlockEntity) (Object) this;
        BlockState state = self.m_58900_();
        if (ship == null || thrust == 0.0 || !state.m_61138_(BlockStateProperties.f_61372_)) {
            return thrust;
        }
        Direction d = state.m_61143_(BlockStateProperties.f_61372_);
        org.joml.Quaterniondc rot = ship.getTransform().getShipToWorldRotation();
        Vector3d force = rot.transform(new Vector3d(d.m_122429_(), d.m_122430_(), d.m_122431_()).mul(thrust));
        return thrust * OutsideEngines.share(ship.getId(), self.m_58899_().m_121878_(), rot, force, null, false);
    }
}
