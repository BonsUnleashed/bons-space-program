package bons.spaceprogram.ships.client.bridge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 2.8.10 (B8): draws light in the frame of one PoseStack: lines, squares, glows, ribbons that face the camera, spheres with
 * a planet's texture, and text. Everything but the text uses Minecraft's eyes render type (unlit, added to what is behind,
 * no depth written; shader packs have a program for it), so a hologram never darkens anything. The one exception are the
 * bodies of the planets ({@link #body}), which have to be drawn first. Faces must turn their front (counter-clockwise) to
 * the camera. Text is queued and drawn by {@link #finish}, after all light, in one batch.
 */
final class Holo {
    static final int FULL_BRIGHT = 0xF000F0;
    private static final int NO_OVERLAY = 10 << 16;
    /** The left half is white, the right half a round glow. */
    private static final RenderType LIGHT = RenderType.m_110488_(new ResourceLocation("bons_space_program", "textures/environment/holo.png"));
    /** Solid black: what the light of a planet lies on, so nothing behind it shines through (entity cutout, both sides). */
    private static final RenderType BODY = RenderType.m_110458_(new ResourceLocation("bons_space_program", "textures/environment/holo.png"));
    private static final float WHITE_U = 0.25F;
    private static final float WHITE_V = 0.5F;
    private final PoseStack pose;
    private final MultiBufferSource buffers;
    private final Matrix4f m;
    private final List<Label> labels = new ArrayList<>();
    private VertexConsumer vc;
    private RenderType using;
    /** The camera in this frame, and its right and up axes. */
    final Vector3f cam;
    final Vector3f right;
    final Vector3f up;
    /** Everything drawn is multiplied by this. */
    float gain = 1F;
    /** Corners written and textures changed so far, for the log. */
    int corners;
    private int batches;
    // the frame's matrix, unpacked: a display writes thousands of corners a frame
    private final float m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32;
    private static final float[][] CIRCLES = new float[65][];

    private record Label(String text, float x, float y, float z, float size, int colour, float align, boolean facing) {
    }

    Holo(PoseStack pose, MultiBufferSource buffers) {
        this.pose = pose;
        this.buffers = buffers;
        this.m = pose.m_85850_().m_252922_();
        Matrix4f back = new Matrix4f(m).invert();
        cam = back.transformPosition(new Vector3f());
        right = back.transformDirection(new Vector3f(1F, 0F, 0F)).normalize();
        up = back.transformDirection(new Vector3f(0F, 1F, 0F)).normalize();
        m00 = m.m00();
        m01 = m.m01();
        m02 = m.m02();
        m10 = m.m10();
        m11 = m.m11();
        m12 = m.m12();
        m20 = m.m20();
        m21 = m.m21();
        m22 = m.m22();
        m30 = m.m30();
        m31 = m.m31();
        m32 = m.m32();
    }

    /** Points of a circle in {@code parts} steps: cos, sin, cos, sin ... with the first one again at the end. Render thread only. */
    private static float[] unit(int parts) {
        float[] c = CIRCLES[parts];
        if (c == null) {
            c = new float[parts * 2 + 2];
            for (int i = 0; i <= parts; i++) {
                double a = Math.PI * 2 * (i % parts) / parts;
                c[i * 2] = (float) Math.cos(a);
                c[i * 2 + 1] = (float) Math.sin(a);
            }
            CIRCLES[parts] = c;
        }
        return c;
    }

    /** How large something of this radius looks: its radius over its distance (a ring close by counts from its near side). */
    private float seen(float x, float y, float z, float radius) {
        float dx = cam.x - x;
        float dy = cam.y - y;
        float dz = cam.z - z;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        return radius / Math.max(radius * 0.35F, d - radius * 0.5F);
    }

    /** Steps that keep a circle round at the size it is seen (corners stay within a pixel at 4K), never above {@code most}. */
    private static int steps(float seen, int most) {
        return Math.max(10, Math.min(most, Math.round(111F * (float) Math.sqrt(seen))));
    }

    /** One consumer at a time: a shared buffer ends its last batch when another render type is asked for. */
    private VertexConsumer use(RenderType type) {
        if (using != type) {
            vc = buffers.m_6299_(type);
            using = type;
            batches++;
        }
        return vc;
    }

    private void v(VertexConsumer c, float x, float y, float z, float u, float v, float r, float g, float b) {
        // the whole corner in one call: Minecraft's buffer has a fast path for it
        c.m_5954_(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32,
                clamp(r * gain), clamp(g * gain), clamp(b * gain), 1F, u, v, NO_OVERLAY, FULL_BRIGHT, 0F, 1F, 0F);
        corners++;
    }

    private static float clamp(float c) {
        return c < 0F ? 0F : Math.min(c, 1F);
    }

    /** Four corners, counter-clockwise from the front. */
    void quad(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3,
              float r, float g, float b) {
        VertexConsumer c = use(LIGHT);
        v(c, x0, y0, z0, WHITE_U, WHITE_V, r, g, b);
        v(c, x1, y1, z1, WHITE_U, WHITE_V, r, g, b);
        v(c, x2, y2, z2, WHITE_U, WHITE_V, r, g, b);
        v(c, x3, y3, z3, WHITE_U, WHITE_V, r, g, b);
    }

    /** A quad whose first two corners have one colour and whose last two another. */
    void blend(float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b,
               float x2, float y2, float z2, float x3, float y3, float z3, float r2, float g2, float b2) {
        VertexConsumer c = use(LIGHT);
        v(c, x0, y0, z0, WHITE_U, WHITE_V, r, g, b);
        v(c, x1, y1, z1, WHITE_U, WHITE_V, r, g, b);
        v(c, x2, y2, z2, WHITE_U, WHITE_V, r2, g2, b2);
        v(c, x3, y3, z3, WHITE_U, WHITE_V, r2, g2, b2);
    }

    // ---- flat, in the plane z (x right, y up, seen from +z)

    void rect(float x0, float y0, float x1, float y1, float z, float r, float g, float b) {
        quad(x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z, r, g, b);
    }

    /** A line of width w. */
    void line(float x0, float y0, float x1, float y1, float z, float w, float r, float g, float b) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l < 1.0E-5F) {
            return;
        }
        float nx = -dy / l * w / 2F;
        float ny = dx / l * w / 2F;
        quad(x0 - nx, y0 - ny, z, x1 - nx, y1 - ny, z, x1 + nx, y1 + ny, z, x0 + nx, y0 + ny, z, r, g, b);
    }

    void circle(float x, float y, float z, float radius, float w, int parts, float r, float g, float b) {
        float lx = x + radius;
        float ly = y;
        for (int i = 1; i <= parts; i++) {
            double a = Math.PI * 2 * i / parts;
            float nx = x + radius * (float) Math.cos(a);
            float ny = y + radius * (float) Math.sin(a);
            line(lx, ly, nx, ny, z, w, r, g, b);
            lx = nx;
            ly = ny;
        }
    }

    // ---- in space

    /** A line from a to b that turns its width to the camera. */
    void ribbon(float ax, float ay, float az, float bx, float by, float bz, float w, float r, float g, float b, float r2, float g2, float b2) {
        float dx = bx - ax;
        float dy = by - ay;
        float dz = bz - az;
        float cx = cam.x - ax;
        float cy = cam.y - ay;
        float cz = cam.z - az;
        float sx = dy * cz - dz * cy;
        float sy = dz * cx - dx * cz;
        float sz = dx * cy - dy * cx;
        float l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1.0E-6F) {
            return;
        }
        float k = w / 2F / l;
        sx *= k;
        sy *= k;
        sz *= k;
        // along x (along x to the camera) points away from the camera, so the side is taken first and then given back
        VertexConsumer c = use(LIGHT);
        v(c, ax + sx, ay + sy, az + sz, WHITE_U, WHITE_V, r, g, b);
        v(c, bx + sx, by + sy, bz + sz, WHITE_U, WHITE_V, r2, g2, b2);
        v(c, bx - sx, by - sy, bz - sz, WHITE_U, WHITE_V, r2, g2, b2);
        v(c, ax - sx, ay - sy, az - sz, WHITE_U, WHITE_V, r, g, b);
    }

    void ribbon(float ax, float ay, float az, float bx, float by, float bz, float w, float r, float g, float b) {
        ribbon(ax, ay, az, bx, by, bz, w, r, g, b, r, g, b);
    }

    /** A circle around c in the plane of the unit axes a and b, as ribbons; at most {@code parts} (64) of them. */
    void ring(Vector3f c, Vector3f a, Vector3f b, float radius, float w, int parts, float r, float g, float bl) {
        parts = steps(seen(c.x, c.y, c.z, radius), parts);
        float[] unit = unit(parts);
        float lx = c.x + a.x * radius;
        float ly = c.y + a.y * radius;
        float lz = c.z + a.z * radius;
        for (int i = 1; i <= parts; i++) {
            float k = radius * unit[i * 2];
            float s = radius * unit[i * 2 + 1];
            float nx = c.x + a.x * k + b.x * s;
            float ny = c.y + a.y * k + b.y * s;
            float nz = c.z + a.z * k + b.z * s;
            ribbon(lx, ly, lz, nx, ny, nz, w, r, g, bl);
            lx = nx;
            ly = ny;
            lz = nz;
        }
    }

    /** A round glow of half-size h, facing the camera. */
    void glow(float x, float y, float z, float h, float r, float g, float b) {
        VertexConsumer c = use(LIGHT);
        float ax = right.x * h;
        float ay = right.y * h;
        float az = right.z * h;
        float bx = up.x * h;
        float by = up.y * h;
        float bz = up.z * h;
        v(c, x - ax - bx, y - ay - by, z - az - bz, 0.508F, 0.984F, r, g, b);
        v(c, x + ax - bx, y + ay - by, z + az - bz, 0.992F, 0.984F, r, g, b);
        v(c, x + ax + bx, y + ay + by, z + az + bz, 0.992F, 0.016F, r, g, b);
        v(c, x - ax + bx, y - ay + by, z - az + bz, 0.508F, 0.016F, r, g, b);
    }

    // ---- planets

    /**
     * The black body under a {@link #globe} of the same place, size and turn: the coarsest sphere, a little smaller, so it
     * stays inside the globe's own faces. Draw all bodies before any light.
     */
    void body(float x, float y, float z, float radius, Quaternionf turn) {
        VertexConsumer c = use(BODY);
        Vector3f eye = new Vector3f(cam).sub(x, y, z);
        float r = radius * (radius / Math.max(radius, eye.length()) > 0.02F ? 0.95F : 0.97F);
        turn.transformInverse(eye.div(r));
        Vector3f ax = turn.transform(new Vector3f(r, 0F, 0F));
        Vector3f ay = turn.transform(new Vector3f(0F, r, 0F));
        Vector3f az = turn.transform(new Vector3f(0F, 0F, r));
        float[] mesh = Sphere.mesh(0);
        for (int q = 0; q < mesh.length; q += 20) {
            float nx = mesh[q] + mesh[q + 10];
            float ny = mesh[q + 1] + mesh[q + 11];
            float nz = mesh[q + 2] + mesh[q + 12];
            if (nx * (eye.x - mesh[q]) + ny * (eye.y - mesh[q + 1]) + nz * (eye.z - mesh[q + 2]) < -0.1F) {
                continue;
            }
            for (int i = q; i < q + 20; i += 5) {
                float px = mesh[i];
                float py = mesh[i + 1];
                float pz = mesh[i + 2];
                v(c, x + ax.x * px + ay.x * py + az.x * pz, y + ax.y * px + ay.y * py + az.y * pz, z + ax.z * px + ay.z * py + az.z * pz,
                        WHITE_U, WHITE_V, 0F, 0F, 0F);
            }
        }
    }

    /**
     * A sphere with one of Cosmic Horizons' planet textures. {@code turn}: from the planet's own axes to this frame;
     * {@code sun}: the unit direction to its star in this frame, or null for even light. Its mesh is as fine as its size on
     * the screen asks for, and the patches on the far side are left out here (the graphics card would only throw them away).
     */
    void globe(ResourceLocation texture, float x, float y, float z, float radius, Quaternionf turn, Vector3f sun) {
        VertexConsumer c = use(RenderType.m_110488_(texture));
        Vector3f eye = new Vector3f(cam).sub(x, y, z);
        float size = radius / Math.max(radius, eye.length());
        float[] mesh = Sphere.mesh(size > 0.07F ? 2 : size > 0.02F ? 1 : 0);
        // the camera (in radii) and the star in the planet's own axes, its axes in this frame
        turn.transformInverse(eye.div(radius));
        Vector3f light = sun == null ? null : turn.transformInverse(new Vector3f(sun));
        Vector3f ax = turn.transform(new Vector3f(radius, 0F, 0F));
        Vector3f ay = turn.transform(new Vector3f(0F, radius, 0F));
        Vector3f az = turn.transform(new Vector3f(0F, 0F, radius));
        for (int q = 0; q < mesh.length; q += 20) {
            // opposite corners added up point straight out of the patch; it is seen when the camera is above its plane
            float nx = mesh[q] + mesh[q + 10];
            float ny = mesh[q + 1] + mesh[q + 11];
            float nz = mesh[q + 2] + mesh[q + 12];
            if (nx * (eye.x - mesh[q]) + ny * (eye.y - mesh[q + 1]) + nz * (eye.z - mesh[q + 2]) < -0.1F) {
                continue;
            }
            for (int i = q; i < q + 20; i += 5) {
                float px = mesh[i];
                float py = mesh[i + 1];
                float pz = mesh[i + 2];
                float lit = 0.95F;
                if (light != null) {
                    float t = clamp((px * light.x + py * light.y + pz * light.z + 0.18F) / 0.75F);
                    lit = 0.16F + 0.86F * t * t * (3F - 2F * t);
                }
                v(c, x + ax.x * px + ay.x * py + az.x * pz, y + ax.y * px + ay.y * py + az.y * pz, z + ax.z * px + ay.z * py + az.z * pz,
                        mesh[i + 3], mesh[i + 4], lit, lit, lit);
            }
        }
    }

    /**
     * A planet's ring with one of Cosmic Horizons' ring strips (v 0 = its outer edge). The part behind the planet is left
     * out: nothing here writes depth. At most {@code parts} (64) steps around.
     */
    void planetRing(ResourceLocation texture, float x, float y, float z, float planet, float inner, float outer, Quaternionf turn, float light,
                    int parts) {
        VertexConsumer c = use(RenderType.m_110488_(texture));
        Vector3f a = turn.transform(new Vector3f(1F, 0F, 0F));
        Vector3f b = turn.transform(new Vector3f(0F, 0F, 1F));
        Vector3f n = turn.transform(new Vector3f(0F, 1F, 0F));
        Vector3f to = new Vector3f(cam).sub(x, y, z);
        boolean above = n.dot(to) > 0F;
        to.normalize();
        Vector3f mid = new Vector3f();
        float size = seen(x, y, z, outer);
        parts = steps(size, parts);
        int bands = size > 0.05F ? 3 : 1;
        float[] unit = unit(parts);
        for (int i = 0; i < parts; i++) {
            int t0 = (above ? i + 1 : i) * 2;
            int t1 = (above ? i : i + 1) * 2;
            float c0 = unit[t0];
            float s0 = unit[t0 + 1];
            float c1 = unit[t1];
            float s1 = unit[t1 + 1];
            for (int k = 0; k < bands; k++) {
                float r0 = inner + (outer - inner) * k / bands;
                float r1 = inner + (outer - inner) * (k + 1) / bands;
                float rm = (r0 + r1) / 2F;
                mid.set(a).mul((c0 + c1) / 2F * rm).add(b.x * (s0 + s1) / 2F * rm, b.y * (s0 + s1) / 2F * rm, b.z * (s0 + s1) / 2F * rm);
                float along = mid.dot(to);
                if (along < 0F && mid.lengthSquared() - along * along < planet * planet * 0.96F) {
                    continue;
                }
                float v0 = 1F - (float) k / bands;
                float v1 = 1F - (float) (k + 1) / bands;
                ringCorner(c, x, y, z, a, b, c0 * r0, s0 * r0, v0, light);
                ringCorner(c, x, y, z, a, b, c0 * r1, s0 * r1, v1, light);
                ringCorner(c, x, y, z, a, b, c1 * r1, s1 * r1, v1, light);
                ringCorner(c, x, y, z, a, b, c1 * r0, s1 * r0, v0, light);
            }
        }
    }

    private void ringCorner(VertexConsumer c, float x, float y, float z, Vector3f a, Vector3f b, float ka, float kb, float v, float light) {
        v(c, x + a.x * ka + b.x * kb, y + a.y * ka + b.y * kb, z + a.z * ka + b.z * kb, 0.5F, Math.min(0.995F, Math.max(0.005F, v)),
                light, light, light);
    }

    // ---- text

    /** Text in the plane z; size = blocks per font pixel; align 0 = starts at x, 0.5 = centred, 1 = ends at x; y = its middle. */
    void text(String text, float x, float y, float z, float size, int colour, float align) {
        labels.add(new Label(text, x, y, z, size, colour, align, false));
    }

    /** As {@link #text}, made smaller when it would be wider than {@code room}. */
    void fitted(String text, float x, float y, float z, float size, float room, int colour, float align) {
        int width = Math.max(1, Minecraft.m_91087_().f_91062_.m_92895_(text));
        text(text, x, y, z, Math.min(size, room / width), colour, align);
    }

    /** How wide a text is, in font pixels. */
    static int width(String text) {
        return Minecraft.m_91087_().f_91062_.m_92895_(text);
    }

    /** Text that faces the camera, centred. */
    void label(String text, float x, float y, float z, float size, int colour) {
        labels.add(new Label(text, x, y, z, size, colour, 0.5F, true));
    }

    void finish() {
        using = null;
        long t0 = System.nanoTime();
        if (!labels.isEmpty()) {
            write();
        }
        BridgeCost.parts(corners, batches, System.nanoTime() - t0);
        corners = batches = 0;
    }

    private void write() {
        Font font = Minecraft.m_91087_().f_91062_;
        Vector3f back = new Vector3f(right).cross(up);
        for (Label l : labels) {
            pose.m_85836_();
            pose.m_252880_(l.x, l.y, l.z);
            if (l.facing) {
                pose.m_252931_(new Matrix4f(right.x, right.y, right.z, 0F, up.x, up.y, up.z, 0F, back.x, back.y, back.z, 0F, 0F, 0F, 0F, 1F));
            }
            pose.m_85841_(l.size, -l.size, l.size);
            font.m_271703_(l.text, -font.m_92895_(l.text) * l.align, -4F, l.colour, false, pose.m_85850_().m_252922_(), buffers,
                    Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
            pose.m_85849_();
        }
        labels.clear();
    }
}
