package bons.spaceprogram.ships.client.bridge;

import bons.spaceprogram.logistics.StarSystems;
import bons.spaceprogram.ships.space.SpaceWorlds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.lointain.cosmos.network.CosmosModVariables;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/**
 * 2.8.10 (B8): one star system as Cosmic Horizons draws it (its {@code render_data_map}, which the client has for every
 * world), laid out for a small map. Directions from the middle are true; distances keep their order but the empty middle
 * is drawn in, and a moon stands a little off its planet, else both would be one dot. The middle is the star, or the
 * centre of all bodies where there are several stars or a black hole.
 */
final class StarChart {
    /** How far out the innermost planet stands, at most (1 = the rim). */
    private static final double INNERMOST = 0.16;
    private static final Map<String, StarChart> CACHE = new HashMap<>();

    final List<Body> bodies = new ArrayList<>();
    /** One star in the middle: planets get a circle around it. */
    final boolean oneStar;
    private final ListTag source;
    private final Vector3d middle = new Vector3d();
    private double nearest = Double.POSITIVE_INFINITY;
    private double farthest = 1.0;

    static final class Body {
        String name;
        Vector3d at;
        double size;
        ResourceLocation texture;
        boolean star;
        boolean hole;
        float r;
        float g;
        float b;
        ResourceKey<Level> world;
        final Quaternionf turn = new Quaternionf();
        ResourceLocation ring;
        float ringIn;
        float ringOut;
        Body parent;
        /** Radians its moons are turned around it on the map, away from where they really stand, to clear its neighbours. */
        double moonTurn;
    }

