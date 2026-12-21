package bons.spaceprogram.logistics.compat;

import bons.spaceprogram.logistics.scoop.ScoopIntake;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4dc;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.EntityDraggingInformation;
import org.valkyrienskies.mod.common.util.EntityShipCollisionUtils;
import org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider;

/**
 * Valkyrien Skies calls, kept in one class that only loads with VS installed. Only the common (Level-typed)
 * VSGameUtilsKt overloads are called, never by reflection (the client overloads throw on a dedicated server).
 */
public final class VsBridge {
    /** Marker: the position is not in a shipyard, use the world path. */
    public static final ScoopIntake.Hit NOT_ON_SHIP = new ScoopIntake.Hit(Blocks.f_50016_.m_49966_(), BlockPos.f_121853_, false);

    private VsBridge() {
    }

    /** The scoop's look ahead from a ship: NOT_ON_SHIP outside shipyards, else the hit (or null when nothing is ahead). */
    public static ScoopIntake.Hit lookFromShip(Level level, BlockPos pos, Direction facing, int reach) {
        Ship ship = VSGameUtilsKt.getShipManagingPos(level, pos);
        if (ship == null) {
            return NOT_ON_SHIP;
        }
        Matrix4dc toWorld = ship.getShipToWorld();
        for (int k = 1; k <= reach; k++) {
            BlockPos sp = pos.m_5484_(facing, k);
            // 2.6.17 (bug sweep 2026-11-22, hardening): never read an unloaded shipyard cell (with reach <= 16 a ticking
            // scoop's neighbour chunks are always loaded, so this does not trigger today); nothing of the ship is there.
            BlockState own = level.m_46749_(sp) ? level.m_8055_(sp) : Blocks.f_50016_.m_49966_();
            if (!own.m_60795_()) {
                return new ScoopIntake.Hit(own, sp, true);
            }
            Vector3d w = toWorld.transformPosition(new Vector3d(sp.m_123341_() + 0.5, sp.m_123342_() + 0.5, sp.m_123343_() + 0.5));
            BlockPos wp = BlockPos.m_274561_(w.x, w.y, w.z);
            if (!level.m_46749_(wp)) {
                return null;
            }
            BlockState s = level.m_8055_(wp);
            if (!s.m_60795_()) {
                return new ScoopIntake.Hit(s, wp, false);
            }
        }
        return null;
    }

    /** The ship whose shipyard holds this position (loaded or not), or null in the world proper. */
    public static Ship shipAt(Level level, BlockPos pos) {
        return VSGameUtilsKt.getShipManagingPos(level, pos);
    }

    /** True while the ship with this id still owns the shipyard cell pos in that level. */
    public static boolean shipOwns(Level level, BlockPos pos, long id) {
        Ship ship = VSGameUtilsKt.getShipManagingPos(level, pos);
        return ship != null && ship.getId() == id;
    }

    /**
     * The level a ship is in now, or null when the ship no longer exists. Ships change worlds (Bons Space Ships' travel
     * between a planet and its star system keeps their shipyard cells), so a cargo pad on one follows its ship.
     */
    public static ServerLevel shipLevel(MinecraftServer server, long id) {
        ServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getAllShips().getById(id);
        if (ship == null) {
            return null;
        }
        try {
            return VSGameUtilsKt.getLevelFromDimensionId(server, ship.getChunkClaimDimension());
        } catch (RuntimeException badId) {
            return null;
        }
    }

    /** The name players know a ship by (its slug), or its id. */
    public static String shipName(Ship ship) {
        String slug = ship.getSlug();
        return slug == null || slug.isBlank() ? "#" + ship.getId() : slug;
    }

    /** True when any ship of this level's dimension, loaded or not, reaches into the box (VS keeps every ship's world box). */
    public static boolean anyShipIn(Level level, AABB box) {
        for (Ship ignored : VSGameUtilsKt.getShipsIntersecting(level, box)) {
            return true;
        }
        return false;
    }

    /**
     * True while Valkyrien Skies holds this entity still: it is near a ship whose shipyard chunks are not loaded (they load
     * only around players), and Valkyrien Skies cancels its movement so it cannot pass through that ship. False when the
     * installed Valkyrien Skies has no such check.
     */
    public static boolean heldByUnloadedShip(Entity entity) {
        try {
            return EntityShipCollisionUtils.isCollidingWithUnloadedShips(entity);
        } catch (LinkageError notThisVersion) {
            return false;
        }
    }

    /** On (or inside) a ship: stood on one within 40 ticks, or inside a ship's world box. */
    public static boolean onShip(ServerPlayer player) {
        if (player instanceof IEntityDraggingInformationProvider provider) {
            EntityDraggingInformation info = provider.getDraggingInformation();
            if (info.getLastShipStoodOn() != null && info.getTicksSinceStoodOnShip() <= 40) {
                return true;
            }
        }
        AABB box = player.m_20191_().m_82400_(0.5);
        for (Ship ignored : VSGameUtilsKt.getShipsIntersecting(player.m_9236_(), box)) {
            return true;
        }
        return false;
    }
}
