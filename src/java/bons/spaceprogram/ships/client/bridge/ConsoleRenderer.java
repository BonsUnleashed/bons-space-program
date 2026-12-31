package bons.spaceprogram.ships.client.bridge;

import bons.spaceprogram.ships.client.bridge.StarChart.Body;
import bons.spaceprogram.ships.reactor.ReactorReading;
import bons.spaceprogram.ships.reactor.SteamRegulatorBlockEntity;
import bons.spaceprogram.ships.space.Bridge;
import bons.spaceprogram.ships.space.WorldInfo;
import bons.spaceprogram.ships.space.bridge.ConsoleBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * 2.8.10 (B8): the display of a row of Bridge Consoles, drawn by the leftmost. One console: the globe of the planet below
 * and its readings; two: an artificial horizon as well; three: the route on a map of the system; four and more: the ship's
 * state; six and more: a list of the distances to every planet. 2.15.0 (ND2): with a Steam Regulator aboard a row of five or
 * more also has a cell for the reactor; in a row of four it takes turns with the ship's state and stays while it is in trouble. The globe is turned like the planet outside, so the side seen on
 * it is the side seen through the window, and a spark marks the ship beside it.
 */
public final class ConsoleRenderer implements BlockEntityRenderer<ConsoleBlockEntity> {
    private static final float TOP = 0.677F;
    private static final float BOTTOM = 0.030F;
    private static final float TITLE = 0.640F;
    private static final float Z = 0.008F;
    private static final double TEXT_TO = 18.0;
    private static final float BANK_VIEW = (float) (Math.PI / 4);   // the horizon's rim is this far from the middle
    private static final int WHITE = 0xFFD8F4FF;
    private static final int CYAN = 0xFF8FD8EE;
    private static final int DIM = 0xFF5F93A8;
    private static final int AMBER = 0xFFFFC36B;
    private static final int GREEN = 0xFF8CF5B4;
    private static final int RED = 0xFFFF8A72;
    private static boolean broken;

    private static final class View {
        int width;
        long checked = Long.MIN_VALUE;
        final ShipTrack track = new ShipTrack();
    }

    public ConsoleRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** 2.14.0 (bug sweep V8): one block draws the whole row; with its own 16-block section out of view the picture went away. */
    @Override
    public boolean m_5932_(ConsoleBlockEntity be) {
        return true;
    }

    @Override
    public int m_142163_() {
        return 48;
    }

    @Override
    public void m_6922_(ConsoleBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (broken || !(be.m_58904_() instanceof ClientLevel level) || !be.m_58900_().m_60713_(Bridge.BLOCK.get())) {
            return;
        }
        long t0 = System.nanoTime();
        try {
            draw(be, level, partial, StarMapRenderer.copy(pose), buffers);
        } catch (RuntimeException e) {
            broken = true;
            LogManager.getLogger("Bons Space Program").error("Bons Space Program [bridge]: the console display failed and stays off until the next start", e);
        }
        if (be.view instanceof View v && v.width > 0) {
            BridgeCost.console(System.nanoTime() - t0);
        }
    }

