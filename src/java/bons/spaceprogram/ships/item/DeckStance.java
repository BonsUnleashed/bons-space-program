package bons.spaceprogram.ships.item;

import org.joml.Matrix4dc;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * 2.14.0 (bug sweep T3): somebody on the deck of a ship where nothing weighs anything. Bodies stay upright in the world
 * whichever way a ship lies, and a pull straight down holds them only while the deck lies less than 45 degrees over: from
 * there on Valkyrien Skies' contact pushes them along the deck instead of off it (measured with its own collider: at 46
 * degrees most of them left an open deck within seconds, with a pull towards the deck already at 10). A ship under way lies
 * 90 degrees over when it turns round to brake, so whoever stood on an open deck was lost on every trip.
 *
 * <p>So a steep deck does not lean on that contact. Whoever stands still keeps the place on the deck, raised just so far
 * that the upright body touches the deck, and any block beside it, without cutting into it. Walking moves that place, the way
 * it would on level ground turned with the deck (with the deck overhead: along the ceiling), and a jump goes away from the
 * deck. Off the deck the body goes back to where it last had room when the contact has pressed it into a wall. On a deck that
 * is not steep whoever stands goes along with whatever moves them (a belt, a piston), walking and jumping stay the game's
 * own, with the pull straight down; a block that comes too near as the ship turns pushes them aside, and only where they are
 * wedged in between two are they raised.
 *
 * <p>Geometry only, no game classes: the same code runs in the test that turns a ship through every angle.
 */
public final class DeckStance {
    /** What one tick came to: no deck in reach; pulled towards it (or just jumped); held on it. */
    public static final int OUT = 0, PULLED = 1, HELD = 2;
    private static final double SLACK = 0.01;
    /** Most a body is raised to clear the blocks around its place. */
    private static final double RISE = 1.6;
    /** What counts as touching; and how far it is pushed aside in a tick to have room, nearest first. */
    private static final double TOUCH = 0.1;
    private static final double[] ASIDE = {0.02, 0.05, 0.1, 0.15, 0.2, 0.3, 0.45};
    private static final double NUDGE = 0.2;
    private static final double FURTHEST = 0.45;
    private static final double JUMP = 0.42;
    private static final int GRACE = 30;

    /** What is around, in the ship's own coordinates. */
    public interface Blocks {
        void each(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, Box taker);

        /** Nothing of the world itself (a station, the ground) where the feet would be, in world coordinates. */
        boolean clear(Vector3dc feet);
    }

    @FunctionalInterface
    public interface Box {
        void take(double minX, double minY, double minZ, double maxX, double maxY, double maxZ);
    }

    private boolean on;
    private boolean steep;
    /** The deck lies more overhead than underfoot. */
    private boolean over;
    /** The place on the deck, and where the feet were put for it. */
    private double x;
    private double z;
    private double level;
    /** How far the body was raised there to clear the blocks beside it. */
    private double raise;
    private final Vector3d spot = new Vector3d();
    /** The last place on the ship where it had room, on a steep deck. */
    private final Vector3d free = new Vector3d();
    private boolean known;

    /** Where the feet are held, on the ship, or null. */
    public Vector3dc spot() {
        return on ? spot : null;
    }

    public void letGo() {
        on = false;
        known = false;
    }

    /** How far above the deck the feet are when an upright body only touches it. {@code up}: the deck's up in the world. */
    public static double lift(Vector3dc up, double half, double high) {
        return half * (Math.abs(up.x()) + Math.abs(up.z())) + Math.max(0.0, -high * up.y());
    }

