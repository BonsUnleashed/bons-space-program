package bons.spaceprogram.species7.client;

import bons.spaceprogram.species7.AcidSkimmer;
import bons.spaceprogram.species7.Species7;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * The acid-sea skimmer (A13 d): its model (five patterns, distance models) and the rings it leaves: each stroke on the
 * acid leaves a ring (AcidSkimmer.rings, client) that spreads from 0.4 to 2.6 blocks across over two seconds and fades,
 * drawn flat just above the acid's drawn surface (0.42 above the skimmer's feet, which stand on the half-block the acid
 * offers; the fluid's surface is 8/9 of the block, 0.39 above them).
 */
public class SkimmerRenderer extends GeoEntityRenderer<AcidSkimmer> {
    private static final ResourceLocation RING = new ResourceLocation(Species7.ID, "textures/entity/acid_ring.png");
    private static final int LIFE = 40;

    public SkimmerRenderer(EntityRendererProvider.Context context) {
        super(context, new FarGeoModel<>(new ResourceLocation(Species7.ID, "acid_skimmer"), 48, 64));
        this.f_114477_ = 0.5F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void m_7392_(AcidSkimmer e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        super.m_7392_(e, yaw, partial, pose, buffers, light);
        double ex = Mth.m_14139_(partial, e.f_19790_, e.m_20185_());
        double ez = Mth.m_14139_(partial, e.f_19792_, e.m_20189_());
        double now = e.f_19797_ + partial;
        VertexConsumer vc = null;
        int n = e.rings.length / 3;
        for (int k = 0; k < n; k++) {
            double born = e.rings[3 * k + 2];
            double age = now - born;
            if (born <= 0 || age < 0 || age > LIFE) {
                continue;
            }
            if (vc == null) {
                vc = buffers.m_6299_(RenderType.m_110473_(RING));
            }
            float f = (float) (age / LIFE);
            float half = 0.2F + 1.1F * f;
            // 2.6.18 photo session C4: at 0.39 the ring lay exactly in the acid's drawn surface (8/9 of the block; the feet
            // stand on its half-block) and the fluid, drawn after the entities, hid it; pale yellow on ochre acid also read
            // as nothing: now a hair above the surface, near white, stronger
            float alpha = 0.8F * (1F - f) * (1F - f);
            float x = (float) (e.rings[3 * k] - ex), z = (float) (e.rings[3 * k + 1] - ez), y = 0.42F;
            Matrix4f m = pose.m_85850_().m_252922_();
            Matrix3f nm = pose.m_85850_().m_252943_();
            quad(vc, m, nm, x - half, y, z - half, 0, 0, alpha, light);
            quad(vc, m, nm, x - half, y, z + half, 0, 1, alpha, light);
            quad(vc, m, nm, x + half, y, z + half, 1, 1, alpha, light);
            quad(vc, m, nm, x + half, y, z - half, 1, 0, alpha, light);
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f nm, float x, float y, float z, float u, float v, float alpha, int light) {
        vc.m_252986_(m, x, y, z).m_85950_(1.0F, 1.0F, 0.92F, alpha).m_7421_(u, v).m_86008_(OverlayTexture.f_118083_)
                .m_85969_(light).m_252939_(nm, 0F, 1F, 0F).m_5752_();
    }
}