    private static void draw(ConsoleBlockEntity be, ClientLevel level, float partial, PoseStack pose, MultiBufferSource buffers) {
        View view = be.view instanceof View v ? v : new View();
        be.view = view;
        BlockPos pos = be.m_58899_();
        long now = level.m_46467_();
        if (view.checked == Long.MIN_VALUE || now - view.checked >= 20 || now < view.checked) {
            view.width = ConsoleBlockEntity.width(level, pos, be.m_58900_());
            view.checked = now;
        }
        if (view.width == 0) {
            return;
        }
        ShipTrack track = view.track;
        track.update(level, pos, 0.5, 0.9, 0.5, partial);   // also when nobody looks, or the speed would start at nothing
        if (StarMapRenderer.behind(pose, 0.5F, 1F, 0.5F, view.width + 1.5F)) {
            return;
        }
        Direction facing = be.m_58900_().m_61143_(Bridge.FACING);
        WorldInfo info = track.info;
        ResourceKey<Level> space = info.hasPlanets() ? level.m_46472_() : info.upper();
        StarChart chart = StarChart.of(level, space);
        Body here = chart == null || info.hasPlanets() ? null : chart.world(level.m_46472_());
        Body target = SystemMap.target(chart, track, here);
        Body nearest = here != null ? here : chart == null ? null : chart.nearest(track.pos);

        float yaw = (float) Math.toRadians(180F - facing.m_122435_());
        // the globe over the first console, in the ship's own axes
        Vector3f over = new Quaternionf().rotationY(yaw).transform(new Vector3f(0F, 0F, 0.12F));
        pose.m_85836_();
        pose.m_252880_(0.5F + over.x, 1.40F, 0.5F + over.z);
        Holo g = new Holo(pose, buffers);
        double far = g.cam.length();
        if (nearest != null) {
            globe(g, nearest, chart, track, here != null, far);
        }
        g.finish();
        pose.m_85849_();

        // the screen: x to the crew's right, y up the slope, z out of the glass
        pose.m_252880_(0.5F, 0F, 0.5F);
        pose.m_252781_(new Quaternionf().rotationY(yaw));
        pose.m_252880_(0.5F, 0.5F, 1F / 16F - 0.5F);
        pose.m_252781_(new Quaternionf().rotationY((float) Math.PI).rotateX((float) (-Math.PI / 4)));
        Holo h = new Holo(pose, buffers);
        if (h.cam.z < 0.02F) {
            return;
        }
        int width = view.width;
        boolean text = far < TEXT_TO + width;
        frame(h, width);
        first(h, text, track, info, nearest, here != null);
        if (width >= 2) {
            horizon(h, 1F, text, track, facing, nearest, here != null);
        }
        if (width >= 3) {
            int status = width >= ConsoleBlockEntity.STATUS_FROM ? 1 : 0;
            ReactorReading reactor = status == 1 && be.status().m_128441_("reactor") ? ReactorReading.of(be.status().m_128469_("reactor")) : null;
            int own = reactor != null && width > ConsoleBlockEntity.STATUS_FROM ? 1 : 0;
            route(h, 2F, width - status - own, text, chart, track, here, target, far);
            if (own == 1 && text) {
                reactor(h, width - 2F, width - 1F, reactor, now);
            }
            if (status == 1 && text) {
                if (reactor != null && own == 0 && (reactor.has(ReactorReading.ALARM) || now / 100 % 2 == 1)) {
                    reactor(h, width - 1F, width, reactor, now);
                } else {
                    status(h, width - 1F, width, track, info, nearest, here != null, be.status());
                }
            }
        }
        h.finish();
    }

    private static void frame(Holo h, int width) {
        float x0 = 0.035F;
        float x1 = width - 0.035F;
        float w = 0.006F;
        h.line(x0, BOTTOM, x1, BOTTOM, Z, w, 0.10F, 0.36F, 0.47F);
        h.line(x0, TOP, x1, TOP, Z, w, 0.10F, 0.36F, 0.47F);
        h.line(x0, BOTTOM, x0, TOP, Z, w, 0.10F, 0.36F, 0.47F);
        h.line(x1, BOTTOM, x1, TOP, Z, w, 0.10F, 0.36F, 0.47F);
        // a breath of light under everything, so the glass reads as lit
        h.rect(x0, BOTTOM, x1, TOP, Z * 0.5F, 0.004F, 0.020F, 0.030F);
        for (int i = 1; i < width; i++) {
            h.line(i, BOTTOM + 0.05F, i, TOP - 0.05F, Z, w * 0.7F, 0.05F, 0.18F, 0.24F);
        }
    }

    // ---- the globe