    private StarChart(ListTag list) {
        source = list;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.m_128728_(i);
            // the same list holds every planet's rings again, at the planet's place, without a name: read() has them already
            if (!c.m_128461_("object_name").isBlank() || !c.m_128461_("travel_to").isBlank()) {
                bodies.add(read(c));
            }
        }
        List<Body> centres = bodies.stream().filter(b -> b.star || b.hole).toList();
        oneStar = centres.size() == 1;
        if (oneStar) {
            middle.set(centres.get(0).at);
        } else {
            bodies.forEach(b -> middle.add(b.at));
            middle.div(Math.max(1, bodies.size()));
        }
        for (Body b : bodies) {
            double d = flat(b.at);
            farthest = Math.max(farthest, d);
            if (d > 1.0) {
                nearest = Math.min(nearest, d);
            }
        }
        nearest = Math.min(nearest, farthest);
        for (Body b : bodies) {
            if (b.star || b.hole) {
                continue;
            }
            double best = Double.POSITIVE_INFINITY;
            for (Body o : bodies) {
                double d = o.at.distance(b.at);
                if (!o.star && !o.hole && o.size > b.size * 1.5 && d < 0.15 * flat(b.at) && d < best) {
                    best = d;
                    b.parent = o;
                }
            }
        }
        clearMoons();
    }

    /** Cosmic Horizons' inner planets stand almost in line: a moon that would cover a neighbour goes round its planet. */
    private void clearMoons() {
        Vector3d moon = new Vector3d();
        Vector3d other = new Vector3d();
        for (Body root : bodies) {
            if (bodies.stream().noneMatch(b -> b.parent == root)) {
                continue;
            }
            double best = Double.NEGATIVE_INFINITY;
            double chosen = 0.0;
            for (int i = 0; i < 12 && best < 0.03; i++) {
                double turn = Math.PI / 6 * ((i + 1) / 2) * (i % 2 == 0 ? 1 : -1);   // 0, -30, 30, -60, 60 ... degrees
                root.moonTurn = turn;
                double gap = Double.POSITIVE_INFINITY;
                for (Body m : bodies) {
                    if (m.parent != root) {
                        continue;
                    }
                    place(m, moon);
                    for (Body o : bodies) {
                        if (o != root && o.parent == null) {
                            gap = Math.min(gap, place(o, other).distance(moon) - drawn(o) - drawn(m));
                        }
                    }
                }
                if (gap > best) {
                    best = gap;
                    chosen = turn;
                }
            }
            root.moonTurn = chosen;
        }
    }

    /** The system {@code space} is; null when Cosmic Horizons knows no bodies there. */
    static StarChart of(Level level, ResourceKey<Level> space) {
        if (space == null || !SpaceWorlds.cosmosLoaded()) {
            return null;
        }
        String id = space.m_135782_().toString();
        ListTag list = Data.bodies(level, id);
        if (list == null || list.isEmpty()) {
            return null;
        }
        StarChart chart = CACHE.get(id);
        if (chart == null || chart.source != list) {
            chart = new StarChart(list);
            CACHE.put(id, chart);
        }
        return chart;
    }

    /** Separate class so Cosmic Horizons' classes are only touched when it is installed. */
    private static final class Data {
        static ListTag bodies(Level level, String id) {
            CompoundTag all = CosmosModVariables.WorldVariables.get(level).render_data_map;
            return all.m_128423_(id) instanceof ListTag list ? list : null;
        }
    }

    private static Body read(CompoundTag c) {
        Body b = new Body();
        b.at = new Vector3d(c.m_128459_("x"), c.m_128459_("y"), c.m_128459_("z"));
        b.size = Math.max(1.0, c.m_128459_("scale"));
        String texture = c.m_128461_("texture_id");
        b.texture = texture.isEmpty() || texture.equals("none") ? null : ResourceLocation.m_135820_("cosmos:textures/" + texture + ".png");
        b.star = c.m_128471_("glowing");
        b.hole = !b.star && b.texture == null;
        String to = c.m_128461_("travel_to");
        ResourceLocation world = to.isEmpty() ? null : ResourceLocation.m_135820_(to);
        b.world = world == null ? null : ResourceKey.m_135785_(Registries.f_256858_, world);
        b.name = b.world == null || b.star || b.hole ? c.m_128461_("object_name") : StarSystems.planetName(b.world).getString();
        // a star's bloom is dark (64, 16, 8): its hue, at full strength
        CompoundTag bloom = c.m_128469_("bloom_color");
        float br = (float) bloom.m_128459_("r");
        float bg = (float) bloom.m_128459_("g");
        float bb = (float) bloom.m_128459_("b");
        float top = Math.max(br, Math.max(bg, bb));
        b.r = top <= 0F ? 1F : br / top;
        b.g = top <= 0F ? 0.6F : Math.max(0.35F, bg / top);
        b.b = top <= 0F ? 0.3F : Math.max(0.15F, bb / top);
        b.turn.rotationYXZ((float) Math.toRadians(c.m_128459_("yaw")), (float) Math.toRadians(c.m_128459_("pitch")),
                (float) Math.toRadians(c.m_128459_("roll")));
        CompoundTag rings = c.m_128469_("ring_data");
        double in = Double.POSITIVE_INFINITY;
        double out = 0.0;
        for (String key : rings.m_128431_()) {
            CompoundTag ring = rings.m_128469_(key);
            if (ring.m_128459_("radius") < in) {
                in = ring.m_128459_("radius");
                b.ring = ResourceLocation.m_135820_("cosmos:textures/" + ring.m_128461_("texture_id") + ".png");
            }
            out = Math.max(out, ring.m_128459_("scale_radius"));
        }
        if (b.ring != null) {
            b.ringIn = 1.25F;
            b.ringOut = (float) Math.max(1.55, Math.min(2.6, 0.9 + out / b.size * 0.55));
        }
        return b;
    }

    Body world(ResourceKey<Level> dimension) {
        for (Body b : bodies) {
            if (dimension.equals(b.world)) {
                return b;
            }
        }
        return null;
    }

    /** The planet or moon whose surface is nearest. */
    Body nearest(Vector3d at) {
        Body best = null;
        double least = Double.POSITIVE_INFINITY;
        for (Body b : bodies) {
            double d = b.at.distance(at) - b.size / 2;
            if (!b.star && !b.hole && d < least) {
                least = d;
                best = b;
            }
        }
        return best;
    }

    /** The star that lights a place (the largest in its sky); null in a system without one. */
    Body lightOf(Vector3d at) {
        Body best = null;
        double most = 0.0;
        for (Body b : bodies) {
            double seen = b.size / Math.max(1.0, b.at.distance(at));
            if (b.star && seen > most) {
                most = seen;
                best = b;
            }
        }
        return best;
    }

    private double flat(Vector3d p) {
        return Math.hypot(p.x - middle.x, p.z - middle.z);
    }

    /** Distance from the middle on the map, 1 = the rim. */
    double shown(Vector3d p) {
        double d = flat(p);
        double inner = Math.min(INNERMOST, nearest / farthest);
        if (d <= nearest || farthest <= nearest) {
            return inner * d / nearest;
        }
        return inner + (1.0 - inner) * (d - nearest) / (farthest - nearest);
    }

    /** Where a place in this system lies on a map of radius 1 (world axes; heights strongly flattened). */
    Vector3d place(Vector3d p, Vector3d out) {
        double d = flat(p);
        double k = d < 1.0E-6 ? 0.0 : shown(p) / d;
        return out.set((p.x - middle.x) * k, Math.max(-0.12, Math.min(0.12, (p.y - middle.y) / 9000.0)), (p.z - middle.z) * k);
    }

    /** Where a body lies on that map: a moon stands off its planet. */
    Vector3d place(Body b, Vector3d out) {
        if (b.parent == null) {
            return place(b.at, out);
        }
        place(b.parent.at, out);
        double dx = b.at.x - b.parent.at.x;
        double dz = b.at.z - b.parent.at.z;
        double d = Math.max(1.0E-6, Math.hypot(dx, dz));
        double off = orbit(b) / d;
        double c = Math.cos(b.parent.moonTurn);
        double s = Math.sin(b.parent.moonTurn);
        return out.add((dx * c - dz * s) * off, 0.0, (dx * s + dz * c) * off);
    }

    /** How far a moon stands off its planet on that map. */
    static double orbit(Body moon) {
        return drawn(moon.parent) * (moon.parent.ring == null ? 1.0 : 1.35) + drawn(moon) + 0.035;
    }

    /** A body's radius on a map of radius 1. */
    static float drawn(Body b) {
        if (b.star) {
            return 0.08F;
        }
        if (b.hole) {
            return 0.055F;
        }
        return 0.022F + 0.040F * (float) Math.sqrt(Math.min(1.0, b.size / 1900.0));
    }
}
