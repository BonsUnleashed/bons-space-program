package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.frontier.rover.Wheels;
import edn.stratodonut.trackwork.TrackworkUtil;
import edn.stratodonut.trackwork.tracks.blocks.SuspensionTrackBlockEntity;
import edn.stratodonut.trackwork.tracks.data.PhysTrackData;
import edn.stratodonut.trackwork.tracks.forces.PhysicsTrackController;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** 2.19.0 (DS7): the same as {@link TrackworkWheelMixin} for the road wheels of Trackwork's tracks. */
@Mixin(value = SuspensionTrackBlockEntity.class, remap = false)
public abstract class TrackworkTrackMixin {
    @ModifyArg(method = "tick", index = 1, remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Ledn/stratodonut/trackwork/tracks/forces/PhysicsTrackController;updateTrackBlock(Lnet/minecraft/core/BlockPos;Ledn/stratodonut/trackwork/tracks/data/PhysTrackData$PhysTrackUpdateData;)D"))
    private PhysTrackData.PhysTrackUpdateData bsp_ships$drive(BlockPos pos, PhysTrackData.PhysTrackUpdateData data) {
        SuspensionTrackBlockEntity self = (SuspensionTrackBlockEntity) (Object) this;
        if (!(self.m_58904_() instanceof ServerLevel level)) {
            return data;
        }
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) {
            return data;
        }
        boolean ground = !TrackworkUtil.ClipResult.MISS.equals(PhysicsTrackController.getOrCreate(ship).getSuspensionData(pos));
        Wheels.Turn t = Wheels.report(ship.getId(), level.m_46467_(), pos, data.wheelAxis() == Direction.Axis.X, true, data.wheelRadius(), ground,
                data.trackRPM());
        return t == null ? data : new PhysTrackData.PhysTrackUpdateData(data.wheelAxis(), data.horizontalOffset(), data.effectiveSuspensionTravel(),
                data.wheelRadius(), data.inWater(), t.rpm());
    }
}