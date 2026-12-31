package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.frontier.client.Rolling;
import edn.stratodonut.trackwork.tracks.blocks.WheelBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.19.0 (DS7): a wheel that a helm drives is seen turning as fast as the ship rolls, as Trackwork shows a wheel without a shaft,
 * and not as fast as the shaft beside it turns.
 */
@Mixin(value = WheelBlockEntity.class, remap = false)
public abstract class TrackworkWheelLookMixin {
    @Shadow
    public boolean isFreespin;
    @Shadow
    private float prevFreeWheelAngle;

    @Shadow
    public abstract float getWheelSpeed();

    @Inject(method = "tick", at = @At("TAIL"), remap = false)
    private void bsp_ships$rolls(CallbackInfo ci) {
        WheelBlockEntity self = (WheelBlockEntity) (Object) this;
        if (!isFreespin && self.m_58904_() != null && self.m_58904_().f_46443_ && Rolling.drives(self.m_58904_(), self.m_58899_())) {
            isFreespin = true;
            prevFreeWheelAngle += getWheelSpeed() * 3.0F / 10.0F;
        }
    }
}