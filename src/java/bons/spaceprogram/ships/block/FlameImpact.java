package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.helm.Aboard;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.enchantment.ProtectionEnchantment;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * thruster_flame_impact, Starlance's exhaust effects, for the thruster (reach 8 at full power, up to 3 fire damage, push
 * 0.1) and the powerful thruster (8, 5, 0.3), every tick while they fire: along the exhaust the first block hit is lit
 * (each open neighbour 2.5 % chance of fire), primed if TNT, and water or flowing fluid there evaporates; entities in
 * the flame are pushed along it and set on fire, harder near the nozzle. Differences: the flame length and its strength
 * follow the actual power (Starlance burned at full strength near the nozzle at any power); one ray decides both the
 * block hit and how far the flame reaches entities (Starlance's entity box ignored ship hulls, so it burned through the
 * own deck); vents let the flame through on ships too.
 */
final class FlameImpact {
    private static final double FIRE_CHANCE = 0.025;
    private static final double ONE_SEARCH_MAX_VOLUME = 1.0e6;
    /** What a flame can touch: no spectators, and nothing that ignores pushes while being fire-immune. */
    private static final java.util.function.Predicate<Entity> FLAMMABLE = e -> !e.m_5833_() && !(e.m_7752_() == PushReaction.IGNORE && e.m_5825_());

    private FlameImpact() {
    }