    /**
     * One tick, after the body has moved.
     *
     * @param pos       the feet in the world; changed when held
     * @param own       the body's own speed, blocks per tick; changed
     * @param walk      where its legs carry it in a tick on level ground, or null: it stands
     * @param holds     false: only pulled (what flies)
     * @param sinceJump ticks since it jumped
     */
    public int step(Matrix4dc toWorld, Matrix4dc toShip, Vector3d pos, Vector3d own, double half, double high, Vector3dc walk, boolean holds,
                    int sinceJump, double reach, double most, Blocks blocks) {
        Vector3d up = toWorld.transformDirection(new Vector3d(0.0, 1.0, 0.0));
        double scale = up.length();
        up.div(scale);
        half /= scale;
        high /= scale;
        Vector3d[] world = {toShip.transformDirection(new Vector3d(1.0, 0.0, 0.0)).normalize(), toShip.transformDirection(new Vector3d(0.0, 1.0, 0.0)).normalize(),
                toShip.transformDirection(new Vector3d(0.0, 0.0, 1.0)).normalize()};
        steep = up.y < (steep ? 0.77 : 0.74);
        over = up.y < (over ? -0.2 : -0.4);
        double lift = lift(up, half, high);
        if (on && steep && sinceJump == 0) {   // the game's jump goes up in the world: along a steep deck
            on = false;
            toWorld.transformPosition(pos.set(spot));   // the game carries it off, and stops it at a ceiling
            own.set(up).mul(JUMP);
            return PULLED;
        }
        Vector3d feet = toShip.transformPosition(new Vector3d(pos));
        boolean kept = on && feet.distance(spot) < 0.3;
        // on a deck it can stand on by itself it goes along with whatever carries it (a belt, a piston, another animal)
        boolean fixed = kept && (steep || raise > TOUCH);
        double px = fixed ? x : feet.x;
        double pz = fixed ? z : feet.z;
        double top = surface(blocks, px, kept ? level : feet.y - lift, pz, half, reach);
        if (Double.isNaN(top)) {
            on = false;
            known = false;
            return OUT;
        }
        double away = own.dot(up);
        double slide = new Vector3d(own).fma(-away, up).length();
        boolean hold = holds && away < (kept ? 0.3 : 0.05) && slide < (steep ? 0.3 : 0.15) && (walk == null || steep);
        if (hold && walk != null) {
            Vector3d way = toShip.transformDirection(new Quaterniond().rotationTo(new Vector3d(0.0, over ? -1.0 : 1.0, 0.0), up).transform(new Vector3d(walk)));
            if (free(blocks, px + way.x, top, pz + way.z, half, high)) {
                px += way.x;
                pz += way.z;
            } else if (free(blocks, px + way.x, top, pz, half, high)) {
                px += way.x;
            } else if (free(blocks, px, top, pz + way.z, half, high)) {
                pz += way.z;
            }
            double there = surface(blocks, px, top, pz, half, reach);
            hold = there > top - 1.1;   // not over the edge (NaN: nothing there at all)
            top = hold ? there : top;
        }
        double y = top + lift + SLACK;
        if (hold) {
            Room room = new Room(blocks, px, y, pz, half, high, world);
            double raised = room.raise(0.0, 0.0, 0.0);
            // beside a block it is pushed aside a little; where that does not help (a gap), and on a steep deck, it is raised
            double[] aside = steep ? Double.isNaN(raised) ? room.aside(top, half, FURTHEST) : null
                    : raised < TOUCH ? null : room.aside(top, half, NUDGE);
            if (aside != null) {
                px += aside[0];
                pz += aside[1];
                top += aside[2];
                y = top + lift + SLACK;
                raised = aside[3];
            } else if (Double.isNaN(raised) && fixed && walk != null) {   // no room for it there: it stays where it is
                px = x;
                pz = z;
                top = level;
                y = top + lift + SLACK;
                raised = new Room(blocks, px, y, pz, half, high, world).raise(0.0, 0.0, 0.0);
            }
            hold = !Double.isNaN(raised);
            raise = hold ? raised : 0.0;
            y += hold ? raised : 0.0;
        }
        double down = Math.max(0.25, -1.2 * away);
        if (hold && (kept || feet.y - y <= (steep ? Math.max(0.3, down) : 0.1))) {
            y = feet.y + Math.max(-down, Math.min(0.25, y - feet.y));
            Vector3d there = toWorld.transformPosition(new Vector3d(px, y, pz));
            if (blocks.clear(there)) {
                on = true;
                x = px;
                z = pz;
                level = top;
                spot.set(px, y, pz);
                free.set(spot);
                known = true;
                pos.set(there);
                own.zero();
                return HELD;
            }
        }
        on = false;
        if (steep && holds) {
            // off a steep deck (a jump) the contact presses it through walls and ceilings: back to where it last had room
            if (known && feet.distance(free) < 2.0 && new Room(blocks, feet.x, feet.y, feet.z, half - 0.05, high - 0.05, world).cut()) {
                feet.set(free);
                toWorld.transformPosition(pos.set(free));
                own.zero();
            } else {
                free.set(feet);
                known = true;
            }
        } else {
            known = false;
        }
        double gap = Math.max(0.0, feet.y - lift - top) * scale;
        if (sinceJump > GRACE || gap > 1.5) {
            double f = Math.min(reach * reach / (gap + 0.5) * 0.01, most);
            if (steep) {
                own.fma(-f, up);
            } else {
                own.y -= f;
            }
        }
        return PULLED;
    }

