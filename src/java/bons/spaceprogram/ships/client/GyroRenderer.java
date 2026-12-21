package bons.spaceprogram.ships.client;

import bons.spaceprogram.ships.block.GyroBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaterniondc;
import org.joml.Quaternionf;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * The gyroscope's spinning core: a 6 x 6 x 6 pixel cube in the middle of the cage, textured from the gyro texture's core
 * area, turning like a reaction wheel against the commanded torque. On a ship it keeps its own attitude while the hull
 * turns around it (Starlance's look).
 */
public final class GyroRenderer implements BlockEntityRenderer<GyroBlockEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("bons_space_program", "block/gyro");
    private static final float HALF = 3.0F / 16.0F;
    // pixel origin of each face's 6 x 6 area in the 128 x 128 gyro texture: down, up, north, south, west, east
    private static final int[][] FACE_UV = {{12, 44}, {6, 44}, {6, 50}, {18, 50}, {12, 50}, {0, 50}};
    private final Quaternionf rot = new Quaternionf();
    private final Quaternionf shipRot = new Quaternionf();

    public GyroRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public void m_6922_(GyroBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        be.rotationO.slerp(be.rotation, partialTick, rot);
        // 2.6.12 (space sweep 6 B10): a gyro drawn in another kind of level (a schematic preview, a Ponder scene) is not on a
        // ship; the unconditional ClientLevel cast threw there
        ClientShip ship = be.m_58904_() instanceof net.minecraft.client.multiplayer.ClientLevel cl
                ? VSGameUtilsKt.getLoadedShipManagingPos(cl, be.m_58899_()) : null;
        if (ship != null) {
            Quaterniondc s = ship.getRenderTransform().getShipToWorldRotation();
            rot.mul(shipRot.set((float) s.x(), (float) s.y(), (float) s.z(), (float) s.w()).conjugate()).normalize();
        }
        TextureAtlasSprite sprite = Minecraft.m_91087_().m_91258_(TextureAtlas.f_118259_).apply(TEXTURE);
        VertexConsumer vc = buffers.m_6299_(RenderType.m_110458_(TextureAtlas.f_118259_));
        pose.m_85836_();
        pose.m_85837_(0.5, 0.5, 0.5);
        pose.m_252781_(rot);
        Matrix4f m = pose.m_85850_().m_252922_();
        Matrix3f n = pose.m_85850_().m_252943_();
        float h = HALF;
        // down (-y), up (+y), north (-z), south (+z), west (-x), east (+x)
        face(vc, m, n, sprite, FACE_UV[0], light, 0, -1, 0, -h, -h, h, h, -h, h, h, -h, -h, -h, -h, -h);
        face(vc, m, n, sprite, FACE_UV[1], light, 0, 1, 0, -h, h, -h, h, h, -h, h, h, h, -h, h, h);
        face(vc, m, n, sprite, FACE_UV[2], light, 0, 0, -1, h, h, -h, -h, h, -h, -h, -h, -h, h, -h, -h);
        face(vc, m, n, sprite, FACE_UV[3], light, 0, 0, 1, -h, h, h, h, h, h, h, -h, h, -h, -h, h);
        face(vc, m, n, sprite, FACE_UV[4], light, -1, 0, 0, -h, h, -h, -h, h, h, -h, -h, h, -h, -h, -h);
        face(vc, m, n, sprite, FACE_UV[5], light, 1, 0, 0, h, h, h, h, h, -h, h, -h, -h, h, -h, h);
        pose.m_85849_();
    }

    /** One quad, corners in order top-left, top-right, bottom-right, bottom-left of the texture area. */
    private static void face(VertexConsumer vc, Matrix4f m, Matrix3f n, TextureAtlasSprite sprite, int[] uv, int light, float nx, float ny, float nz,
                             float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
        float u0 = sprite.m_118367_(uv[0] * 16.0 / 128.0);
        float u1 = sprite.m_118367_((uv[0] + 6) * 16.0 / 128.0);
        float v0 = sprite.m_118393_(uv[1] * 16.0 / 128.0);
        float v1 = sprite.m_118393_((uv[1] + 6) * 16.0 / 128.0);
        vertex(vc, m, n, x0, y0, z0, u0, v0, light, nx, ny, nz);
        vertex(vc, m, n, x1, y1, z1, u1, v0, light, nx, ny, nz);
        vertex(vc, m, n, x2, y2, z2, u1, v1, light, nx, ny, nz);
        vertex(vc, m, n, x3, y3, z3, u0, v1, light, nx, ny, nz);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int light, float nx, float ny,
                               float nz) {
        vc.m_252986_(m, x, y, z).m_85950_(1.0F, 1.0F, 1.0F, 1.0F).m_7421_(u, v).m_86008_(OverlayTexture.f_118083_).m_85969_(light)
                .m_252939_(n, nx, ny, nz).m_5752_();
    }
}