    static void tick(ServerLevel level, ThrusterGroup group, double power, double scale, LoadedServerShip ship) {
        double reach = group.kind.flameReach * power * scale;
        int count = group.members.size();
        if (reach <= 0.0 || count == 0) {
            return;
        }
        Matrix4dc toWorld = ship == null ? null : ship.getShipToWorld();
        Direction exhaust = group.exhaust();
        Vector3d dirW = new Vector3d(exhaust.m_122429_(), exhaust.m_122430_(), exhaust.m_122431_());
        if (toWorld != null) {
            toWorld.transformDirection(dirW).normalize();
        }
        // every member's ray first (blocks hit, flame lengths), then ONE entity search over all flame columns: the same
        // entities as one search per member (each found entity is checked against each member's column box as the
        // search would), for one search per group instead of one per thruster
        // 2.6.1 (C8): a big thruster (one member, its core) flames from the middle of the whole engine through its
        // size x size nozzle, and its own blocks do not stop the ray.
        // 2.6.12 (space sweep 6 B8): that nozzle is size x size columns of one block, each with its own ray (one ray from
        // the middle decided the whole 3 x 3 flame, so a one-block gap on its line let the flame through eight covered
        // cells). Only the middle column scorches the block it hits, as the one ray did, so fire and TNT are as before.
        int size = group.kind.size();
        double half = size * 0.5;
        int lo = -(size / 2);
        Direction[] across = across(exhaust);
        int columns = count * size * size;
        Vec3[] nozzles = new Vec3[columns];
        AABB[] boxes = new AABB[columns];
        double[] lengths = new double[columns];
        Vector3d c = new Vector3d();
        Vector3d nozzle = new Vector3d();
        AABB all = null;
        int col = 0;
        for (int i = 0; i < count; i++) {
            BlockPos pos = group.members.get(i).m_58899_();
            BlockState state = group.members.get(i).m_58900_();
            Vector3d middle = ThrusterShape.centre(pos, state);
            for (int a = lo; a < lo + size; a++) {
                for (int b = lo; b < lo + size; b++) {
                    c.set(middle).add(across[0].m_122429_() * a + across[1].m_122429_() * b,
                            across[0].m_122430_() * a + across[1].m_122430_() * b, across[0].m_122431_() * a + across[1].m_122431_() * b);
                    nozzle.set(c).add(exhaust.m_122429_() * half, exhaust.m_122430_() * half, exhaust.m_122431_() * half);
                    if (toWorld != null) {
                        toWorld.transformPosition(c);
                        toWorld.transformPosition(nozzle);
                    }
                    Vec3 from = new Vec3(c.x, c.y, c.z);
                    // 2.6.12 (space sweep 6 B2): the ray ends where the loaded world ends
                    double free = loadedReach(level, from, dirW, reach);
                    double length = free;
                    if (free > 0.0) {
                        Vec3 to = new Vec3(c.x + dirW.x * free, c.y + dirW.y * free, c.z + dirW.z * free);
                        BlockHitResult hit = clip(level, from, to, pos, state);
                        if (hit.m_6662_() == HitResult.Type.BLOCK) {
                            length = Math.min(free, hit.m_82450_().m_82554_(from));
                            if (a == 0 && b == 0) {
                                scorch(level, hit);
                            }
                        }
                    }
                    // the flame column: this cell of the nozzle's face swept along the exhaust for the reached length
                    Vec3 n = new Vec3(nozzle.x, nozzle.y, nozzle.z);
                    double sweep = Math.max(0.0, length - half);
                    AABB box = new AABB(n.f_82479_, n.f_82480_, n.f_82481_, n.f_82479_ + dirW.x * sweep, n.f_82480_ + dirW.y * sweep,
                            n.f_82481_ + dirW.z * sweep).m_82400_(0.5);
                    nozzles[col] = n;
                    boxes[col] = box;
                    lengths[col] = length;
                    all = all == null ? box : all.m_82367_(box);
                    col++;
                }
            }
        }
        Map<Entity, Double> nearest = new HashMap<>();
        // 2.10.0: the server has the crew of a fast ship ticks behind it, in the flames of the engines that push it: they
        // were burned and thrown about while they stood on deck. Their place on the ship counts, not that one
        Map<Entity, AABB> aboard = new HashMap<>();
        for (ServerPlayer p : level.m_6907_()) {
            AABB bb = Aboard.box(p);
            if (bb != null) {
                aboard.put(p, bb);
            }
        }
        for (Map.Entry<Entity, AABB> crew : aboard.entrySet()) {
            AABB bb = crew.getValue();
            if (bb.m_82381_(all) && FLAMMABLE.test(crew.getKey())) {
                for (int i = 0; i < columns; i++) {
                    if (bb.m_82381_(boxes[i]) && inColumn(bb, nozzles[i], dirW, lengths[i] - half)) {
                        nearest.merge(crew.getKey(), Math.sqrt(bb.m_272282_(nozzles[i])), Math::min);
                    }
                }
            }
        }
        if (all.m_82362_() * all.m_82376_() * all.m_82385_() <= ONE_SEARCH_MAX_VOLUME) {
            for (Entity e : level.m_6249_(null, all, FLAMMABLE)) {
                if (aboard.containsKey(e)) {
                    continue;
                }
                AABB bb = e.m_20191_();
                for (int i = 0; i < columns; i++) {
                    if (bb.m_82381_(boxes[i]) && inColumn(bb, nozzles[i], dirW, lengths[i] - half)) {
                        nearest.merge(e, Math.sqrt(bb.m_272282_(nozzles[i])), Math::min);
                    }
                }
            }
        } else {
            // a group spread wider than any real ship: one search per column (Valkyrien Skies answers nothing for a
            // search box above 1e8 cubic blocks)
            for (int i = 0; i < columns; i++) {
                for (Entity e : level.m_6249_(null, boxes[i], FLAMMABLE)) {
                    if (!aboard.containsKey(e) && inColumn(e.m_20191_(), nozzles[i], dirW, lengths[i] - half)) {
                        nearest.merge(e, Math.sqrt(e.m_20191_().m_272282_(nozzles[i])), Math::min);
                    }
                }
            }
        }
        double maxPush = group.kind.flamePush;
        int maxDamage = group.kind.flameDamage;
        // strength = what is left of the current flame, relative to a full-power flame (Starlance used the full reach for
        // both, so a barely-lit thruster burned like a full one at the nozzle)
        double fullReach = group.kind.flameReach * scale;
        nearest.forEach((e, dist) -> {
            double k = (reach - dist) / fullReach;
            if (k <= 0.0) {
                return;
            }
            if (e.m_7752_() != PushReaction.IGNORE) {
                e.m_246865_(new Vec3(dirW.x * k * maxPush, dirW.y * k * maxPush, dirW.z * k * maxPush));
                if (e instanceof ServerPlayer p) {
                    p.f_8906_.m_9829_(new ClientboundSetEntityMotionPacket(p));
                }
            }
            if (!e.m_5825_()) {
                int burn = (int) (300 * k);
                if (e instanceof LivingEntity living) {
                    burn = ProtectionEnchantment.m_45138_(living, burn);
                }
                if (burn > 0) {
                    if (e instanceof Creeper creeper && !creeper.m_32311_()) {
                        creeper.m_32312_();
                    }
                    if (e.m_20094_() < burn) {
                        e.m_7311_(burn);
                    }
                    float damage = burn >= 270 ? 1 + Math.round((maxDamage - 1) * burn / 300.0f) : 1;
                    e.m_6469_(level.m_269111_().m_269549_(), damage);
                }
            }
        });
    }