    private static void globe(Holo h, Body b, StarChart chart, ShipTrack track, boolean ground, double far) {
        float r = 0.235F;
        Quaternionf turn = new Quaternionf(track.rot).conjugate();
        Quaternionf own = new Quaternionf(turn);
        if (ground) {
            own.rotateY((float) (track.time * 0.0016 % (Math.PI * 2)));
        } else {
            own.mul(b.turn);
        }
        if (b.texture != null) {
            h.body(0F, 0F, 0F, r, own);
        }
        int parts = 14;
        float drop = 0.385F;
        for (int i = 0; i < parts; i++) {
            double a = Math.PI * 2 * i / parts;
            double c = Math.PI * 2 * (i + 1) / parts;
            float ca = (float) Math.cos(a);
            float sa = (float) Math.sin(a);
            float cc = (float) Math.cos(c);
            float sc = (float) Math.sin(c);
            h.blend(cc * 0.05F, -drop, sc * 0.05F, ca * 0.05F, -drop, sa * 0.05F, 0.05F, 0.17F, 0.22F,
                    ca * 0.19F, -0.13F, sa * 0.19F, cc * 0.19F, -0.13F, sc * 0.19F, 0F, 0.01F, 0.015F);
        }
        h.glow(0F, 0F, 0F, r * 1.75F, 0.05F, 0.13F, 0.19F);
        Vector3f sun = null;
        Body star = chart.lightOf(b.at);
        if (star != null) {
            sun = turn.transform(new Vector3f((float) (star.at.x - b.at.x), (float) (star.at.y - b.at.y), (float) (star.at.z - b.at.z))).normalize();
        }
        if (b.texture != null) {
            h.globe(b.texture, 0F, 0F, 0F, r, own, sun);
        }
        if (b.ring != null) {
            h.planetRing(b.ring, 0F, 0F, 0F, r, r * b.ringIn, r * Math.min(1.9F, b.ringOut), own, 0.9F, 40);
        }
        if (ground || !track.onShip) {
            return;
        }
        // the ship: on its side of the globe, higher the farther it is
        Vector3d off = new Vector3d(track.pos).sub(b.at);
        double d = Math.max(1.0, off.length());
        float out = r * (1.06F + 0.55F * (float) Math.min(1.0, Math.max(0.0, d - b.size / 2) / (b.size * 2)));
        Vector3f p = turn.transform(new Vector3f((float) (off.x / d), (float) (off.y / d), (float) (off.z / d)));
        h.ribbon(p.x * r, p.y * r, p.z * r, p.x * out, p.y * out, p.z * out, 0.006F, 0.35F, 0.20F, 0.05F, 0.9F, 0.55F, 0.16F);
        float beat = 0.5F + 0.5F * (float) Math.sin(track.time * 0.25);
        h.glow(p.x * out, p.y * out, p.z * out, 0.030F + 0.010F * beat, 1F, 0.58F, 0.16F);
        h.glow(p.x * out, p.y * out, p.z * out, 0.013F, 1F, 1F, 0.9F);
    }

    // ---- cell one: where

