package bons.spaceprogram.ships.client;

import bons.spaceprogram.compat.client.AirEffects;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.block.ThrusterKind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.ClientShip;

/**
 * 2.8.10 (B1): the light an engine throws on its own hull and on the ground. Minecraft's block light changes a section at a
 * time and stays yellow-white; this draws the lit block faces once more, on top of themselves, adding the flame's colour
 * times each face's own texture: as strong as the face is near and turned to the flame, nothing behind a solid block.
 *
 * <p>Engines side by side that push the same way share one light. Each light keeps two lists of faces: those of its own
 * frame (the hull, in the shipyard, which only changes when blocks do) and, on a ship, those of the world around it (looked
 * up again as the ship moves). Both are gathered on the client tick and only transformed and drawn per frame. Limits: the ten
 * nearest lights (the next ten keep what they had on the hull), 700 faces each (1,600 for the heavy engine), nothing beyond 96 blocks from the camera.
 *
 * <p>How strong: without a shader pack the light is added to the finished picture, where a third of full white reads as well
 * lit by night and is too much by day. A shader pack adds light in its own linear scale after raising it to the power 1.5
 * and then presses the dark end down: there the light is raised to 2/3 first, so it falls off as real light does.
 */
final class PlumeLight {
    private static final int MAX_LIGHTS = 10;
    private static final int MAX_KNOWN = 256;
    private static final double SEEN = 96.0 * 96.0;
    private static final Map<Long, Light> LIGHTS = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.m_216327_();
    private static final Direction[] SIDES = Direction.values();
    private static long gathers;
    private static long gatherNanos;
    private static int mostFaces;
    /** The faces' light is kept raised to 2/3 (see {@link #light}): a shader pack was in use when this tick began. */
    private static boolean lifted;

    private PlumeLight() {
    }

    static void clear() {
        LIGHTS.clear();
    }

    static boolean isEmpty() {
        return LIGHTS.isEmpty();
    }

    /** This ship is no longer here: its lights go out at once, not where it stood. */
    static void gone(long ship) {
        LIGHTS.values().removeIf(l -> l.ship != null && l.ship.getId() == ship);
    }

    static String report() {
        return gathers == 0 ? "no light thrown" : "light gathered " + gathers + " times (mean " + gatherNanos / gathers / 1000 + " us, at most "
                + mostFaces + " faces)";
    }

    /** Faces of one frame of reference: corner positions from an origin, texture coordinates, tint, and each corner's light. */
    private static final class Faces {
        double ox;
        double oy;
        double oz;
        float[] corner = new float[0];   // per face 4 x (x, y, z, u, v)
        float[] normal = new float[0];   // per face nx, ny, nz
        float[] tint = new float[0];     // per face r, g, b x how much of the light reaches it
        float[] light = new float[0];    // per face 4
        int count;
        long gathered = Long.MIN_VALUE / 2;
        double cx;
        double cy;
        double cz;

        void room(int faces) {
            if (corner.length < faces * 20) {
                int n = Math.max(64, faces + faces / 2);
                corner = Arrays.copyOf(corner, n * 20);
                normal = Arrays.copyOf(normal, n * 3);
                tint = Arrays.copyOf(tint, n * 3);
                light = Arrays.copyOf(light, n * 4);
            }
        }
    }

    /** One light: engines of one ship (or of the world) near each other that push the same way. */
    private static final class Light {
        ClientShip ship;
        ThrusterKind kind = ThrusterKind.POWERFUL;
        double sx;
        double sy;
        double sz;
        double sum;
        float strength;
        /** 2.15.0 (ND7): how far the flame has turned white-gold (0..1). */
        float gold;
        int engines;
        double distance2;
        /** Mean nozzle mouth and direction in the engine's own frame. */
        final Vector3d at = new Vector3d();
        final Vector3d dir = new Vector3d();
        float length;
        float radius;
        float gain;
        float gainO;
        /** 1 in the dark, less in daylight (only without a shader pack). */
        float dark = 1F;
        float lengthBuilt;
        boolean seen;
        final Faces own = new Faces();
        final Faces ground = new Faces();
        /** The flame's light points in the frame being lit. */
        final Vector3d[] points = {new Vector3d(), new Vector3d(), new Vector3d()};
    }

    private static final float[] WEIGHT = {0.50F, 0.35F, 0.22F};
    private static final float[] PLACE = {0.07F, 0.26F, 0.55F};