    /**
     * Whether the entity's box reaches into the flame column (nozzle n, direction d, length from the NOZZLE). 2.6.7 (space
     * sweep 5 review S3): the callers passed the length from the engine's centre, half an engine longer than the column,
     * so a Heavy Nuclear Thruster firing onto a one-block deck burned the players in the room below it.
     */
    private static boolean inColumn(AABB bb, Vec3 n, Vector3d d, double length) {
        Vec3 c = bb.m_82399_();
        double along = (c.f_82479_ - n.f_82479_) * d.x + (c.f_82480_ - n.f_82480_) * d.y + (c.f_82481_ - n.f_82481_) * d.z;
        double half = Math.max(bb.m_82362_(), bb.m_82376_()) / 2.0;
        if (along < -half || along > length + half) {
            return false;
        }
        // 2.6.17 (bug sweep C1): also how far the entity is ACROSS the flame. The column box is axis-aligned, so on a ship
        // turned off the world axes it spans the whole square under the slanted flame: a powerful thruster on a ship yawed
        // 45 degrees burned and pushed entities 3.5 blocks beside its flame, a heavy nuclear one up to about 11. The radius
        // is the axis-aligned column's corner distance (0.5 per side plus the entity's half size, times sqrt 2), so on an
        // unturned ship every entity the box test passes still passes here.
        double px = c.f_82479_ - n.f_82479_ - d.x * along;
        double py = c.f_82480_ - n.f_82480_ - d.y * along;
        double pz = c.f_82481_ - n.f_82481_ - d.z * along;
        double r = (0.5 + half) * Math.sqrt(2.0);
        return px * px + py * py + pz * pz <= r * r;
    }

    /** 2.6.12 (B8): the two directions that span a nozzle face across {@code exhaust}. */
    private static Direction[] across(Direction exhaust) {
        return switch (exhaust.m_122434_()) {
            case X -> new Direction[] {Direction.UP, Direction.SOUTH};
            case Y -> new Direction[] {Direction.EAST, Direction.SOUTH};
            case Z -> new Direction[] {Direction.EAST, Direction.UP};
        };
    }

    /** How far before an unloaded chunk a shortened ray ends (the clip's block walk reaches a hair past its end point). */
    private static final double EDGE = 1.0e-3;