    private static void first(Holo h, boolean text, ShipTrack track, WorldInfo info, Body b, boolean ground) {
        if (!text) {
            return;
        }
        h.text(SystemMap.say(ground ? "bsp.console.below" : "bsp.console.nearest"), 0.08F, TITLE, Z, 0.0042F, DIM, 0F);
        if (b == null) {
            h.fitted(SystemMap.say("bsp.console.no_chart"), 0.5F, 0.44F, Z, 0.0065F, 0.86F, CYAN, 0.5F);
            h.fitted(SystemMap.say("bsp.console.height", height(track)), 0.5F, 0.31F, Z, 0.0065F, 0.86F, WHITE, 0.5F);
        } else {
            h.fitted(b.name, 0.5F, 0.505F, Z, 0.0115F, 0.86F, WHITE, 0.5F);
            h.fitted(ground ? SystemMap.say("bsp.console.height", height(track))
                    : SystemMap.say("bsp.console.surface", SystemMap.distance(SystemMap.surface(b, track))), 0.5F, 0.375F, Z, 0.0068F, 0.86F, CYAN, 0.5F);
            if (ground && info.upper() != null && info.atmosphereY() > 0.0) {
                double left = info.atmosphereY() - 10.0 - track.pos.y;
                h.fitted(left > 0 ? SystemMap.say("bsp.console.to_space", SystemMap.distance(left)) : SystemMap.say("bsp.console.leaving"), 0.5F, 0.285F, Z,
                        0.0056F, 0.86F, AMBER, 0.5F);
            } else if (!ground) {
                double eta = SystemMap.seconds(b, track);
                h.fitted(eta < 0 ? SystemMap.say("bsp.console.holding") : SystemMap.say("bsp.console.eta", SystemMap.clock(eta)), 0.5F, 0.285F, Z, 0.0056F,
                        0.86F, AMBER, 0.5F);
            }
        }
        if (track.onShip) {
            h.fitted(SystemMap.say("bsp.console.speed", speed(track.speed())), 0.5F, 0.165F, Z, 0.0068F, 0.86F, WHITE, 0.5F);
        } else {
            h.fitted(SystemMap.say("bsp.console.no_ship"), 0.5F, 0.165F, Z, 0.0050F, 0.88F, DIM, 0.5F);
        }
        h.line(0.12F, 0.105F, 0.88F, 0.105F, Z, 0.004F, 0.05F, 0.18F, 0.24F);
        float part = (float) Math.min(1.0, Math.log1p(track.speed()) / Math.log1p(400.0));
        h.line(0.12F, 0.105F, 0.12F + 0.76F * part, 0.105F, Z * 1.2F, 0.012F, 0.75F, 0.45F, 0.12F);
    }

    private static String height(ShipTrack track) {
        return String.format(Locale.ROOT, "%,d", Math.round(track.pos.y));
    }

    private static String speed(double v) {
        return String.format(Locale.ROOT, v < 10 ? "%.1f" : "%,.0f", v);
    }

    // ---- cell two: attitude

