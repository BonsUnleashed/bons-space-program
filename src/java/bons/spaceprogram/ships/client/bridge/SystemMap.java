package bons.spaceprogram.ships.client.bridge;

import bons.spaceprogram.frontier.FrontierConfig;
import bons.spaceprogram.frontier.bearing.Plot;
import bons.spaceprogram.frontier.client.ScopeScreen;
import bons.spaceprogram.ships.client.bridge.StarChart.Body;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * 2.8.10 (B8): draws a star system (or one planet with its moons) with a ship in it, as a disc of radius {@code reach}
 * around the origin of a {@link Holo} frame. The table and the console's route cell are both this picture; {@code turn}
 * takes the world's axes into the frame (level with the table; tipped up to face the crew on the console).
 */
final class SystemMap {
    private final Holo h;
    private final StarChart chart;
    private final ShipTrack track;
    private final Quaternionf turn;
    private final float ox;
    private final float oy;
    private final float oz;
    private final float reach;
    /** The body whose world this is, when not in space. */
    private final Body here;
    private final Body target;
    /** 0 far, 1, 2 near. */
    int detail = 1;
    /** Blocks per font pixel of the names; 0 = no names. */
    float names;
    /** The console's map lies on its screen: nothing may sink into it. */
    boolean flat;
    private final Vector3d t = new Vector3d();
    private final Vector3f f = new Vector3f();
    /** 2.19.0 (DS6): the names written so far, as boxes on the screen like in {@link #names}. */
    private final List<float[]> taken = new ArrayList<>();

    SystemMap(Holo h, StarChart chart, ShipTrack track, Quaternionf turn, float ox, float oy, float oz, float reach, Body here, Body target) {
        this.h = h;
        this.chart = chart;
        this.track = track;
        this.turn = turn;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.reach = reach;
        this.here = here;
        this.target = target;
    }

    /** Where the ship is heading: the planet its course meets, else the nearest one. Null on a planet. */
    static Body target(StarChart chart, ShipTrack track, Body here) {
        if (here != null || chart == null) {
            return null;
        }
        double v = track.vel.length();
        Body best = null;
        if (v > 1.5) {
            double least = Double.POSITIVE_INFINITY;
            for (Body b : chart.bodies) {
                if (b.star || b.hole) {
                    continue;
                }
                Vector3d to = new Vector3d(b.at).sub(track.pos);
                double d = to.length();
                double cos = to.dot(track.vel) / Math.max(1.0E-6, d * v);
                double miss = d * Math.sqrt(Math.max(0.0, 1.0 - cos * cos));
                double score = miss / b.size + d / 200000.0;
                if (cos > 0.0 && (miss < b.size * 1.2 || cos > 0.985) && score < least) {
                    least = score;
                    best = b;
                }
            }
        }
        return best != null ? best : chart.nearest(track.pos);
    }

    static double surface(Body b, ShipTrack track) {
        return Math.max(0.0, b.at.distance(track.pos) - b.size / 2);
    }

    /** Seconds until the ship reaches a body at its present speed; -1 when it is not getting closer. */
    static double seconds(Body b, ShipTrack track) {
        Vector3d to = new Vector3d(b.at).sub(track.pos);
        double closing = to.dot(track.vel) / Math.max(1.0, to.length());
        return closing < 0.5 ? -1.0 : surface(b, track) / closing;
    }

    static String distance(double blocks) {
        return blocks < 10000 ? String.format(Locale.ROOT, "%,d m", Math.round(blocks)) : String.format(Locale.ROOT, "%,.1f km", blocks / 1000);
    }