    /**
     * 2.6.12 (space sweep 6 B2): how far the ray from {@code from} along the unit vector {@code d} stays inside loaded
     * chunks, at most {@code reach}. The clip reads every block it passes, and on the server reading a block of a chunk
     * that is not loaded loads that chunk, or generates it, on the server thread: an exhaust pointing out of the loaded
     * area did that every tick it fired. Walks the chunk columns the ray crosses (a ray through a chunk corner needs both
     * side chunks, since the block walk may pass either).
     */
    static double loadedReach(ServerLevel level, Vec3 from, Vector3d d, double reach) {
        double x = from.f_82479_;
        double z = from.f_82481_;
        int cx = Mth.m_14107_(x) >> 4;
        int cz = Mth.m_14107_(z) >> 4;
        if (!level.m_7232_(cx, cz)) {
            return 0.0;
        }
        int stepX = d.x > 0.0 ? 1 : d.x < 0.0 ? -1 : 0;
        int stepZ = d.z > 0.0 ? 1 : d.z < 0.0 ? -1 : 0;
        double nextX = stepX == 0 ? Double.POSITIVE_INFINITY : ((stepX > 0 ? cx + 1 : cx) * 16.0 - x) / d.x;
        double nextZ = stepZ == 0 ? Double.POSITIVE_INFINITY : ((stepZ > 0 ? cz + 1 : cz) * 16.0 - z) / d.z;
        double deltaX = stepX == 0 ? Double.POSITIVE_INFINITY : 16.0 / Math.abs(d.x);
        double deltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : 16.0 / Math.abs(d.z);
        while (true) {
            double t = Math.min(nextX, nextZ);
            if (t >= reach) {
                return reach;
            }
            if (nextX < nextZ) {
                cx += stepX;
                nextX += deltaX;
            } else if (nextZ < nextX) {
                cz += stepZ;
                nextZ += deltaZ;
            } else {
                if (!level.m_7232_(cx + stepX, cz) || !level.m_7232_(cx, cz + stepZ)) {
                    return Math.max(0.0, t - EDGE);
                }
                cx += stepX;
                cz += stepZ;
                nextX += deltaX;
                nextZ += deltaZ;
            }
            if (!level.m_7232_(cx, cz)) {
                return Math.max(0.0, t - EDGE);
            }
        }
    }

    /** Ray from a thruster's centre along the exhaust: its own blocks, vents and non-colliding blocks let it through. */
    private static BlockHitResult clip(ServerLevel level, Vec3 from, Vec3 to, BlockPos self, BlockState selfState) {
        return level.m_45547_(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, null) {
            @Override
            public VoxelShape m_45694_(BlockState state, BlockGetter getter, BlockPos pos) {
                if (ThrusterShape.contains(self, selfState, pos) || state.m_60734_() instanceof SimpleShipBlocks.VentBlock) {
                    return Shapes.m_83040_();
                }
                return super.m_45694_(state, getter, pos);
            }
        });
    }

    /** The block the flame hits: TNT primes, open neighbours may catch fire, water and flowing fluid evaporate. */
    private static void scorch(ServerLevel level, BlockHitResult hit) {
        BlockPos pos = hit.m_82425_();
        BlockState state = level.m_8055_(pos);
        FluidState fluid = state.m_60819_();
        if (fluid.m_76178_()) {
            if (state.m_60734_() instanceof TntBlock) {
                TntBlock.m_57433_(level, pos);
                level.m_7731_(pos, Blocks.f_50016_.m_49966_(), 11);
                return;
            }
            for (Direction d : Direction.values()) {
                if (d == hit.m_82434_().m_122424_() || level.f_46441_.m_188500_() >= FIRE_CHANCE) {
                    continue;
                }
                BlockPos firePos = pos.m_121945_(d);
                // 2.6.12 (B2): the hit block may sit at the edge of the loaded world; never read past it
                if (!level.m_46805_(firePos)) {
                    continue;
                }
                BlockState there = level.m_8055_(firePos);
                if (there.m_60795_() || there.m_247087_()) {
                    level.m_7731_(firePos, BaseFireBlock.m_49245_(level, firePos), 3);
                }
            }
        } else if (!fluid.m_76170_() || fluid.m_76152_() == Fluids.f_76193_) {
            if (state.m_60734_() instanceof LiquidBlock) {
                level.m_7731_(pos, Blocks.f_50016_.m_49966_(), 3);
            } else if (state.m_60734_() instanceof BucketPickup pickup) {
                pickup.m_142598_(level, pos, state);
            }
        }
    }
}