    private static void horizon(Holo h, float x0, boolean text, ShipTrack track, Direction facing, Body b, boolean ground) {
        float cx = x0 + 0.5F;
        float cy = 0.345F;
        float big = 0.235F;
        Vector3d fwd = new Vector3d(-facing.m_122429_(), 0, -facing.m_122431_());
        Direction rightSide = ConsoleBlockEntity.right(facing);
        Vector3d right = new Vector3d(rightSide.m_122429_(), 0, rightSide.m_122431_());
        // up: away from the ground; in space away from the planet the ship is close to
        Vector3d up = new Vector3d(0, 1, 0);
        if (!ground && b != null && SystemMap.surface(b, track) < b.size * 4) {
            up.set(track.pos).sub(b.at).normalize();
        }
        track.rot.transformInverse(up);
        double pitch = Math.asin(Math.max(-1.0, Math.min(1.0, fwd.dot(up))));
        double ux = right.dot(up);
        double uy = up.y;
        double n = Math.hypot(ux, uy);
        if (n < 1.0E-3) {
            ux = 0;
            uy = 1;
        } else {
            ux /= n;
            uy /= n;
        }
        float vx = (float) ux;
        float vy = (float) uy;
        float rim = big;
        float level = (float) Math.max(-rim, Math.min(rim, -pitch / BANK_VIEW * rim));
        band(h, cx, cy, rim, vx, vy, -rim, level, 0.17F, 0.085F, 0.025F, 0.30F, 0.15F, 0.045F);
        band(h, cx, cy, rim, vx, vy, level, rim, 0.035F, 0.15F, 0.27F, 0.012F, 0.05F, 0.12F);
        if (Math.abs(level) < rim * 0.995F) {
            across(h, cx, cy, vx, vy, level, (float) Math.sqrt(rim * rim - level * level), 0.007F, 0.85F, 0.95F, 1F);
        }
        for (int d = -80; d <= 80; d += 10) {
            float at = (float) ((Math.toRadians(d) - pitch) / BANK_VIEW) * rim;
            if (d == 0 || Math.abs(at) > rim * 0.86F) {
                continue;
            }
            float half = Math.min(d % 30 == 0 ? 0.085F : 0.045F, (float) Math.sqrt(rim * rim - at * at) * 0.8F);
            across(h, cx, cy, vx, vy, at, half, 0.0045F, 0.35F, 0.55F, 0.62F);
        }
        h.circle(cx, cy, Z * 1.3F, rim, 0.007F, 48, 0.14F, 0.46F, 0.60F);
        for (int i = -6; i <= 6; i++) {
            double a = Math.PI / 2 + Math.toRadians(i * 10);
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            float o = rim * (i % 3 == 0 ? 1.09F : 1.05F);
            h.line(cx + c * rim, cy + s * rim, cx + c * o, cy + s * o, Z, 0.005F, 0.14F, 0.46F, 0.60F);
        }
        // the bank needle points up out of the ground
        h.line(cx + vx * rim * 0.86F, cy + vy * rim * 0.86F, cx + vx * rim * 0.98F, cy + vy * rim * 0.98F, Z * 1.6F, 0.014F, 1F, 0.68F, 0.22F);
        // the ship
        h.line(cx - 0.10F, cy, cx - 0.035F, cy, Z * 1.7F, 0.010F, 1F, 0.68F, 0.22F);
        h.line(cx + 0.035F, cy, cx + 0.10F, cy, Z * 1.7F, 0.010F, 1F, 0.68F, 0.22F);
        h.line(cx, cy - 0.006F, cx, cy + 0.006F, Z * 1.7F, 0.012F, 1F, 0.68F, 0.22F);
        course(h, cx, cy, rim, track, fwd, right);
        if (text) {
            h.text(SystemMap.say("bsp.console.attitude"), x0 + 0.08F, TITLE, Z, 0.0042F, DIM, 0F);
            Vector3d ahead = track.rot.transform(new Vector3d(fwd));
            double heading = (Math.toDegrees(Math.atan2(ahead.x, -ahead.z)) + 360.0) % 360.0;
            h.text(String.format(Locale.ROOT, "%03d\u00b0", Math.round(heading) % 360), x0 + 0.92F, TITLE, Z, 0.0052F, WHITE, 1F);
            h.fitted(SystemMap.say("bsp.console.pitch", Math.round(Math.toDegrees(pitch))), x0 + 0.07F, 0.070F, Z, 0.0044F, 0.40F, CYAN, 0F);
            h.fitted(SystemMap.say("bsp.console.bank", Math.round(Math.toDegrees(Math.atan2(-vx, vy)))), x0 + 0.93F, 0.070F, Z, 0.0044F, 0.40F, CYAN, 1F);
        }
    }

    /** The part of the disc between two heights along (ux, uy), coloured from the first height to the second. */
    private static void band(Holo h, float cx, float cy, float rim, float ux, float uy, float from, float to,
                             float r, float g, float b, float r2, float g2, float b2) {
        if (to - from < 1.0E-4F) {
            return;
        }
        int parts = 12;
        float hx = uy;
        float hy = -ux;
        for (int i = 0; i < parts; i++) {
            float k0 = (float) i / parts;
            float k1 = (float) (i + 1) / parts;
            float a = from + (to - from) * k0;
            float c = from + (to - from) * k1;
            float wa = (float) Math.sqrt(Math.max(0F, rim * rim - a * a));
            float wc = (float) Math.sqrt(Math.max(0F, rim * rim - c * c));
            h.blend(cx + ux * a - hx * wa, cy + uy * a - hy * wa, Z, cx + ux * a + hx * wa, cy + uy * a + hy * wa, Z,
                    r + (r2 - r) * k0, g + (g2 - g) * k0, b + (b2 - b) * k0,
                    cx + ux * c + hx * wc, cy + uy * c + hy * wc, Z, cx + ux * c - hx * wc, cy + uy * c - hy * wc, Z,
                    r + (r2 - r) * k1, g + (g2 - g) * k1, b + (b2 - b) * k1);
        }
    }

