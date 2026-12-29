package bons.spaceprogram.ships.client.bridge;

import bons.spaceprogram.ships.client.bridge.StarChart.Body;
import bons.spaceprogram.ships.space.WorldInfo;
import bons.spaceprogram.ships.space.bridge.StarMapBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 2.8.10 (B8): the projection over a star map table (one for a group of tables side by side). It stays level with the
 * stars, not with the table: on a turning ship the planets keep pointing at the real ones.
 */
public final class StarMapRenderer implements BlockEntityRenderer<StarMapBlockEntity> {
    private static final double NAMES_TO = 7.0;
    private static boolean broken;

    private static final class View {
        StarMapBlockEntity.Cluster cluster;
        long checked = Long.MIN_VALUE;
        final ShipTrack track = new ShipTrack();
    }

    public StarMapRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** 2.14.0 (bug sweep V8): one block draws the whole map of a group of tables; with its own 16-block section out of view the picture went away. */
    @Override
    public boolean m_5932_(StarMapBlockEntity be) {
        return true;
    }

    @Override
    public int m_142163_() {
        return 64;
    }

    @Override
    public void m_6922_(StarMapBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (broken || !(be.m_58904_() instanceof ClientLevel level)) {
            return;
        }
        long t0 = System.nanoTime();
        try {
            draw(be, level, partial, copy(pose), buffers);
        } catch (RuntimeException e) {
            broken = true;
            LogManager.getLogger("Bons Space Program").error("Bons Space Program [bridge]: the star map failed and stays off until the next start", e);
        }
        if (be.view instanceof View v && v.cluster != null && v.cluster.first().equals(be.m_58899_())) {
            BridgeCost.map(System.nanoTime() - t0);
        }
    }

    /** 2.14.0: behind the camera with all it draws? {@code pose} leads into the camera's own axes, where it looks along -z. */
    static boolean behind(PoseStack pose, float x, float y, float z, float radius) {
        return pose.m_85850_().m_252922_().transformPosition(new Vector3f(x, y, z)).z > radius;
    }

    /** A stack of its own, so a failure half way leaves the game's stack as it was. */
    static PoseStack copy(PoseStack pose) {
        PoseStack own = new PoseStack();
        own.m_85850_().m_252922_().set(pose.m_85850_().m_252922_());
        own.m_85850_().m_252943_().set(pose.m_85850_().m_252943_());
        return own;
    }

    private static void draw(StarMapBlockEntity be, ClientLevel level, float partial, PoseStack pose, MultiBufferSource buffers) {
        View view = be.view instanceof View v ? v : new View();
        be.view = view;
        BlockPos pos = be.m_58899_();
        long now = level.m_46467_();
        if (view.cluster == null || now - view.checked >= 20 || now < view.checked) {
            view.cluster = StarMapBlockEntity.cluster(level, pos);
            view.checked = now;
        }
        StarMapBlockEntity.Cluster group = view.cluster;
        if (!group.first().equals(pos)) {
            return;
        }
        float side = (float) group.side();
        float reach = 0.14F + 0.62F * side;
        float x = (float) (group.x() - pos.m_123341_());
        float z = (float) (group.z() - pos.m_123343_());
        // low over the table: higher up a standing crew looks along the disc and all planets fall into one line
        float y = 0.625F + 0.22F + 0.07F * side;
        ShipTrack track = view.track;
        track.update(level, pos, x, y, z, partial);   // also when nobody looks, or the trail would start anew
        if (behind(pose, x, y, z, reach * 1.3F + 1F)) {
            return;
        }
        WorldInfo info = track.info;
        ResourceKey<Level> space = info.hasPlanets() ? level.m_46472_() : info.upper();
        StarChart chart = StarChart.of(level, space);
        Body here = chart == null || info.hasPlanets() ? null : chart.world(level.m_46472_());

        pose.m_252880_(x, y, z);
        Holo h = new Holo(pose, buffers);
        double far = h.cam.length();
        float flicker = 0.96F + 0.04F * (float) Math.sin(track.time * 0.7) * (float) Math.sin(track.time * 0.23);
        h.gain = flicker;
        Quaternionf turn = new Quaternionf(track.rot).conjugate();
        beam(h, side, reach, y - 0.625F);
        rim(h, turn, reach, track.time, far);
        if (chart == null) {
            h.label(SystemMap.say("bsp.star_map.none"), 0F, 0.05F, 0F, 0.0075F * side, 0xFFA9DFF2);
            h.finish();
            return;
        }
        SystemMap map = new SystemMap(h, chart, track, turn, 0F, 0F, 0F, reach, here, SystemMap.target(chart, track, here));
        map.detail = far < 6.0 + reach ? 2 : far < 18.0 ? 1 : 0;
        map.names = far < NAMES_TO + reach * 2 ? 0.0036F * (0.45F + 0.55F * side) : 0F;
        if (be.near()) {
            map.neighbourhood();
        } else {
            map.system();
        }
        h.finish();
    }

    /** Light rising from the table's ring to the disc, brightest at the table. */
    private static void beam(Holo h, float side, float reach, float drop) {
        int parts = 20;
        float r0 = 0.30F * side;
        float r1 = reach * 0.92F;
        for (int i = 0; i < parts; i++) {
            double a = Math.PI * 2 * i / parts;
            double b = Math.PI * 2 * (i + 1) / parts;
            float ca = (float) Math.cos(a);
            float sa = (float) Math.sin(a);
            float cb = (float) Math.cos(b);
            float sb = (float) Math.sin(b);
            h.blend(cb * r0, -drop + 0.01F, sb * r0, ca * r0, -drop + 0.01F, sa * r0, 0.035F, 0.12F, 0.16F,
                    ca * r1, -0.02F, sa * r1, cb * r1, -0.02F, sb * r1, 0F, 0.006F, 0.01F);
        }
    }

    /** The edge of the map, with a mark every ten degrees and a longer one to the north, and a slow sweep. */
    private static void rim(Holo h, Quaternionf turn, float reach, double time, double far) {
        Vector3f ax = turn.transform(new Vector3f(1F, 0F, 0F));
        Vector3f az = turn.transform(new Vector3f(0F, 0F, 1F));
        float r = reach * 1.08F;
        h.ring(new Vector3f(), ax, az, r, reach * 0.010F, 64, 0.14F, 0.46F, 0.60F);
        if (far > 20.0) {
            return;
        }
        for (int i = 0; i < 36; i++) {
            double a = Math.PI * 2 * i / 36;
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            float out = r * (i == 27 ? 1.10F : i % 9 == 0 ? 1.05F : 1.025F);   // 27 x 10 degrees: -z, north
            h.ribbon((ax.x * c + az.x * s) * r, (ax.y * c + az.y * s) * r, (ax.z * c + az.z * s) * r,
                    (ax.x * c + az.x * s) * out, (ax.y * c + az.y * s) * out, (ax.z * c + az.z * s) * out, reach * 0.008F, 0.14F, 0.46F, 0.60F);
        }
        double sweep = time * 0.012;
        for (int i = 0; i < 10; i++) {
            float light = 0.13F * (1F - i / 10F);
            float c = (float) Math.cos(sweep - i * 0.035);
            float s = (float) Math.sin(sweep - i * 0.035);
            h.ribbon(0F, 0F, 0F, (ax.x * c + az.x * s) * r, (ax.y * c + az.y * s) * r, (ax.z * c + az.z * s) * r, reach * 0.008F,
                    0F, 0F, 0F, light * 0.3F, light * 0.9F, light);
        }
    }
}
