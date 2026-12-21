package bons.spaceprogram.europa.client;

import bons.spaceprogram.europa.Tidewing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * One renderer for the five species: model scale, shadow, optional pitch (swimmers nose up/down with their xRot),
 * optional bank (Tidewing roll), fish-style side flop out of water, optional translucency (Rime Drifter bell) and a
 * pulsing glow layer over the _glowmask pixels.
 */
public class EuropaRenderer<T extends Mob & GeoEntity> extends GeoEntityRenderer<T> {
    private final float modelScale;
    private boolean flop;
    private boolean pitch;
    private boolean bank;
    private boolean translucent;

    public EuropaRenderer(EntityRendererProvider.Context context, GeoModel<T> model, float scale, float shadow) {
        super(context, model);
        this.modelScale = scale;
        this.f_114477_ = shadow;                                // shadowRadius
        this.withScale(scale);
    }

    public EuropaRenderer<T> flopOnLand() {
        this.flop = true;
        return this;
    }

    public EuropaRenderer<T> pitched() {
        this.pitch = true;
        return this;
    }

    public EuropaRenderer<T> banked() {
        this.bank = true;
        return this;
    }

    public EuropaRenderer<T> translucent() {
        this.translucent = true;
        return this;
    }

    public EuropaRenderer<T> glow(float periodTicks, boolean worldClock, float minBrightness) {
        this.addRenderLayer(new PulsingGlowLayer<>(this, periodTicks, worldClock, minBrightness));
        return this;
    }

    @Override
    protected void applyRotations(T entity, PoseStack pose, float ageInTicks, float rotationYaw, float partialTick) {
        super.applyRotations(entity, pose, ageInTicks, rotationYaw, partialTick);
        if (entity.f_20919_ > 0) {                              // deathTime: keep GeckoLib's death roll
            return;
        }
        if (this.flop && !entity.m_20069_()) {                  // vanilla fish renderers: lie on the side
            pose.m_252880_(0.1F / this.modelScale, 0.1F / this.modelScale, -0.1F / this.modelScale);
            pose.m_252781_(Axis.f_252403_.m_252977_(90.0F));   // ZP.rotationDegrees
            return;
        }
        if (this.pitch || this.bank) {
            float h = entity.m_20206_() * 0.5F / this.modelScale;
            pose.m_252880_(0.0F, h, 0.0F);
            if (this.pitch) {
                pose.m_252781_(Axis.f_252529_.m_252977_(-Mth.m_14179_(partialTick, entity.f_19860_, entity.m_146909_())));   // XP, -pitch
            }
            if (this.bank && entity instanceof Tidewing wing) {
                pose.m_252781_(Axis.f_252403_.m_252977_(-Mth.m_14179_(partialTick, wing.rollO, wing.roll)));
            }
            pose.m_252880_(0.0F, -h, 0.0F);
        }
    }

    @Override
    public RenderType getRenderType(T animatable, ResourceLocation texture, MultiBufferSource bufferSource, float partialTick) {
        return this.translucent ? RenderType.m_110473_(texture) : super.getRenderType(animatable, texture, bufferSource, partialTick);
    }
}