    /** A line across the disc at one height along (ux, uy). */
    private static void across(Holo h, float cx, float cy, float ux, float uy, float at, float half, float w, float r, float g, float b) {
        float hx = uy * half;
        float hy = -ux * half;
        h.line(cx + ux * at - hx, cy + uy * at - hy, cx + ux * at + hx, cy + uy * at + hy, Z * 1.3F, w, r, g, b);
    }

    /** Where the ship really goes: a ring with three legs ahead, a cross when it moves backwards. */
    private static void course(Holo h, float cx, float cy, float rim, ShipTrack track, Vector3d fwd, Vector3d right) {
        if (track.speed() < 1.0) {
            return;
        }
        Vector3d v = track.rot.transformInverse(new Vector3d(track.vel)).normalize();
        boolean back = v.dot(fwd) < 0;
        if (back) {
            v.negate();
        }
        double sx = v.dot(right);
        double sy = v.y;
        double s = Math.hypot(sx, sy);
        double r = Math.min(rim * 0.93, Math.atan2(s, v.dot(fwd)) / BANK_VIEW * rim);
        float x = cx + (float) (s < 1.0E-6 ? 0 : sx / s * r);
        float y = cy + (float) (s < 1.0E-6 ? 0 : sy / s * r);
        float z = Z * 1.9F;
        float q = 0.017F;
        h.circle(x, y, z, q, 0.005F, 14, 0.45F, 1F, 0.62F);
        if (back) {
            h.line(x - q, y - q, x + q, y + q, z, 0.005F, 0.45F, 1F, 0.62F);
            h.line(x - q, y + q, x + q, y - q, z, 0.005F, 0.45F, 1F, 0.62F);
        } else {
            h.line(x, y + q, x, y + q * 2, z, 0.005F, 0.45F, 1F, 0.62F);
            h.line(x - q, y, x - q * 2, y, z, 0.005F, 0.45F, 1F, 0.62F);
            h.line(x + q, y, x + q * 2, y, z, 0.005F, 0.45F, 1F, 0.62F);
        }
    }

    // ---- cell three: the route

    private static void route(Holo h, float x0, float x1, boolean text, StarChart chart, ShipTrack track, Body here, Body target, double far) {
        if (text) {
            h.text(SystemMap.say("bsp.console.route"), x0 + 0.08F, TITLE, Z, 0.0042F, DIM, 0F);
        }
        if (chart == null) {
            if (text) {
                h.fitted(SystemMap.say("bsp.console.no_chart"), (x0 + x1) / 2, 0.36F, Z, 0.0065F, x1 - x0 - 0.14F, CYAN, 0.5F);
            }
            return;
        }
        // the world seen from above, north up: x stays, z runs down the screen, height comes out of it
        Quaternionf turn = new Quaternionf().rotationX((float) (Math.PI / 2));
        float cy = 0.340F;
        float reach = 0.240F;
        float mx = x0 + 0.325F;
        SystemMap map = new SystemMap(h, chart, track, turn, mx, cy, 0.030F, reach, here, target);
        map.flat = true;
        map.detail = far < 8 ? 1 : 0;
        map.system();
        float end = x1 - x0 > 2.5F ? x0 + 2F : x1;   // in a long row the cells after the second hold the list of distances
        float tx = mx + 0.30F;
        if (end - x0 > 1.5F) {
            float nx = mx + 0.60F + (end - x0 - 2F) * 0.35F;
            SystemMap near = new SystemMap(h, chart, track, turn, nx, cy, 0.030F, reach, here, target);
            near.flat = true;
            near.detail = map.detail;
            near.neighbourhood();
            tx = nx + 0.32F;
        }
        if (!text) {
            return;
        }
        if (end < x1) {
            distances(h, end, x1, chart, track, here, target);
        }
        float room = end - 0.05F - tx;
        Body b = here != null ? here : target;
        if (b == null) {
            return;
        }
        h.fitted(SystemMap.say(here != null ? "bsp.console.you_are" : "bsp.console.toward"), tx, 0.520F, Z, 0.0042F, room, DIM, 0F);
        h.fitted(b.name, tx, 0.450F, Z, 0.0072F, room, WHITE, 0F);
        if (here == null) {
            h.fitted(SystemMap.distance(SystemMap.surface(b, track)), tx, 0.360F, Z, 0.0056F, room, CYAN, 0F);
            double eta = SystemMap.seconds(b, track);
            h.fitted(eta < 0 ? "--:--" : SystemMap.clock(eta), tx, 0.280F, Z, 0.0060F, room, AMBER, 0F);
        }
    }

