package bons.spaceprogram.species7.client;

import bons.spaceprogram.species7.RustKrill;
import bons.spaceprogram.species7.Species7;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * The Rust Krill school: one GeckoLib model of twelve krill (bones m0..m11, each a whole animal; the lod files keep six
 * and three of them), translucent carapaces, the glowing organs through the glowmask. On top of the swim clip each
 * member is pushed away from what the school folds from (the synced fold amount and side), and away from the camera when
 * it is within 3 blocks: the cloud parts around your hand.
 */
public class RustKrillRenderer extends GeoEntityRenderer<RustKrill> {
    public RustKrillRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.f_114477_ = 0F;                                                   // shadowRadius: none (a cloud under water)
        this.withScale(0.5F);                                                  // authored at 2x (32 texels per block)
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public RenderType getRenderType(RustKrill animatable, ResourceLocation texture, MultiBufferSource buffers, float partialTick) {
        return RenderType.m_110473_(texture);                                  // entityTranslucent
    }

    static final class Model extends FarGeoModel<RustKrill> {
        Model() {
            super(new ResourceLocation(Species7.ID, "rust_krill"), 24, 48);
        }

        @Override
        public void setCustomAnimations(RustKrill e, long id, AnimationState<RustKrill> state) {
            super.setCustomAnimations(e, id, state);
            float fold = e.fold();
            Vec3 cam = Minecraft.m_91087_().f_91063_.m_109153_().m_90583_();
            double cx = cam.f_82479_ - e.m_20185_(), cz = cam.f_82481_ - e.m_20189_();
            double cd = Math.sqrt(cx * cx + cz * cz);
            float near = (float) Math.max(0, 1 - cd / 3.0);                   // the camera itself parts the cloud
            if (fold < 0.01F && near < 0.01F) {
                return;
            }
            // threat side in model space: the model faces -z, the entity's body yaw turns it
            float yaw = (float) Math.toRadians(e.f_20883_);
            double tx = e.threatX(), tz = e.threatZ();
            if (near > fold) {
                tx = cx / Math.max(cd, 1e-3);
                tz = cz / Math.max(cd, 1e-3);
            }
            float amount = Math.max(fold, near);
            // world direction -> model direction (undo the body yaw; GeckoLib's x is mirrored)
            double mx = tx * Math.cos(yaw) + tz * Math.sin(yaw), mz = -tx * Math.sin(yaw) + tz * Math.cos(yaw);
            for (int i = 0; i < 12; i++) {
                final int n = i;
                this.getBone("m" + i).ifPresent(b -> {
                    // members on the threat's side move most, all away from it and outward
                    double px = b.getPivotX(), pz = b.getPivotZ();
                    double facing = (px * -mx + pz * mz) / 16.0;
                    float push = amount * (float) (6.0 + 4.0 * Math.max(0, facing)) * (0.8F + (n % 3) * 0.15F);
                    b.setPosX(b.getPosX() + (float) (mx * push));
                    b.setPosZ(b.getPosZ() - (float) (mz * push));
                    b.setPosY(b.getPosY() + amount * ((n % 4) - 1.5F) * 1.6F);
                });
            }
        }
    }
}
