package bons.spaceprogram.species7.client;

import bons.spaceprogram.species7.SkyLeviathan;
import bons.spaceprogram.species7.Species7;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * The sky leviathan: the head is a GeckoLib model (cruise and sing clips, five patterns by the synced variant); the body
 * is 12-16 copies of one segment model laid along the head's trail (SkyLeviathan.trail, filled on the client every time
 * the head moves 0.6 blocks), each 3.2 blocks further back, turned along the trail, the last four tapering to half size,
 * with a slow wave running down the body. With no trail yet (a fresh login, a Dragon Horizon stand-in far away) the body
 * runs straight back along the head's heading. Segments past 128 blocks use the far segment model. The glowing spots go
 * through GeckoLib's glowmask render type for the segments too.
 */
public class LeviathanRenderer extends GeoEntityRenderer<SkyLeviathan> {
    private static final ResourceLocation SEGMENT = new ResourceLocation(Species7.ID, "geo/entity/sky_leviathan_segment.geo.json");
    private static final ResourceLocation SEGMENT_FAR = new ResourceLocation(Species7.ID, "geo/entity/sky_leviathan_segment_lod2.geo.json");
    private static final double FIRST = 2.9, SPACING = 3.2;                  // the first segment overlaps the neck a little

    public LeviathanRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        this.f_114477_ = 0F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public boolean m_5523_(SkyLeviathan e, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return e.m_6783_(e.m_20275_(x, y, z)) && frustum.m_113029_(e.m_6921_());   // shouldRender: the whole body's box
    }

    @Override
    public void m_7392_(SkyLeviathan e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        super.m_7392_(e, yaw, partial, pose, buffers, light);
        double distance = FarGeoModel.cameraDistance(e);
        BakedGeoModel seg = GeckoLibCache.getBakedModels().get(distance > 128 && GeckoLibCache.getBakedModels().containsKey(SEGMENT_FAR)
                ? SEGMENT_FAR : SEGMENT);
        if (seg == null) {
            return;
        }
        ResourceLocation texture = this.getTextureLocation(e);
        RenderType base = RenderType.m_110458_(texture);                     // entityCutoutNoCull
        RenderType glow = AutoGlowingTexture.getRenderType(texture);
        double hx = Mth.m_14139_(partial, e.f_19790_, e.m_20185_());          // the head now (xo -> x)
        double hy = Mth.m_14139_(partial, e.f_19791_, e.m_20186_()) + 1.6;
        double hz = Mth.m_14139_(partial, e.f_19792_, e.m_20189_());
        float headYaw = Mth.m_14189_(partial, e.f_20884_, e.f_20883_) * (float) (Math.PI / 180.0);   // yBodyRotO -> yBodyRot
        float headPitch = Mth.m_14179_(partial, e.f_19860_, e.m_146909_()) * (float) (Math.PI / 180.0);
        // the head's forward vector, Minecraft's (yaw 0 looks south, positive pitch looks down). 2.6.18 photo session C4: this
        // was its negative, so where there is no trail yet (a held leviathan, a fresh login) the body ran out IN FRONT of
        // the head instead of behind it
        double bx = -Mth.m_14031_(headYaw) * Mth.m_14089_(headPitch), by = -Mth.m_14031_(headPitch), bz = Mth.m_14089_(headYaw) * Mth.m_14089_(headPitch);
        int n = e.segments();
        double t = e.f_19797_ + partial;
        double[] p = new double[3], q = new double[3];
        for (int i = 0; i < n; i++) {
            double s = FIRST + i * SPACING;
            at(e, hx, hy, hz, bx, by, bz, s, p);
            at(e, hx, hy, hz, bx, by, bz, s + 1.6, q);
            double dx = p[0] - q[0], dy = p[1] - q[1], dz = p[2] - q[2];    // the segment faces towards the head
            double flat = Math.sqrt(dx * dx + dz * dz);
            float segYaw = (float) Math.atan2(-dx, dz);
            float segPitch = (float) Math.atan2(dy, Math.max(flat, 1e-4));
            double wave = Math.sin(t * 0.05 - i * 0.55) * (0.25 + 0.03 * i);
            float scale = i < n - 4 ? 1F : 1F - 0.13F * (i - (n - 4) + 1);
            pose.m_85836_();
            pose.m_85837_(p[0] - hx, p[1] - hy + 1.6 + wave, p[2] - hz);   // relative to the entity's render origin
            pose.m_252781_(Axis.f_252436_.m_252961_((float) Math.PI - segYaw));   // YP: model faces -z
            pose.m_252781_(Axis.f_252529_.m_252961_(segPitch));          // XP: lifts the local front (-z) when the head is higher
            // The trail samples stay 3.2 blocks apart even through the taper.
            // A 52-pixel segment must keep its length or the last four detach.
            pose.m_85841_(scale, scale, 1F);
            pose.m_85837_(0, -1.6, 0);
            // 2.6.18 photo session C4: each segment lit where it is (it was the head's light for all 50 blocks of body, so
            // a head under a cloud deck turned the whole animal black in open air): LevelRenderer.getLightColor
            int segLight = net.minecraft.client.renderer.LevelRenderer.m_109541_(e.m_9236_(),
                    net.minecraft.core.BlockPos.m_274561_(p[0], p[1] + wave, p[2]));
            drawSegment(seg, pose, buffers, e, base, partial, segLight);
            drawSegment(seg, pose, buffers, e, glow, partial, 0xF000F0);
            pose.m_85849_();
        }
    }