    static boolean on() {
        return ShipsConfig.on(ShipsConfig.ENGINE_PLUME_LIGHT);
    }

    static void start() {
        for (Light l : LIGHTS.values()) {
            l.seen = false;
            l.sum = l.sx = l.sy = l.sz = 0.0;
            l.engines = 0;
            l.length = 0F;
            l.distance2 = Double.MAX_VALUE;
        }
    }

    /** One firing engine this tick. */
    static void add(ClientLevel level, EnginePlumes.Plume p, double distance2) {
        if (p.style.cold || distance2 > SEEN || p.power < 0.01F || !on()) {
            return;
        }
        int cell = p.kind.size() > 1 ? 5 : 4;   // engines within a few blocks share a light
        long id = p.ship == null ? -1L : p.ship.getId();
        int side = Direction.m_122366_(p.e.x, p.e.y, p.e.z).ordinal();
        long key = ((((id * 31 + Math.floorDiv((int) Math.floor(p.c.x), cell)) * 1_000_003L + Math.floorDiv((int) Math.floor(p.c.y), cell)) * 1_000_003L
                + Math.floorDiv((int) Math.floor(p.c.z), cell)) * 31 + side) * 16 + p.kind.ordinal();
        Light l = LIGHTS.get(key);
        if (l == null) {
            if (LIGHTS.size() >= MAX_KNOWN) {   // the nearest are chosen later (step)
                return;
            }
            l = new Light();
            LIGHTS.put(key, l);
        }
        l.seen = true;
        l.ship = p.ship;
        l.kind = p.kind;
        l.dir.set(p.e);
        double w = p.power;
        double out = p.nozzle();
        l.sx += (p.c.x + p.e.x * out) * w;
        l.sy += (p.c.y + p.e.y * out) * w;
        l.sz += (p.c.z + p.e.z * out) * w;
        l.sum += w;
        l.engines++;
        l.length = Math.max(l.length, Math.min(p.free, p.length(p.power)));
        l.distance2 = Math.min(l.distance2, distance2);
        // a faint bell lights less than a bright jet; the flare at ignition more
        l.gold = p.gold;
        l.strength = (1F - 0.45F * p.expansion) * (1F + 0.8F * p.ignite) * (p.drowned ? 0.5F : 1F);
    }

    static void step(ClientLevel level, Vec3 cam, long now) {
        if (LIGHTS.isEmpty()) {
            return;
        }
        boolean turned = lifted != AirEffects.shaderPackInUse();
        if (turned) {
            lifted = !lifted;
        }
        List<Light> live = new ArrayList<>();
        Iterator<Light> it = LIGHTS.values().iterator();
        while (it.hasNext()) {
            Light l = it.next();
            l.gainO = l.gain;
            if (!l.seen || l.sum <= 0.0) {
                l.gain *= 0.55F;
                if (l.gain < 0.02F) {
                    it.remove();
                }
                continue;
            }
            l.at.set(l.sx / l.sum, l.sy / l.sum, l.sz / l.sum);
            boolean big = l.kind.size() > 1;
            l.radius = Math.min(16F, (big ? 13F : 8F) * (float) Math.pow(l.engines, 0.25));
            l.gain = (float) (Math.pow(l.sum, 0.55) * (big ? 1.15 : 1.0)) * l.strength * EnginePlumes.whisper((float) (l.sum / l.engines));   // with its flame
            live.add(l);
        }
        live.sort((a, b) -> Double.compare(a.distance2, b.distance2));
        for (int i = MAX_LIGHTS; i < live.size(); i++) {   // no longer looked after: nothing may stay lit where the ship was
            Light l = live.get(i);
            l.ground.count = 0;
            l.ground.gathered = Long.MIN_VALUE / 2;
            if (turned || i >= MAX_LIGHTS * 2) {
                l.own.count = 0;
                l.own.gathered = Long.MIN_VALUE / 2;
            }
        }
        int budget = 2;   // at most two gatherings a tick: a big ship lighting all its engines spreads them over a second
        for (int i = 0; i < live.size() && i < MAX_LIGHTS; i++) {
            Light l = live.get(i);
            int most = l.kind.size() > 1 ? 1600 : 700;
            if (turned) {
                l.own.gathered = l.ground.gathered = Long.MIN_VALUE / 2;   // the shader pack was switched: light them all again
            }
            if (!lifted && (now & 7) == 0) {
                points(l, l.ship == null ? null : new Matrix4d(l.ship.getRenderTransform().getShipToWorld()));
                Vector3d p = l.points[0];
                float day = Math.max(0F, (level.m_104805_(1F) - 0.2F) / 0.8F) * level.m_45517_(LightLayer.SKY, BlockPos.m_274561_(p.x, p.y, p.z)) / 15F;
                l.dark = 1F - 0.55F * Math.min(1F, day);
            }
            // the hull (or, off a ship, everything): again every two seconds and when the flame's length changed
            boolean stale = now - l.own.gathered > 40 || Math.abs(l.length - l.lengthBuilt) > 0.2F * Math.max(1F, l.lengthBuilt);
            if (stale && budget > 0) {
                budget--;
                points(l, null);
                gather(level, l, l.own, most, now);
                l.lengthBuilt = l.length;
            }
            if (l.ship == null) {
                l.ground.count = 0;
                continue;
            }
            Matrix4d m = new Matrix4d(l.ship.getRenderTransform().getShipToWorld());
            points(l, m);
            Vector3d mid = l.points[1];
            double moved = mid.distanceSquared(l.ground.cx, l.ground.cy, l.ground.cz);
            long age = now - l.ground.gathered;
            if (budget > 0 && (age > 30 || moved > 1.2 * 1.2 && age >= 3)) {
                budget--;
                gather(level, l, l.ground, most, now);
            } else if (moved > 0.02 && l.ground.count > 0) {
                light(l, l.ground);
            }
        }
    }

