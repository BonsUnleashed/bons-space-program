package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.primitives.AABBd;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.core.api.ships.properties.IShipActiveChunksSet;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.mixinducks.feature.tickets.PlayerKnownShipsDuck;

/**
 * 2.1.1: Valkyrien Skies' hold on entities beside ships that are not loaded, narrowed to the hull (VsUnloadedShipHoldMixin).
 *
 * <p>Valkyrien Skies 2.4.11 (EntityShipCollisionUtils.isCollidingWithUnloadedShips, javap 2026-10-15) cancels the move of
 * any entity that overlaps the world image of a ship's ACTIVE shipyard chunks (whole 16 x 16 columns, measured about 32
 * blocks around a small ship, from 16 blocks below to 16 above its blocks) while those chunks are not loaded, and rejects
 * a player's movement packets there ("moved while colliding with unloaded ships!"). Shipyard chunks load only around
 * players, so with nobody near a parked ship it froze every cargo lander, mob and item in that whole band (the 2.1.0 gate
 * B1), and at login it holds players who are only near a ship, not on it.
 *
 * <p>Here only ships whose real world box, grown by vs_hold_margin blocks plus the entity's speed (players: 6 blocks more,
 * their movement packets move further), touches the entity are considered; for those, Valkyrien Skies' own test decides
 * unchanged: held while any active shipyard chunk under the entity's box (in ship space, one block more) is not loaded,
 * and a player is held by a ship the server has not sent that player yet. Server side only: a client's own hold (its ship
 * world not yet synced with the server) stays Valkyrien Skies'.
 *
 * <p>2.6.12 (space sweep 6 F5): 2.1.1 let a player go past a ship the server had not sent them yet. Valkyrien Skies 2.4.11
 * does the opposite (javap of EntityShipCollisionUtils.isCollidingWithUnloadedShips$lambda$3: an unknown ship fails the
 * per-ship test, so the player is held): it is its guard against falling through a deck the player's game does not have
 * yet, at login and after a jump. That guard is back; only ships whose hull is near the player still count.
 */
public final class ShipHold {
    private static final double PLAYER_EXTRA = 6.0;

    private ShipHold() {
    }

    /** The narrowed answer, or null to let Valkyrien Skies decide (switched off, or not a server level). */
    public static Boolean held(Entity entity) {
        if (!ShipsConfig.on(ShipsConfig.VS_HOLD_NEAR_HULL_ONLY)) {
            return null;
        }
        Level level = entity.m_9236_();
        if (!(level instanceof ServerLevel)) {
            return null;
        }
        AABB box = entity.m_20191_();
        double margin = ShipsConfig.get(ShipsConfig.VS_HOLD_MARGIN) + entity.m_20184_().m_82553_();
        if (entity instanceof Player) {
            margin += PLAYER_EXTRA;
        }
        AABBd own = null;
        for (Ship ship : VSGameUtilsKt.getShipsIntersecting(level, box.m_82400_(margin))) {
            if (!VSGameUtilsKt.getDimensionId(level).equals(ship.getChunkClaimDimension())) {
                continue;
            }
            if (entity instanceof PlayerKnownShipsDuck known && !known.vs_isKnownShip(ship.getId())) {
                return true;   // 2.6.12 (F5), as Valkyrien Skies: held beside a ship this player has not been sent yet
            }
            if (own == null) {
                own = new AABBd(box.f_82288_, box.f_82289_, box.f_82290_, box.f_82291_, box.f_82292_, box.f_82293_);
            }
            if (!allChunksLoaded(ship, own, level)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 2.14.0 (bug sweep T9): whoever is held falls no faster meanwhile. Only the move is called off, so the speed of the fall went on
     * growing tick by tick; half a second of that on a deck that lies 40 degrees over, and once the ship's chunks were there two of
     * three went through it. A player on the server only answers to their own game, where this runs as well.
     */
    public static void stopFall(Entity entity) {
        Vec3 v = entity.m_20184_();
        if (v.f_82480_ < 0.0 && !(entity instanceof Player && !entity.m_9236_().f_46443_)) {
            entity.m_20334_(v.f_82479_, 0.0, v.f_82481_);
        }
    }

    /** Valkyrien Skies' areAllChunksLoaded: every active shipyard chunk under the entity's box (ship space) is loaded. */
    private static boolean allChunksLoaded(Ship ship, AABBd worldBox, Level level) {
        AABBd b = new AABBd(worldBox).transform(ship.getWorldToShip());
        int x0 = (Mth.m_14107_(b.minX - 1.0E-7) - 1) >> 4;
        int x1 = (Mth.m_14107_(b.maxX + 1.0E-7) + 1) >> 4;
        int z0 = (Mth.m_14107_(b.minZ - 1.0E-7) - 1) >> 4;
        int z1 = (Mth.m_14107_(b.maxZ + 1.0E-7) + 1) >> 4;
        IShipActiveChunksSet active = ship.getActiveChunksSet();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (active.contains(x, z) && level.m_7925_(x, z) == null) {
                    return false;
                }
            }
        }
        return true;
    }
}
