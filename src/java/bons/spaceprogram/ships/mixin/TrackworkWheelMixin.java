package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.frontier.rover.Wheels;
import edn.stratodonut.trackwork.TrackworkUtil;
import edn.stratodonut.trackwork.tracks.blocks.WheelBlockEntity;
import edn.stratodonut.trackwork.tracks.data.SimpleWheelData;
import edn.stratodonut.trackwork.tracks.forces.SimpleWheelController;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.19.0 (DS7): the helm drives Trackwork's wheels. Where a wheel hands its speed and steering to the physics, once a tick, it
 * reports to {@link Wheels} and takes the helm's order instead, when there is one.
 */
@Mixin(value = WheelBlockEntity.class, remap = false)
public abstract class TrackworkWheelMixin {
    @ModifyArg(method = "tick", index = 1, remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Ledn/stratodonut/trackwork/tracks/forces/SimpleWheelController;updateTrackBlock(Lnet/minecraft/core/BlockPos;Ledn/stratodonut/trackwork/tracks/data/SimpleWheelData$SimpleWheelUpdateData;)D"))
    private SimpleWheelData.SimpleWheelUpdateData bsp_ships$drive(BlockPos pos, SimpleWheelData.SimpleWheelUpdateData data) {
        WheelBlockEntity self = (WheelBlockEntity) (Object) this;
        if (!(self.m_58904_() instanceof ServerLevel level)) {
            return data;
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) {
            return data;
        }
        boolean ground = !TrackworkUtil.ClipResult.MISS.equals(SimpleWheelController.getOrCreate(ship).getSuspensionData(pos));
        Wheels.Turn t = Wheels.report(ship.getId(), level.m_46467_(), pos, data.wheelAxis() == Direction.Axis.X, false, data.wheelRadius(), ground,
                data.isFreespin() ? 0.0F : data.trackRPM());
        if (t == null) {
            return data;
        }
        self.setSteeringValue(t.steering());   // so that everybody sees where it points
        return new SimpleWheelData.SimpleWheelUpdateData(t.steering(), t.rpm(), data.wheelAxis(), data.axialOffset(), data.horizontalOffset(),
                data.susScaled(), data.wheelRadius(), false);
    }
}