    /**
     * 2.14.0 (bug sweep T14): the ship lies another way from one moment to the next (a jump between worlds turns it upright): where
     * the feet of somebody belong who stood on its deck, so that the body stands on it as the ship lies then. On a ship lying on its
     * side it had been raised by up to a block and a half, and so far above the deck it arrived.
     *
     * @param feet   where they are, on the ship; {@code before}: the deck's up in the world, {@code world}: the world's three axes on
     *               the ship as it lies after it
     * @return the place on the ship; null: no deck within {@code reach} below, no room, or they stand right already
     */
    public static Vector3d stands(Vector3dc feet, Vector3dc before, Vector3d[] world, double half, double high, double reach, Blocks blocks) {
        double lift = lift(new Vector3d(world[0].y, world[1].y, world[2].y), half, high);
        double top = surface(blocks, feet.x(), feet.y() - lift(before, half, high), feet.z(), half, reach);
        if (Double.isNaN(top)) {
            return null;
        }
        double y = top + lift + SLACK;
        Vector3d out = new Vector3d(feet.x(), y, feet.z());
        Room room = new Room(blocks, out.x, y, out.z, half, high, world);
        double raised = room.raise(0.0, 0.0, 0.0);
        if (!(raised < TOUCH)) {
            double[] aside = room.aside(top, half, FURTHEST);
            if (aside != null) {
                out.add(aside[0], aside[2], aside[1]);
                raised = aside[3];
            } else if (Double.isNaN(raised)) {
                return null;
            }
        }
        out.y += raised;
        return out.distance(feet) < TOUCH ? null : out;
    }

    /** The highest thing under a foot at (x, y, z) that is no higher than a step, down to {@code reach} below; NaN: none. */
    private static double surface(Blocks blocks, double x, double y, double z, double half, double reach) {
        double w = 0.97 * half;
        double[] best = {Double.NaN};
        blocks.each(x - w, y - reach, z - w, x + w, y + 0.5, z + w, (ax, ay, az, bx, by, bz) -> {
            if (by <= y + 0.5 && by >= y - reach && bx > x - w && ax < x + w && bz > z - w && az < z + w && !(by <= best[0])) {
                best[0] = by;
            }
        });
        return best[0];
    }

    /** Room for a body that stood upright on the deck there. */
    private static boolean free(Blocks blocks, double x, double y, double z, double half, double high) {
        double w = 0.97 * half;
        boolean[] hit = {false};
        blocks.each(x - w, y + 0.55, z - w, x + w, y + 0.98 * high, z + w, (ax, ay, az, bx, by, bz) ->
                hit[0] |= bx > x - w && ax < x + w && bz > z - w && az < z + w && by > y + 0.55 && ay < y + 0.98 * high);
        return !hit[0];
    }

    /** The blocks round a body, its middle, and what it needs to clear them. */
    private static final class Room {
        private final java.util.List<double[]> near = new java.util.ArrayList<>();
        private final Vector3d mid;
        private final Vector3d[] world;
        private final double[] e;
        private final double[] r = new double[3];
        private final double feetX;
        private final double feetZ;

        /** The body with its feet at (x, y, z). */
        Room(Blocks blocks, double x, double y, double z, double half, double high, Vector3d[] world) {
            this.world = world;
            feetX = x;
            feetZ = z;
            mid = new Vector3d(x, y, z).fma(0.5 * high, world[1]);
            e = new double[] {half - 1.0e-3, 0.5 * high, half - 1.0e-3};   // what only touches does not cut
            for (int i = 0; i < 3; i++) {
                r[i] = e[0] * Math.abs(world[0].get(i)) + e[1] * Math.abs(world[1].get(i)) + e[2] * Math.abs(world[2].get(i));
            }
            double w = FURTHEST;
            double low = Math.min(mid.y - r[1], y - 1.0) - 0.1;
            blocks.each(mid.x - r[0] - w, low, mid.z - r[2] - w, mid.x + r[0] + w, mid.y + r[1] + RISE, mid.z + r[2] + w,
                    (ax, ay, az, bx, by, bz) -> near.add(new double[] {0.5 * (ax + bx), 0.5 * (ay + by), 0.5 * (az + bz), 0.5 * (bx - ax), 0.5 * (by - ay), 0.5 * (bz - az)}));
        }

