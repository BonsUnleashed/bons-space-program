package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.frontier.client.Rolling;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import edn.stratodonut.trackwork.tracks.blocks.PhysEntityTrackBlockEntity;
import edn.stratodonut.trackwork.tracks.blocks.SuspensionTrackBlockEntity;
import edn.stratodonut.trackwork.tracks.blocks.TrackBaseBlockEntity;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 2.19.0 (DS7): the tracks of a ship its helm drives run, sound and throw up dust as fast as the ship rolls. */
@Mixin(value = {SuspensionTrackBlockEntity.class, PhysEntityTrackBlockEntity.class}, remap = false)
public abstract class TrackworkTrackLookMixin {
    @ModifyReturnValue(method = "getSpeed", at = @At("RETURN"), remap = false)
    private float bsp_ships$rolls(float speed) {
        TrackBaseBlockEntity self = (TrackBaseBlockEntity) (Object) this;
        if (self.m_58904_() == null || !self.m_58904_().f_46443_ || !self.m_58900_().m_61138_(RotatedPillarKineticBlock.AXIS)) {
            return speed;
        }
        return Rolling.speed(self.m_58904_(), self.m_58899_(), self.m_58900_().m_61143_(RotatedPillarKineticBlock.AXIS) == Direction.Axis.X,
                self.getWheelRadius(), speed);
    }
}