    static String clock(double seconds) {
        long s = Math.round(seconds);
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    /** A place on the unit map -> the frame. */
    private Vector3f frame(Vector3d p, Vector3f out) {
        out.set((float) p.x, flat ? 0F : (float) p.y, (float) p.z);
        turn.transform(out);
        return out.mul(reach).add(ox, oy, oz);
    }

    private float pulse(double period) {
        return 0.5F + 0.5F * (float) Math.sin(track.time / 20.0 * Math.PI * 2 / period);
    }

    // ---- the whole system

    void system() {
        Vector3f ax = turn.transform(new Vector3f(1F, 0F, 0F));
        Vector3f az = turn.transform(new Vector3f(0F, 0F, 1F));
        float w = flat ? reach * 0.012F : reach * 0.007F;
        int parts = detail == 0 ? 32 : 64;
        if (!flat) {   // on the console's dark glass there is nothing behind them
            for (Body b : chart.bodies) {
                if (b.texture != null && !b.star || b.hole) {
                    frame(chart.place(b, t), f);
                    h.body(f.x, f.y, f.z, StarChart.drawn(b) * reach * (b.hole ? 0.92F : 1F), own(b));
                }
            }
        }
        for (Body b : chart.bodies) {
            if (b.star || b.hole) {
                continue;
            }
            float on = b == target || b == here ? 1.9F : 1F;
            if (b.parent != null) {
                h.ring(frame(chart.place(b.parent, t), new Vector3f()), ax, az, (float) StarChart.orbit(b) * reach, w * 0.7F, parts / 2,
                        0.07F * on, 0.20F * on, 0.26F * on);
            } else if (chart.oneStar) {
                h.ring(new Vector3f(ox, oy, oz), ax, az, (float) chart.shown(b.at) * reach, w, parts, 0.06F * on, 0.20F * on, 0.27F * on);
            }
        }
        for (Body b : chart.bodies) {
            if (b.star) {
                frame(chart.place(b, t), f);
                float r = StarChart.drawn(b) * reach;
                float beat = 0.94F + 0.06F * pulse(3.1);
                h.glow(f.x, f.y, f.z, r * 3.2F, b.r * 0.30F * beat, b.g * 0.30F * beat, b.b * 0.30F * beat);
                h.glow(f.x, f.y, f.z, r * 1.7F, b.r * 0.75F, b.g * 0.75F, b.b * 0.75F);
                h.glow(f.x, f.y, f.z, r, 1F, 1F, 1F);
            } else if (b.hole) {
                frame(chart.place(b, t), f);
                float r = StarChart.drawn(b) * reach;
                h.ring(new Vector3f(f), h.right, h.up, r, r * 0.22F, 28, 1F, 0.78F, 0.50F);
                h.ring(new Vector3f(f), ax, az, r * 1.7F, r * 0.45F, 32, 0.55F, 0.26F, 0.08F);
                h.ring(new Vector3f(f), ax, az, r * 2.3F, r * 0.35F, 32, 0.30F, 0.11F, 0.03F);
            }
        }
        for (Body b : chart.bodies) {
            if (!b.star && !b.hole) {
                planet(b, frame(chart.place(b, t), f), StarChart.drawn(b) * reach);
            }
        }
        if (names > 0F) {
            names();
        }
        if (here != null) {
            hereRing(frame(chart.place(here, t), f), StarChart.drawn(here) * reach);
            return;
        }
        Vector3f ship = frame(shipAt(track.pos, t), new Vector3f());
        trail();
        if (target != null) {
            course(ship, frame(chart.place(target, t), f), StarChart.drawn(target) * reach);
        }
        bearings(p -> shipAt(p, new Vector3d()));   // 2.19.0 (DS6)
        spark(ship);
    }

    /**
     * 2.19.0 (DS6): the lines of the bearing scope, each from where it was taken out to as far as a scope hears, laid through
     * the map like the ship's own way; a mark where the lines to one signal cross. {@code place}: the world -> the unit map.
     */
    private void bearings(UnaryOperator<Vector3d> place) {
        if (track.plot == null) {
            return;
        }
        int parts = detail == 0 ? 6 : 14;
        double most = FrontierConfig.range();
        for (Plot.Line l : track.plot.lines(track.space)) {
            int c = ScopeScreen.colour(l.kind());
            Vector3d way = l.way();
            Vector3f last = null;
            for (int i = 0; i <= parts; i++) {
                Vector3d p = place.apply(new Vector3d(way).mul(most * i * i / (parts * parts)).add(l.x(), l.y(), l.z()));
                if (p.length() > 1.05) {
                    last = null;
                    continue;
                }
                Vector3f q = frame(p, new Vector3f());
                if (last != null) {
                    float light = 0.0030F * (1F - (i - 1F) / parts);
                    h.ribbon(last.x, last.y, last.z, q.x, q.y, q.z, reach * 0.008F, light * (c >> 16 & 255), light * (c >> 8 & 255), light * (c & 255));
                }
                last = q;
            }
        }
        for (Plot.Fix x : track.plot.fixes(track.space)) {
            Vector3d p = place.apply(new Vector3d(x.x(), x.y(), x.z()));
            if (p.length() > 1.05) {
                continue;
            }
            int c = ScopeScreen.colour(x.kind());
            Vector3f q = frame(p, new Vector3f());
            float light = 0.0028F + 0.0011F * pulse(2.0);
            h.glow(q.x, q.y, q.z, reach * 0.050F, light * (c >> 16 & 255), light * (c >> 8 & 255), light * (c & 255));
            h.glow(q.x, q.y, q.z, reach * 0.018F, 1F, 1F, 1F);
            if (names > 0F) {
                markName(ScopeScreen.name(x.kind(), x.number()).getString(), q, names * 0.8F, c);
            }
        }
    }

    /** Below the mark, above it, or line by line further down: on the map of a whole system the marks lie close together. */
    private void markName(String text, Vector3f mark, float s, int colour) {
        float off = reach * 0.03F + s * 7F;
        for (int i = 0; i < 9; i++) {
            Vector3f at = new Vector3f(h.up).mul(i == 1 ? off : -off - s * 10F * Math.max(0, i - 1)).add(mark);
            float[] box = box(at, text, s);
            if (box == null) {
                return;
            }
            boolean free = true;
            for (int k = 0; k < taken.size() && free; k++) {
                free = apart(box, taken.get(k));
            }
            if (free) {
                taken.add(box);
                h.label(text, at.x, at.y, at.z, s, colour);
                return;
            }
        }
    }

    /** A name as the camera sees it: middle x, middle y, half width, half height; null behind the camera. */
    private float[] box(Vector3f at, String text, float s) {
        Vector3f v = new Vector3f(at).sub(h.cam);
        float depth = -v.dot(new Vector3f(h.right).cross(h.up));
        return depth < 0.05F ? null : new float[] {v.dot(h.right) / depth, v.dot(h.up) / depth, Holo.width(text) * s / 2F / depth, s * 5F / depth};
    }

    /**
     * Where to draw a ship. Planets are drawn far larger than they are and moons stand off, so close to one the ship is
     * placed around the drawn body, and far from all at its own place, sliding from one to the other.
     */
    private Vector3d shipAt(Vector3d pos, Vector3d out) {
        chart.place(pos, out);
        Body n = chart.nearest(pos);
        if (n == null) {
            return out;
        }
        Vector3d body = new Vector3d();
        Vector3d off = new Vector3d();
        Body root = n.parent == null ? n : n.parent;
        double moonAt = 0.0;
        double moonShown = 0.0;
        for (Body b : chart.bodies) {
            if (b.parent == root && b.at.distance(root.at) > moonAt) {
                moonAt = b.at.distance(root.at);
                moonShown = StarChart.orbit(b);
            }
        }
        if (moonAt > 0.0) {
            chart.place(root, body);
            double d = Math.max(1.0E-3, off.set(pos).sub(root.at).length());
            body.add(off.mul(moonShown / moonAt).rotateY(-root.moonTurn));
            body.lerp(out, smooth(1.3 * moonAt, 3.5 * moonAt, d), out);
        }
        chart.place(n, body);
        double d = Math.max(1.0E-3, off.set(pos).sub(n.at).length());
        double radii = d / (n.size / 2);
        body.add(off.div(d).mul(StarChart.drawn(n) * (1.15 + 0.12 * Math.min(8.0, radii))));
        return body.lerp(out, smooth(2.5, 9.0, radii), out);
    }

    private static double smooth(double a, double b, double x) {
        double k = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return k * k * (3 - 2 * k);
    }

    // ---- one planet and its moons, to scale

    void neighbourhood() {
        Body n = here != null ? here : chart.nearest(track.pos);
        if (n == null) {
            system();
            return;
        }
        Body root = n.parent == null ? n : n.parent;
        double range = root.size * 3;
        for (Body b : chart.bodies) {
            if (b.parent == root) {
                range = Math.max(range, b.at.distance(root.at) * 1.35);
            }
        }
        double k = 1.0 / range;
        Vector3f ax = turn.transform(new Vector3f(1F, 0F, 0F));
        Vector3f az = turn.transform(new Vector3f(0F, 0F, 1F));
        Vector3f middle = new Vector3f(ox, oy, oz);
        int parts = detail == 0 ? 32 : 64;
        for (Body b : chart.bodies) {
            if (!flat && (b == root || b.parent == root) && b.texture != null) {
                frame(t.set(b.at).sub(root.at).mul(k), f);
                h.body(f.x, f.y, f.z, radius(b, root, k), own(b));
            }
        }
        for (int i = 1; i <= 3; i++) {
            h.ring(middle, ax, az, reach * i / 3F, reach * (flat ? 0.010F : 0.006F), parts, 0.06F, 0.20F, 0.27F);
            if (names > 0F) {
                f.set(ax).mul(reach * i / 3F * 0.7071F).add(az.x * reach * i / 3F * 0.7071F, az.y * reach * i / 3F * 0.7071F, az.z * reach * i / 3F * 0.7071F)
                        .add(middle);
                h.label(distance(range * i / 3), f.x, f.y + names * 6, f.z, names * 0.8F, 0xFF5F93A8);
            }
        }
        for (Body b : chart.bodies) {
            if (b != root && b.parent != root) {
                continue;
            }
            t.set(b.at).sub(root.at).mul(k);
            if (b != root) {
                h.ring(middle, ax, az, (float) Math.hypot(t.x, t.z) * reach, reach * 0.005F, parts, 0.05F, 0.15F, 0.20F);
            }
            float r = radius(b, root, k);
            frame(t, f);
            planet(b, f, r);
            if (names > 0F) {
                name(b, f, r * (b.ring != null ? 1.4F : 1F));
            }
            if (b == here) {
                hereRing(f, r);
            }
        }
        if (here != null) {
            return;
        }
        t.set(track.pos).sub(root.at).mul(k);
        double d = t.length();
        double least = Math.max(0.07, root.size / 2 * k) * 1.12;
        if (d > 1.03) {
            t.mul(1.03 / d);
        } else if (d < least && d > 1.0E-4) {
            t.mul(least / d);
        }
        Vector3f ship = frame(t, new Vector3f());
        Vector3d ahead = new Vector3d(track.vel).mul(15 * k);
        double a = ahead.length();
        if (a > 0.01) {
            ahead.mul(Math.min(1.0, 0.45 / a)).add(t);
            Vector3f tip = frame(ahead, new Vector3f());
            h.ribbon(ship.x, ship.y, ship.z, tip.x, tip.y, tip.z, reach * 0.014F, 1F, 0.62F, 0.18F, 0.12F, 0.06F, 0F);
        }
        bearings(p -> p.sub(root.at).mul(k));   // 2.19.0 (DS6)
        spark(ship);
    }

    // ---- parts

    /** From a body's own axes to the frame. */
    private Quaternionf own(Body b) {
        return new Quaternionf(turn).mul(b.turn);
    }

    /** How large a planet or moon is drawn in its neighbourhood, where one unit of the map is 1 / k blocks. */
    private float radius(Body b, Body root, double k) {
        return Math.max(b == root ? 0.07F : 0.035F, (float) (b.size / 2 * k)) * reach;
    }

    private void planet(Body b, Vector3f at, float r) {
        float x = at.x;
        float y = at.y;
        float z = at.z;
        Quaternionf own = own(b);
        Body star = chart.lightOf(b.at);
        Vector3f sun = null;
        if (star != null && !flat) {
            sun = turn.transform(new Vector3f((float) (star.at.x - b.at.x), 0F, (float) (star.at.z - b.at.z)));
            sun = sun.lengthSquared() < 1.0E-6F ? null : sun.normalize();
        }
        if (b.texture != null) {
            h.globe(b.texture, x, y, z, r, own, sun);
        }
        if (b.ring != null && b.ringOut > 0F) {
            h.planetRing(b.ring, x, y, z, r, r * b.ringIn, r * b.ringOut, own, 0.9F, detail == 0 ? 16 : 32);
        }
    }

    /**
     * The names of the system's bodies, each on the first free side of its body (below, above, right, left) as the camera
     * sees them: the place one is at and where one goes first, then the star, then the largest. A name without a free side is
     * left out until the viewer moves, except the first two.
     */
    private void names() {
        List<Body> all = new ArrayList<>(chart.bodies);
        all.sort(Comparator.comparingDouble((Body b) -> b == here || b == target ? -2.0 : b.star || b.hole ? -1.0 : 1.0 / (1.0 + b.size)));
        Vector3f back = new Vector3f(h.right).cross(h.up);
        int n = all.size();
        // each body and each name as a box on the screen: middle x, middle y, half width, half height
        float[][] discs = new float[n][];
        float[][] used = new float[n][];
        int written = 0;
        for (int i = 0; i < n; i++) {
            Body b = all.get(i);
            frame(chart.place(b, t), f).sub(h.cam);
            float depth = -f.dot(back);
            if (depth > 0.05F) {
                float r = StarChart.drawn(b) * reach * (b.star ? 1.3F : 1F) / depth;
                discs[i] = new float[] {f.dot(h.right) / depth, f.dot(h.up) / depth, b.ring != null ? r * 1.5F : r, r, depth};
            }
        }
        for (int i = 0; i < n; i++) {
            Body b = all.get(i);
            boolean first = b == here || b == target;
            float[] d = discs[i];
            if (d == null || b.parent != null && !first) {
                continue;   // a moon's name only where it matters
            }
            float s = names * (b.parent != null ? 0.75F : 1F);
            float hw = Holo.width(b.name) * s / 2F / d[4];
            float hh = s * 5F / d[4];
            float[] best = null;
            for (int side = 0; side < 4 && best == null; side++) {
                float[] box = {d[0] + (side == 2 ? d[2] + hw + hh : side == 3 ? -d[2] - hw - hh : 0F),
                        d[1] + (side == 0 ? -d[3] - hh * 1.5F : side == 1 ? d[3] + hh * 1.5F : 0F), hw, hh};
                boolean free = true;
                for (int k = 0; k < written && free; k++) {
                    free = apart(box, used[k]);
                }
                for (int k = 0; k < n && free; k++) {
                    free = k == i || discs[k] == null || apart(box, discs[k]);
                }
                if (free) {
                    best = box;
                }
            }
            if (best == null) {
                if (!first) {
                    continue;
                }
                best = new float[] {d[0], d[1] + d[3] + hh * 1.5F, hw, hh};
            }
            used[written++] = best;
            taken.add(best);   // 2.19.0 (DS6)
            float x = best[0] * d[4];
            float y = best[1] * d[4];
            h.label(b.name, h.cam.x + h.right.x * x + h.up.x * y - back.x * d[4], h.cam.y + h.right.y * x + h.up.y * y - back.y * d[4],
                    h.cam.z + h.right.z * x + h.up.z * y - back.z * d[4], s, colour(b));
        }
    }

    private static boolean apart(float[] a, float[] b) {
        return Math.abs(a[0] - b[0]) > a[2] + b[2] || Math.abs(a[1] - b[1]) > a[3] + b[3];
    }

    private int colour(Body b) {
        return b == here || b == target ? 0xFFFFC36B : b.star || b.hole ? 0xFFFFE2B8 : 0xFFA9DFF2;
    }

    private void name(Body b, Vector3f at, float r) {
        float s = names * (b.parent != null ? 0.75F : 1F);
        float down = r + s * 7F;
        h.label(b.name, at.x - h.up.x * down, at.y - h.up.y * down, at.z - h.up.z * down, s, colour(b));
        float[] box = box(new Vector3f(h.up).mul(-down).add(at), b.name, s);   // 2.19.0 (DS6)
        if (box != null) {
            taken.add(box);
        }
    }

    /** Around the planet the viewer stands on. */
    private void hereRing(Vector3f at, float r) {
        float p = pulse(2.4);
        float k = 1.35F + 0.30F * p;
        float light = 1F - 0.55F * p;
        h.ring(new Vector3f(at), h.right, h.up, r * k, Math.max(reach * 0.010F, r * 0.10F), 32, light, 0.62F * light, 0.18F * light);
    }

    private void spark(Vector3f at) {
        float p = pulse(1.3);
        h.glow(at.x, at.y, at.z, reach * (0.060F + 0.020F * p), 0.9F, 0.50F, 0.14F);
        h.glow(at.x, at.y, at.z, reach * 0.026F, 1F, 1F, 0.92F);
    }

    private void trail() {
        if (track.trail.size() < 2) {
            return;
        }
        Vector3f last = null;
        int i = 0;
        int n = track.trail.size();
        for (Vector3d p : track.trail) {
            Vector3f q = frame(shipAt(p, t), new Vector3f());
            float light = 0.75F * i / n;
            if (last != null) {
                h.ribbon(last.x, last.y, last.z, q.x, q.y, q.z, reach * 0.011F, light, light * 0.55F, light * 0.18F);
            }
            last = q;
            i++;
        }
    }

    /** Dashes running from the ship to where it goes. */
    private void course(Vector3f from, Vector3f to, float r) {
        float dx = to.x - from.x;
        float dy = to.y - from.y;
        float dz = to.z - from.z;
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float end = l - r * 1.15F;
        float step = reach * 0.060F;
        if (end < step) {
            return;
        }
        float shift = track.speed() < 0.5 ? 0F : (float) (track.time / 20.0 % 1.0) * step;
        for (float a = shift; a < end && a < step * 60; a += step) {
            float b = Math.min(end, a + step * 0.45F);
            h.ribbon(from.x + dx * a / l, from.y + dy * a / l, from.z + dz * a / l, from.x + dx * b / l, from.y + dy * b / l, from.z + dz * b / l,
                    reach * 0.010F, 0.80F, 0.46F, 0.12F);
        }
    }

    static String say(String key, Object... args) {
        return Component.m_237110_(key, args).getString();
    }
}
