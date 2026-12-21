package bons.spaceprogram.europa.client;

import bons.spaceprogram.europa.HollowLurker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib's auto glow layer (texture_glowmask.png pixels drawn full-bright) with a brightness pulse:
 * min + (1 - min) * (0.5 + 0.5 sin(2 pi t / period)). World-clock pulses are shared by every entity of the type;
 * otherwise each entity has its own phase. A Hollow Lurker's lure burns at full brightness during wind-up and lunge.
 */
public class PulsingGlowLayer<T extends Mob & GeoEntity> extends AutoGlowingGeoLayer<T> {
    private final float period;
    private final boolean worldClock;
    private final float min;

    public PulsingGlowLayer(GeoRenderer<T> renderer, float period, boolean worldClock, float min) {
        super(renderer);
        this.period = period;
        this.worldClock = worldClock;
        this.min = min;
    }

    @Override
    public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, RenderType renderType, MultiBufferSource bufferSource,
                       VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
        float t = this.worldClock
                ? (float) (animatable.m_9236_().m_46467_() % 24000L) + partialTick           // level().getGameTime()
                : animatable.f_19797_ + partialTick + animatable.m_19879_() * 7.31F;          // tickCount, getId()
        float f = this.min + (1.0F - this.min) * (0.5F + 0.5F * Mth.m_14031_(t * ((float) Math.PI * 2.0F) / this.period));
        if (animatable instanceof HollowLurker lurker && (lurker.state() == HollowLurker.WINDUP || lurker.state() == HollowLurker.LUNGE)) {
            f = 1.0F;
        }
        RenderType glow = this.getRenderType(animatable);
        this.getRenderer().reRender(bakedModel, poseStack, bufferSource, animatable, glow, bufferSource.m_6299_(glow), partialTick,
                15728640, OverlayTexture.f_118083_, f, f, f, 1.0F);
    }
}