    private void drawSegment(BakedGeoModel seg, PoseStack pose, MultiBufferSource buffers, SkyLeviathan e, RenderType type, float partial, int light) {
        VertexConsumer buffer = buffers.m_6299_(type);
        for (GeoBone bone : seg.topLevelBones()) {
            this.renderRecursively(pose, e, bone, type, buffers, buffer, true, partial, light, OverlayTexture.f_118083_, 1F, 1F, 1F, 1F);
        }
    }

    /** The point `s` blocks back along the trail from the head (straight back along the heading past the trail's end). */
    private static void at(SkyLeviathan e, double hx, double hy, double hz, double bx, double by, double bz, double s, double[] out) {
        double px = hx, py = hy, pz = hz, left = s;
        for (int k = 0; k < e.trailCount; k++) {
            double qx = e.trail[3 * k], qy = e.trail[3 * k + 1], qz = e.trail[3 * k + 2];
            double d = Math.sqrt((qx - px) * (qx - px) + (qy - py) * (qy - py) + (qz - pz) * (qz - pz));
            if (d >= left && d > 1e-6) {
                double f = left / d;
                out[0] = px + (qx - px) * f;
                out[1] = py + (qy - py) * f;
                out[2] = pz + (qz - pz) * f;
                return;
            }
            left -= d;
            px = qx;
            py = qy;
            pz = qz;
        }
        // past the trail: straight back along the heading (b = forward)
        out[0] = px - bx * left;
        out[1] = py - by * left;
        out[2] = pz - bz * left;
    }

    static final class Model extends GeoModel<SkyLeviathan> {
        private static final ResourceLocation GEO = new ResourceLocation(Species7.ID, "geo/entity/sky_leviathan.geo.json");
        private static final ResourceLocation ANIM = new ResourceLocation(Species7.ID, "animations/entity/sky_leviathan.animation.json");
        private static final ResourceLocation[] TEX = new ResourceLocation[5];

        static {
            for (int i = 0; i < 5; i++) {
                TEX[i] = new ResourceLocation(Species7.ID, "textures/entity/sky_leviathan" + (i == 0 ? "" : "_v" + i) + ".png");
            }
        }

        @Override
        public ResourceLocation getModelResource(SkyLeviathan e) {
            return GEO;
        }

        @Override
        public ResourceLocation getTextureResource(SkyLeviathan e) {
            return TEX[Math.floorMod(e.variant(), 5)];
        }

        @Override
        public ResourceLocation getAnimationResource(SkyLeviathan e) {
            return ANIM;
        }
    }
}