    /** The flame's three light points, in its own frame (m null) or the world. */
    private static void points(Light l, Matrix4d m) {
        for (int k = 0; k < 3; k++) {
            l.points[k].set(l.at).fma(Math.max(0.35, l.length * PLACE[k]), l.dir);
            if (m != null) {
                m.transformPosition(l.points[k]);
            }
        }
    }

    /** Every block face within reach that is turned to the flame and open to it. */
    private static void gather(ClientLevel level, Light l, Faces out, int most, long now) {
        long t0 = System.nanoTime();
        out.gathered = now;
        out.count = 0;
        Vector3d c = l.points[1];
        out.cx = c.x;
        out.cy = c.y;
        out.cz = c.z;
        out.ox = Math.floor(c.x);
        out.oy = Math.floor(c.y);
        out.oz = Math.floor(c.z);
        double reach = l.radius;
        int x0 = (int) Math.floor(c.x - reach);
        int x1 = (int) Math.floor(c.x + reach);
        int y0 = Math.max(level.m_141937_(), (int) Math.floor(c.y - reach));
        int y1 = Math.min(level.m_151558_() - 1, (int) Math.floor(c.y + reach));
        int z0 = (int) Math.floor(c.z - reach);
        int z1 = (int) Math.floor(c.z + reach);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        BlockRenderDispatcher blocks = Minecraft.m_91087_().m_91289_();
        BlockColors colours = Minecraft.m_91087_().m_91298_();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                ChunkAccess chunk = level.m_7726_().m_7587_(cx, cz, ChunkStatus.f_62326_, false);
                if (chunk == null) {
                    continue;
                }
                LevelChunkSection[] sections = chunk.m_7103_();
                for (int cy = y0 >> 4; cy <= y1 >> 4; cy++) {
                    int index = level.m_151566_(cy);
                    if (index < 0 || index >= sections.length || sections[index].m_188008_()) {
                        continue;
                    }
                    LevelChunkSection section = sections[index];
                    for (int y = Math.max(y0, cy << 4); y <= Math.min(y1, (cy << 4) + 15); y++) {
                        for (int z = Math.max(z0, cz << 4); z <= Math.min(z1, (cz << 4) + 15); z++) {
                            for (int x = Math.max(x0, cx << 4); x <= Math.min(x1, (cx << 4) + 15); x++) {
                                double dx = x + 0.5 - c.x;
                                double dy = y + 0.5 - c.y;
                                double dz = z + 0.5 - c.z;
                                if (dx * dx + dy * dy + dz * dz > reach * reach) {
                                    continue;
                                }
                                BlockState state = section.m_62982_(x & 15, y & 15, z & 15);
                                if (state.m_60795_() || state.m_60799_() != RenderShape.MODEL) {
                                    continue;
                                }
                                if (out.count >= most * 3) {
                                    continue;
                                }
                                block(level, l, out, state, pos.m_122178_(x, y, z), next, blocks, colours);
                            }
                        }
                    }
                }
            }
        }
        light(l, out);
        keepBrightest(out, most);
        gathers++;
        gatherNanos += System.nanoTime() - t0;
        mostFaces = Math.max(mostFaces, out.count);
    }

    private static void block(ClientLevel level, Light l, Faces out, BlockState state, BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos next,
                              BlockRenderDispatcher blocks, BlockColors colours) {
        BakedModel model = null;
        long seed = state.m_60726_(pos);
        for (int s = 0; s <= 6; s++) {
            Direction side = s < 6 ? SIDES[s] : null;
            if (side != null) {
                // turned away from every light point: skip before asking for the model
                double fx = pos.m_123341_() + 0.5 + side.m_122429_() * 0.5;
                double fy = pos.m_123342_() + 0.5 + side.m_122430_() * 0.5;
                double fz = pos.m_123343_() + 0.5 + side.m_122431_() * 0.5;
                boolean turned = false;
                for (Vector3d p : l.points) {
                    turned |= (p.x - fx) * side.m_122429_() + (p.y - fy) * side.m_122430_() + (p.z - fz) * side.m_122431_() > 0.0;
                }
                if (!turned) {
                    continue;
                }
                next.m_122159_(pos, side);
                if (!Block.m_152444_(state, level, pos, side, next)) {
                    continue;
                }
            }
            if (model == null) {
                model = blocks.m_110910_(state);
            }
            RANDOM.m_188584_(seed);
            List<BakedQuad> quads;
            try {
                quads = model.getQuads(state, side, RANDOM, ModelData.EMPTY, null);
            } catch (RuntimeException e) {
                return;   // a model that needs its block entity's data: this block stays unlit
            }
            for (int i = 0; i < quads.size() && i < 24; i++) {
                quad(level, l, out, state, pos, quads.get(i), colours);
            }
        }
    }

    private static void quad(ClientLevel level, Light l, Faces out, BlockState state, BlockPos pos, BakedQuad quad, BlockColors colours) {
        int[] v = quad.m_111303_();
        int stride = v.length / 4;
        if (stride < 6) {
            return;
        }
        int f = out.count;
        out.room(f + 1);
        float bx = (float) (pos.m_123341_() - out.ox);
        float by = (float) (pos.m_123342_() - out.oy);
        float bz = (float) (pos.m_123343_() - out.oz);
        float mx = 0F;
        float my = 0F;
        float mz = 0F;
        for (int k = 0; k < 4; k++) {
            int at = k * stride;
            int o = f * 20 + k * 5;
            out.corner[o] = bx + Float.intBitsToFloat(v[at]);
            out.corner[o + 1] = by + Float.intBitsToFloat(v[at + 1]);
            out.corner[o + 2] = bz + Float.intBitsToFloat(v[at + 2]);
            out.corner[o + 3] = Float.intBitsToFloat(v[at + 4]);
            out.corner[o + 4] = Float.intBitsToFloat(v[at + 5]);
            mx += out.corner[o] * 0.25F;
            my += out.corner[o + 1] * 0.25F;
            mz += out.corner[o + 2] * 0.25F;
        }
        // the quad's own normal (rotated models), from two edges
        int o = f * 20;
        float ax = out.corner[o + 5] - out.corner[o];
        float ay = out.corner[o + 6] - out.corner[o + 1];
        float az = out.corner[o + 7] - out.corner[o + 2];
        float cx = out.corner[o + 10] - out.corner[o];
        float cy = out.corner[o + 11] - out.corner[o + 1];
        float cz = out.corner[o + 12] - out.corner[o + 2];
        float nx = ay * cz - az * cy;
        float ny = az * cx - ax * cz;
        float nz = ax * cy - ay * cx;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1.0E-6F) {
            return;
        }
        nx /= nl;
        ny /= nl;
        nz /= nl;
        Direction d = quad.m_111306_();
        if (nx * d.m_122429_() + ny * d.m_122430_() + nz * d.m_122431_() < 0F) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        out.normal[f * 3] = nx;
        out.normal[f * 3 + 1] = ny;
        out.normal[f * 3 + 2] = nz;
        float open = open(level, l, out.ox + mx + nx * 0.08, out.oy + my + ny * 0.08, out.oz + mz + nz * 0.08);
        if (open <= 0F) {
            return;
        }
        int tint = 0xFFFFFF;
        if (quad.m_111304_()) {
            try {
                tint = colours.m_92577_(state, level, pos, quad.m_111305_());
            } catch (RuntimeException e) {
                tint = 0xFFFFFF;   // 2.14.0 (bug sweep V12): a mod's colour that fails here leaves the face white; it used to end all flames
            }
        }
        out.tint[f * 3] = open * ((tint >> 16) & 255) / 255F;
        out.tint[f * 3 + 1] = open * ((tint >> 8) & 255) / 255F;
        out.tint[f * 3 + 2] = open * (tint & 255) / 255F;
        // lift the face a hair off the block: chunk meshes round their positions
        for (int k = 0; k < 4; k++) {
            int c = f * 20 + k * 5;
            out.corner[c] += nx * 0.003F;
            out.corner[c + 1] += ny * 0.003F;
            out.corner[c + 2] += nz * 0.003F;
        }
        out.count++;
    }

    /** How much of the flame a point sees: the share of the three light points with no solid block between. */
    private static float open(ClientLevel level, Light l, double x, double y, double z) {
        float seen = 0F;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 3; k++) {
            Vector3d p = l.points[k];
            double dx = p.x - x;
            double dy = p.y - y;
            double dz = p.z - z;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            int steps = Math.min(40, (int) Math.ceil(d / 0.55));
            boolean clear = true;
            for (int i = 1; i < steps && clear; i++) {
                double t = (double) i / steps;
                at.m_122169_(x + dx * t, y + dy * t, z + dz * t);
                BlockState s = level.m_8055_(at);
                clear = s.m_60795_() || !s.m_60804_(level, at);
            }
            if (clear) {
                seen += WEIGHT[k];
            }
        }
        return seen / (WEIGHT[0] + WEIGHT[1] + WEIGHT[2]);
    }

    /** Each corner's light from the three points: near, turned to it, and gone at the light's reach. */
    private static void light(Light l, Faces out) {
        float reach2 = l.radius * l.radius;
        float soft = l.kind.size() > 1 ? 16F : 3.2F;   // distance^2 at which the light has halved
        float[] px = new float[3];
        float[] py = new float[3];
        float[] pz = new float[3];
        for (int k = 0; k < 3; k++) {
            px[k] = (float) (l.points[k].x - out.ox);
            py[k] = (float) (l.points[k].y - out.oy);
            pz[k] = (float) (l.points[k].z - out.oz);
        }
        for (int f = 0; f < out.count; f++) {
            float nx = out.normal[f * 3];
            float ny = out.normal[f * 3 + 1];
            float nz = out.normal[f * 3 + 2];
            for (int c = 0; c < 4; c++) {
                int o = f * 20 + c * 5;
                float sum = 0F;
                for (int k = 0; k < 3; k++) {
                    float dx = px[k] - out.corner[o];
                    float dy = py[k] - out.corner[o + 1];
                    float dz = pz[k] - out.corner[o + 2];
                    float d2 = dx * dx + dy * dy + dz * dz;
                    if (d2 >= reach2) {
                        continue;
                    }
                    float d = (float) Math.sqrt(d2) + 0.001F;
                    float turned = 0.92F * (dx * nx + dy * ny + dz * nz) / d + 0.08F;
                    if (turned <= 0F) {
                        continue;
                    }
                    float edge = 1F - d2 / reach2;
                    sum += WEIGHT[k] * turned * soft / (soft + d2) * edge * edge;
                }
                out.light[f * 4 + c] = lifted ? (float) Math.cbrt(sum * sum) : sum;
            }
        }
    }

    /** Too many faces: the brightest {@code most} stay (a threshold found by counting, no sorting of the arrays). */
    private static void keepBrightest(Faces out, int most) {
        if (out.count <= most) {
            return;
        }
        float[] best = new float[out.count];
        for (int f = 0; f < out.count; f++) {
            best[f] = top(out, f);
        }
        float[] sorted = best.clone();
        Arrays.sort(sorted);
        float least = sorted[out.count - most];
        int n = 0;
        for (int f = 0; f < out.count && n < most; f++) {
            if (best[f] < least) {
                continue;
            }
            if (n != f) {
                System.arraycopy(out.corner, f * 20, out.corner, n * 20, 20);
                System.arraycopy(out.normal, f * 3, out.normal, n * 3, 3);
                System.arraycopy(out.tint, f * 3, out.tint, n * 3, 3);
                System.arraycopy(out.light, f * 4, out.light, n * 4, 4);
            }
            n++;
        }
        out.count = n;
    }

    private static float top(Faces out, int f) {
        return Math.max(Math.max(out.light[f * 4], out.light[f * 4 + 1]), Math.max(out.light[f * 4 + 2], out.light[f * 4 + 3]))
                * Math.max(out.tint[f * 3], Math.max(out.tint[f * 3 + 1], out.tint[f * 3 + 2]));
    }

    static void draw(Vec3 cam, float pt, float time, boolean pack) {
        if (LIGHTS.isEmpty() || !on()) {
            return;
        }
        boolean open = false;
        Matrix4f m = new Matrix4f();
        Matrix4d md = new Matrix4d();
        for (Map.Entry<Long, Light> entry : LIGHTS.entrySet()) {
            Light l = entry.getValue();
            float gain = l.gainO + (l.gain - l.gainO) * pt;
            if (gain < 0.02F || l.own.count + l.ground.count == 0) {
                continue;
            }
            if (!open) {
                Glow.begin(EnginePlumes.VIEW, TextureAtlas.f_118259_, true);
                open = true;
            }
            // the flame flickers a little, each light in its own time
            float t = time * 0.9F + (entry.getKey() & 255);
            gain *= 0.93F + 0.05F * (float) Math.sin(t * 1.9F) + 0.03F * (float) Math.sin(t * 4.7F + 1.3F);
            gain = pack ? (float) Math.cbrt(gain * gain * 6.25F) : gain * 2.1F * l.dark;
            float[] c = switch (l.kind) {
                case CREATIVE -> ROSE;
                case HEAVY_NUCLEAR -> CYAN;
                case LAUNCH, SOLID, JET -> FIRE;   // 2.17.0
                default -> BLUE;
            };
            if (l.gold > 0.01F) {
                float[] w = EnginePlumes.SHEATH_GOLD;
                float k = l.gold;
                c = new float[] {c[0] + (w[0] - c[0]) * k, c[1] + (w[1] - c[1]) * k, c[2] + (w[2] - c[2]) * k};
                gain *= 1F + 0.25F * k;
            }
            md.translation(-cam.f_82479_, -cam.f_82480_, -cam.f_82481_);
            if (l.ship != null) {
                md.mul(new Matrix4d(l.ship.getRenderTransform().getShipToWorld()));
            }
            md.translate(l.own.ox, l.own.oy, l.own.oz);
            faces(l.own, m.set(md), gain, c);
            if (l.ship != null && l.ground.count > 0) {
                md.translation(l.ground.ox - cam.f_82479_, l.ground.oy - cam.f_82480_, l.ground.oz - cam.f_82481_);
                faces(l.ground, m.set(md), gain, c);
            }
        }
        if (open) {
            Glow.end();
        }
    }

    private static final float[] BLUE = {0.62F, 0.74F, 1.00F};
    private static final float[] ROSE = {1.00F, 0.52F, 0.66F};
    private static final float[] CYAN = {0.52F, 0.88F, 1.00F};
    private static final float[] FIRE = {1.00F, 0.72F, 0.42F};

    private static void faces(Faces s, Matrix4f m, float gain, float[] colour) {
        for (int f = 0; f < s.count; f++) {
            float best = Math.max(Math.max(s.light[f * 4], s.light[f * 4 + 1]), Math.max(s.light[f * 4 + 2], s.light[f * 4 + 3])) * gain;
            if (best < 0.012F) {
                continue;
            }
            float r = colour[0] * s.tint[f * 3] * gain;
            float g = colour[1] * s.tint[f * 3 + 1] * gain;
            float b = colour[2] * s.tint[f * 3 + 2] * gain;
            for (int k = 0; k < 4; k++) {
                int o = f * 20 + k * 5;
                float x = s.corner[o];
                float y = s.corner[o + 1];
                float z = s.corner[o + 2];
                float i = s.light[f * 4 + k];
                i /= 1F + 0.30F * i * gain;   // the brightest corners bend over instead of being cut off at white
                Glow.v(m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
                        m.m02() * x + m.m12() * y + m.m22() * z + m.m32(), s.corner[o + 3], s.corner[o + 4], r * i, g * i, b * i);
            }
            Glow.quads++;
        }
    }
}