    /** How far every planet and moon is, nearest first: from the ship, or on a world from that world. */
    private static void distances(Holo h, float x0, float x1, StarChart chart, ShipTrack track, Body here, Body target) {
        h.text(SystemMap.say("bsp.console.distances"), x0 + 0.08F, TITLE, Z, 0.0042F, DIM, 0F);
        List<Body> all = new ArrayList<>();
        for (Body b : chart.bodies) {
            if (!b.star && !b.hole && b != here) {
                all.add(b);
            }
        }
        ToDoubleFunction<Body> away = b -> here == null ? SystemMap.surface(b, track) : Math.max(0.0, b.at.distance(here.at) - (b.size + here.size) / 2);
        all.sort(Comparator.comparingDouble(away));
        int rows = 6;
        int columns = Math.max(1, Math.min(Math.round(x1 - x0), (all.size() + rows - 1) / rows));
        float wide = (x1 - x0) / columns;
        for (int i = 0; i < Math.min(all.size(), rows * columns); i++) {
            Body b = all.get(i);
            float left = x0 + wide * (i / rows) + 0.08F;
            float right = x0 + wide * (i / rows + 1) - 0.08F;
            float y = 0.548F - 0.086F * (i % rows);
            h.fitted(b.name, left, y, Z, 0.0050F, (right - left) * 0.52F, b == target ? AMBER : CYAN, 0F);
            h.fitted(SystemMap.distance(away.applyAsDouble(b)), right, y, Z, 0.0050F, (right - left) * 0.44F, b == target ? AMBER : WHITE, 1F);
            h.line(left, y - 0.038F, right, y - 0.038F, Z, 0.003F, 0.04F, 0.13F, 0.17F);
        }
    }

    // ---- the last cell: the ship

    private static void status(Holo h, float x0, float x1, ShipTrack track, WorldInfo info, Body b, boolean ground, CompoundTag s) {
        h.text(SystemMap.say("bsp.console.ship"), x0 + 0.08F, TITLE, Z, 0.0042F, DIM, 0F);
        float y = 0.540F;
        y = row(h, x0, x1, y, "bsp.console.row.speed", speed(track.speed()) + " m/s", WHITE);
        double climb = track.vel.y;
        if (!ground && b != null) {
            climb = track.vel.dot(new Vector3d(track.pos).sub(b.at).normalize());
        }
        y = row(h, x0, x1, y, "bsp.console.row.climb", (climb > 0.05 ? "+" : "") + String.format(Locale.ROOT, "%.1f", Math.abs(climb) < 0.05 ? 0.0 : climb),
                climb < -25 ? RED : WHITE);
        y = row(h, x0, x1, y, "bsp.console.row.gravity", String.format(Locale.ROOT, "%.2f g", info.gravity()), WHITE);
        if (s.m_128441_("fits")) {
            boolean fits = s.m_128471_("fits");
            y = row(h, x0, x1, y, "bsp.console.row.hull", SystemMap.say(fits ? "bsp.console.fits" : "bsp.console.too_tall"), fits ? GREEN : RED);
            int crew = s.m_128451_("crew");
            int safe = s.m_128451_("safe");
            row(h, x0, x1, y, "bsp.console.row.air", crew == 0 ? "-" : safe + " / " + crew, crew == 0 ? DIM : safe == crew ? GREEN : RED);
        } else {
            row(h, x0, x1, y, "bsp.console.row.hull", track.onShip ? "-" : SystemMap.say("bsp.console.none"), DIM);
        }
    }