        boolean cut() {
            return cuts(near, mid, 0.0, e, r, world);
        }

        /** How far the body, moved by (dx, dy, dz), has to be raised off the deck to clear every block; NaN: there is no room. */
        double raise(double dx, double dy, double dz) {
            Vector3d at = new Vector3d(mid).add(dx, dy, dz);
            double up = 0.0;
            while (cuts(near, at, up, e, r, world)) {
                up += 0.1;
                if (up > RISE) {
                    return Double.NaN;
                }
            }
            if (up > 0.0) {
                double cut = up - 0.1;
                for (int i = 0; i < 5; i++) {
                    double half2 = 0.5 * (cut + up);
                    if (cuts(near, at, half2, e, r, world)) {
                        cut = half2;
                    } else {
                        up = half2;
                    }
                }
            }
            return up;
        }

        /** The nearest place beside this one, on the same deck, with room for the body: how far (x, z), the deck's step there, the rise left; or null. */
        double[] aside(double top, double half, double most) {
            for (double d : ASIDE) {
                if (d > most) {
                    break;
                }
                double[] best = null;
                for (int i = 0; i < 16; i++) {
                    double dx = d * Math.cos(0.125 * Math.PI * i);
                    double dz = d * Math.sin(0.125 * Math.PI * i);
                    double step = deck(feetX + dx, top, feetZ + dz, half) - top;
                    if (!(Math.abs(step) < TOUCH)) {
                        continue;   // off the edge, or up a step
                    }
                    if (cuts(near, new Vector3d(mid).add(dx, step + TOUCH, dz), 0.0, e, r, world)) {
                        continue;
                    }
                    double up = raise(dx, step, dz);
                    if (up < TOUCH && (best == null || up < best[3])) {
                        best = new double[] {dx, dz, step, up};
                    }
                }
                if (best != null) {
                    return best;
                }
            }
            return null;
        }

        /** The deck under a foot there; NaN: none. */
        private double deck(double x, double top, double z, double half) {
            double w = 0.97 * half;
            double best = Double.NaN;
            for (double[] b : near) {
                double by = b[1] + b[4];
                if (by <= top + 0.5 && by >= top - 0.5 && b[0] + b[3] > x - w && b[0] - b[3] < x + w && b[2] + b[5] > z - w && b[2] - b[5] < z + w && !(by <= best)) {
                    best = by;
                }
            }
            return best;
        }
    }

    /** Separating axes: does the body around {@code mid}, raised by {@code up}, cut into one of the boxes (middle, half sizes)? */
    private static boolean cuts(java.util.List<double[]> boxes, Vector3d mid, double up, double[] e, double[] r, Vector3d[] world) {
        for (double[] b : boxes) {
            double dx = b[0] - mid.x;
            double dy = b[1] - mid.y - up;
            double dz = b[2] - mid.z;
            if (Math.abs(dx) >= b[3] + r[0] || Math.abs(dy) >= b[4] + r[1] || Math.abs(dz) >= b[5] + r[2]) {
                continue;
            }
            boolean apart = false;
            for (int i = 0; i < 3 && !apart; i++) {
                Vector3d a = world[i];
                apart = Math.abs(a.x * dx + a.y * dy + a.z * dz) >= e[i] + b[3] * Math.abs(a.x) + b[4] * Math.abs(a.y) + b[5] * Math.abs(a.z);
                for (int k = 0; k < 3 && !apart; k++) {   // the edge a x one of the ship's axes
                    double lx = k == 0 ? 0.0 : k == 1 ? -a.z : a.y;
                    double ly = k == 0 ? a.z : k == 1 ? 0.0 : -a.x;
                    double lz = k == 0 ? -a.y : k == 1 ? a.x : 0.0;
                    if (lx * lx + ly * ly + lz * lz < 1.0e-6) {
                        continue;
                    }
                    double wide = b[3] * Math.abs(lx) + b[4] * Math.abs(ly) + b[5] * Math.abs(lz);
                    for (int n = 0; n < 3; n++) {
                        wide += e[n] * Math.abs(world[n].x * lx + world[n].y * ly + world[n].z * lz);
                    }
                    apart = Math.abs(lx * dx + ly * dy + lz * dz) >= wide;
                }
            }
            if (!apart) {
                return true;
            }
        }
        return false;
    }
}
