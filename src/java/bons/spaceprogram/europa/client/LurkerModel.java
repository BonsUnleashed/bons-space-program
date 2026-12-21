package bons.spaceprogram.europa.client;

import bons.spaceprogram.europa.EuropaLife;
import bons.spaceprogram.europa.HollowLurker;
import net.minecraft.util.Mth;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * The Lurker's eight body segments follow the head's path: segment i takes the body yaw/pitch of 3*i ticks ago,
 * expressed as a bend relative to segment i-1 (clamped to 25 / 20 degrees per joint) and added on top of the swim
 * animation (every Lurker animation keys every seg_i bone, so the base is re-set each frame).
 */
public class LurkerModel extends bons.spaceprogram.species7.client.FarGeoModel<HollowLurker> {   // 2.6.18: LODs + patterns
    private static final int LAG = 3;
    private static final float DEG = (float) Math.PI / 180.0F;

    public LurkerModel() {
        super(EuropaLife.id("hollow_lurker"), 48, 64);
    }

    @Override
    public void setCustomAnimations(HollowLurker lurker, long instanceId, AnimationState<HollowLurker> state) {
        super.setCustomAnimations(lurker, instanceId, state);
        for (int i = 1; i <= 8; i++) {
            float yaw = Mth.m_14036_(Mth.m_14177_(lurker.trailYaw((i - 1) * LAG) - lurker.trailYaw(i * LAG)), -25.0F, 25.0F) * DEG;
            float pitch = Mth.m_14036_(Mth.m_14177_(lurker.trailPitch((i - 1) * LAG) - lurker.trailPitch(i * LAG)), -20.0F, 20.0F) * DEG;
            this.getBone("seg_" + i).ifPresent(bone -> {
                bone.setRotY(bone.getRotY() + yaw);
                bone.setRotX(bone.getRotX() + pitch);
            });
        }
    }
}
