package bons.spaceprogram.compat;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * HULL / COMPAT-01 (2.1.0): a ship roof shelters from acid rain. Ad Astra deals 3 acid damage every 10 ticks to a living
 * thing in a #ad_astra:has_acid_rain biome (Venus during a planet storm) when Level.isRainingAt holds at its feet or its
 * head (LivingEntityMixin.adastra$tick, javap). isRainingAt reads the world's heightmap, and a Valkyrien Skies ship keeps
 * its blocks in the shipyard, so a closed ship cabin gave no shelter. Ad Astra's AcidRainTickEvent (fired right before
 * that damage; any false = no damage) answers false here while a ship block that stops rain lies above the entity's head:
 * the vertical line from the head up through every ship whose world box it crosses is walked through that ship's voxels
 * in ship space (Bons Ship Rain Shelter's rule, on the server), and vanilla's MOTION_BLOCKING rule decides (blocks
 * movement or holds a fluid). Unloaded ship chunks count as open sky (nothing is ever loaded here). One answer per entity
 * lasts 10 ticks, the acid interval.
 */
public final class AcidShelter {
    /** How far above the head a ship can still be a roof (vanilla: any height; this keeps the box query small). */
    private static final double REACH = 384.0;
    private static final int MEMO_TICKS = 10;
    private static final Map<Entity, long[]> MEMO = new WeakHashMap<>();

    private AcidShelter() {
    }

    /** Ad Astra's AcidRainTickEvent (server thread): true = Ad Astra deals the acid damage; 2.21.0: without it OwnAir asks. */
    public static boolean tick(ServerLevel level, LivingEntity entity) {
        return !CompatConfig.acidRainShipShelter() || !sheltered(level, entity);
    }

    /** True when a ship block that stops rain is above the entity's head (cached 10 ticks per entity). */
    public static boolean sheltered(ServerLevel level, LivingEntity entity) {
        long now = level.m_46467_();
        long[] memo = MEMO.get(entity);
        if (memo != null && now >= memo[0] && now - memo[0] < MEMO_TICKS) {
            return memo[1] != 0L;
        }
        // 2.14.0 (bug sweep O2-1): on foot aboard a fast ship the server's own place lags behind the roof
        AABB moved = entity instanceof net.minecraft.server.level.ServerPlayer sp ? bons.spaceprogram.ships.helm.Aboard.box(sp) : null;
        boolean roof = moved == null ? roofAbove(level, entity.m_20185_(), entity.m_20191_().f_82292_, entity.m_20189_())
                : roofAbove(level, (moved.f_82288_ + moved.f_82291_) / 2.0, moved.f_82292_, (moved.f_82290_ + moved.f_82293_) / 2.0);
        MEMO.put(entity, new long[] {now, roof ? 1L : 0L});
        return roof;
    }

    /** The first ship block that stops rain above (x, headY, z), as "ship id at x y z", or null (/spaceprogram air). */
    public static String roofDescription(ServerLevel level, double x, double headY, double z) {
        for (Ship ship : VSGameUtilsKt.getShipsIntersecting(level, column(x, headY, z))) {
            BlockPos hit = firstStop(level, ship, x, headY, z);
            if (hit != null) {
                return "ship " + ship.getId() + " block " + hit.m_123341_() + " " + hit.m_123342_() + " " + hit.m_123343_();
            }
        }
        return null;
    }

    static boolean roofAbove(ServerLevel level, double x, double headY, double z) {
        for (Ship ship : VSGameUtilsKt.getShipsIntersecting(level, column(x, headY, z))) {
            if (firstStop(level, ship, x, headY, z) != null) {
                return true;
            }
        }
        return false;
    }

    private static AABB column(double x, double headY, double z) {
        return new AABB(x - 0.01, headY, z - 0.01, x + 0.01, headY + REACH, z + 0.01);
    }

    /**
     * Walks the world segment (x, top of the ship's world box .. headY, z) downward through the ship's voxels
     * (Amanatides-Woo in ship space) and returns the shipyard position of the first block that stops rain, or null.
     */
    private static BlockPos firstStop(ServerLevel level, Ship ship, double x, double headY, double z) {
        AABBdc box = ship.getWorldAABB();
        if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ() || box.maxY() <= headY) {
            return null;
        }
        double y0 = box.maxY();
        double y1 = Math.max(headY, box.minY());
        Matrix4dc m = ship.getWorldToShip();
        Vector3d a = m.transformPosition(x, y0, z, new Vector3d());
        Vector3d b = m.transformPosition(x, y1, z, new Vector3d());
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double dz = b.z - a.z;
        int ix = Mth.m_14107_(a.x);
        int iy = Mth.m_14107_(a.y);
        int iz = Mth.m_14107_(a.z);
        int sx = dx > 0 ? 1 : dx < 0 ? -1 : 0;
        int sy = dy > 0 ? 1 : dy < 0 ? -1 : 0;
        int sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        double tdx = sx != 0 ? Math.abs(1.0 / dx) : Double.POSITIVE_INFINITY;
        double tdy = sy != 0 ? Math.abs(1.0 / dy) : Double.POSITIVE_INFINITY;
        double tdz = sz != 0 ? Math.abs(1.0 / dz) : Double.POSITIVE_INFINITY;
        double tmx = sx > 0 ? (ix + 1 - a.x) * tdx : sx < 0 ? (a.x - ix) * tdx : Double.POSITIVE_INFINITY;
        double tmy = sy > 0 ? (iy + 1 - a.y) * tdy : sy < 0 ? (a.y - iy) * tdy : Double.POSITIVE_INFINITY;
        double tmz = sz > 0 ? (iz + 1 - a.z) * tdz : sz < 0 ? (a.z - iz) * tdz : Double.POSITIVE_INFINITY;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double t = 0.0;
        for (int n = 0; n < 2048 && t <= 1.0; n++) {
            if (stopsRain(loadedState(level, p.m_122178_(ix, iy, iz)))) {
                return p.m_7949_();
            }
            if (tmx <= tmy && tmx <= tmz) {
                t = tmx;
                tmx += tdx;
                ix += sx;
            } else if (tmy <= tmz) {
                t = tmy;
                tmy += tdy;
                iy += sy;
            } else {
                t = tmz;
                tmz += tdz;
                iz += sz;
            }
        }
        return null;
    }

    /** The block at a shipyard position if its chunk is loaded (never loads one), else null. */
    private static BlockState loadedState(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.m_7726_().m_7131_(pos.m_123341_() >> 4, pos.m_123343_() >> 4);
        return chunk == null ? null : chunk.m_8055_(pos);
    }

    /** Vanilla's MOTION_BLOCKING rule: blocks movement or holds a fluid (blocksMotion is deprecated but is that rule). */
    @SuppressWarnings("deprecation")
    static boolean stopsRain(BlockState s) {
        return s != null && !s.m_60795_() && (s.m_280555_() || !s.m_60819_().m_76178_());
    }

    static void clear() {
        MEMO.clear();
    }
}
