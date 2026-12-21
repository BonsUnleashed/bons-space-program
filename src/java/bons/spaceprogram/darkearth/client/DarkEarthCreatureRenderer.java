package bons.spaceprogram.darkearth.client;

import bons.spaceprogram.darkearth.DarkEarthAnimal;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * One renderer for the three kit species: the model's authored scale (the Grovewalker is authored at one third and
 * drawn at 3x), young ones at half size (GeckoLib never scales a baby; the hitbox already is), the glow of each coat's
 * _glowmask pixels (fronds, stripes, pods, eyes), and no vanilla death roll (the death clip lies the body down).
 */
public class DarkEarthCreatureRenderer<T extends DarkEarthAnimal> extends GeoEntityRenderer<T> {
    private final float modelScale;

    public DarkEarthCreatureRenderer(EntityRendererProvider.Context context, DarkEarthCreatureModel<T> model, float scale, float shadow) {
        super(context, model);
        this.modelScale = scale;
        this.f_114477_ = shadow;                                // shadowRadius (halved for babies by vanilla)
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void m_7392_(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {   // render
        this.withScale(this.modelScale * (entity.m_6162_() ? 0.5F : 1.0F));
        super.m_7392_(entity, yaw, partialTick, pose, buffers, light);
    }

    @Override
    protected float getDeathMaxRotation(T entity) {
        return 0.0F;
    }
}