    /** 2.15.0 (ND2): the reactor: how hot, how much it burns, its water, its waste and for how long the fuel lasts. */
    private static void reactor(Holo h, float x0, float x1, ReactorReading v, long now) {
        boolean alarm = v.has(ReactorReading.ALARM);
        boolean run = v.has(ReactorReading.RUNNING);
        h.text(SystemMap.say("bsp.console.reactor"), x0 + 0.08F, TITLE, Z, 0.0042F, DIM, 0F);
        if (v.has(ReactorReading.UNFORMED)) {
            h.fitted(SystemMap.say("bsp.console.reactor.none"), (x0 + x1) / 2, 0.36F, Z, 0.0060F, x1 - x0 - 0.14F, DIM, 0.5F);
            return;
        }
        if (!alarm || now / 10 % 2 == 0) {
            h.fitted(SystemMap.say(alarm ? "bsp.console.reactor.alarm" : run ? "bsp.console.reactor.runs" : "bsp.console.reactor.stopped"), x1 - 0.08F, TITLE, Z,
                    0.0046F, 0.44F, alarm ? RED : run ? GREEN : DIM, 1F);
        }
        float y = 0.540F;
        boolean fusion = v.has(ReactorReading.FUSION);   // 2.17.0 (EN9): millions of kelvin are as they should be there, and it leaves no waste
        if (!fusion) {
            y = row(h, x0, x1, y, "bsp.console.row.core", Math.round(v.kelvin()) + " K", v.kelvin() >= ReactorReading.HOT ? RED : v.kelvin() >= 800.0F ? AMBER : WHITE);
        }
        y = row(h, x0, x1, y, "bsp.console.row.burn", SteamRegulatorBlockEntity.rate(v.burn()) + " mB/t", run ? WHITE : DIM);
        if (v.water() >= 0.0F) {
            y = row(h, x0, x1, y, "bsp.console.row.water", Math.round(v.water() * 100.0F) + " %",
                    v.water() < ReactorReading.WATER_ALARM ? RED : v.water() < ReactorReading.WATER_CAUTION ? AMBER : WHITE);
        }
        if (!fusion) {
            y = row(h, x0, x1, y, "bsp.console.row.waste", Math.round(v.waste() * 100.0F) + " %",
                    v.waste() >= ReactorReading.WASTE_ALARM ? RED : v.waste() >= ReactorReading.WASTE_CAUTION ? AMBER : WHITE);
        }
        boolean low = run && (v.fuel() <= 0.0F || v.hours() >= 0.0F && v.hours() < ReactorReading.HOURS_CAUTION);
        row(h, x0, x1, y, "bsp.console.row.fuel", SteamRegulatorBlockEntity.fuel(v).getString(), low ? AMBER : WHITE);
    }

    private static float row(Holo h, float x0, float x1, float y, String key, String value, int colour) {
        h.fitted(SystemMap.say(key), x0 + 0.08F, y, Z, 0.0050F, 0.42F, CYAN, 0F);
        h.fitted(value, x1 - 0.08F, y, Z, 0.0060F, 0.40F, colour, 1F);
        h.line(x0 + 0.08F, y - 0.045F, x1 - 0.08F, y - 0.045F, Z, 0.003F, 0.04F, 0.13F, 0.17F);
        return y - 0.105F;
    }
}
