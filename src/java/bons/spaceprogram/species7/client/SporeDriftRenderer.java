package bons.spaceprogram.species7.client;

import bons.spaceprogram.species7.SporeDrift;
import bons.spaceprogram.species7.Species7;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Spore drifts: the Martian swarm model (geo/entity/spore_drift + its distance models, its animation file) worn
 * with spore textures of their own (textures/entity/spore_drift.png, _v1.._v4, each with its glowmask), drawn
 * translucent and at half size like the Spindrift (authored at 2x).
 */
public class SporeDriftRenderer extends GeoEntityRenderer<SporeDrift> {
    public SporeDriftRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.f_114477_ = 0F;
        this.withScale(0.5F);
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(SporeDrift animatable, ResourceLocation texture, MultiBufferSource buffers, float partialTick) {
        return RenderType.m_110473_(texture);
    }

    static final class Model extends GeoModel<SporeDrift> {
        private static final ResourceLocation[] GEO = {
                new ResourceLocation(Species7.ID, "geo/entity/spore_drift.geo.json"),
                new ResourceLocation(Species7.ID, "geo/entity/spore_drift_lod1.geo.json"),
                new ResourceLocation(Species7.ID, "geo/entity/spore_drift_lod2.geo.json")};
        private static final ResourceLocation ANIM = new ResourceLocation(Species7.ID, "animations/entity/spore_drift.animation.json");
        private static final ResourceLocation[] TEX = {
                new ResourceLocation(Species7.ID, "textures/entity/spore_drift.png"),
                new ResourceLocation(Species7.ID, "textures/entity/spore_drift_v1.png"),
                new ResourceLocation(Species7.ID, "textures/entity/spore_drift_v2.png"),
                new ResourceLocation(Species7.ID, "textures/entity/spore_drift_v3.png"),
                new ResourceLocation(Species7.ID, "textures/entity/spore_drift_v4.png")};

        @Override
        public ResourceLocation getModelResource(SporeDrift e) {
            double d = FarGeoModel.cameraDistance(e);
            int lod = d > 64 ? 2 : d > 24 ? 1 : 0;
            while (lod > 0 && !GeckoLibCache.getBakedModels().containsKey(GEO[lod])) {
                lod--;
            }
            return GEO[lod];
        }

        @Override
        public ResourceLocation getTextureResource(SporeDrift e) {
            return TEX[FarGeoModel.pattern(e.m_20148_(), TEX.length)];
        }

        @Override
        public ResourceLocation getAnimationResource(SporeDrift e) {
            return ANIM;
        }
    }
}
