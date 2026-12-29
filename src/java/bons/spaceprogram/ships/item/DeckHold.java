package bons.spaceprogram.ships.item;

import bons.spaceprogram.ships.ShipsConfig;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.Ship;

/**
 * 2.14.0 (bug sweep T3): the deck of a ship its helm flies holds those aboard where nothing weighs anything
 * ({@link DeckStance} says how). Players on their own client, animals on the server, once a tick after they have moved.
 * While the deck has somebody in reach, magnetic boots and gravity inducers leave them to it: another pull straight down
 * would only drag them along a steep deck.
 */
public final class DeckHold {
    private static final Map<LivingEntity, Held> CLIENT = new WeakHashMap<>();
    private static final Map<LivingEntity, Held> SERVER = new WeakHashMap<>();

    private static final class Held {
        final DeckStance stance = new DeckStance();
        long ship;
        int at = Integer.MIN_VALUE;
    }

    private DeckHold() {
    }

    private static Map<LivingEntity, Held> all(LivingEntity entity) {
        return entity.m_9236_().f_46443_ ? CLIENT : SERVER;
    }

    /** @param legs who decides where it goes: the entity itself, or the player who rides it */
    public static void tick(Level level, LivingEntity entity, LivingEntity legs, Ship ship) {
        if (entity.f_19794_ || entity.m_20159_() || entity.m_5803_() || entity instanceof Player p && p.m_150110_().f_35935_) {
            all(entity).remove(entity);
            return;
        }
        lands(entity);
        Held held = all(entity).computeIfAbsent(entity, e -> new Held());
        if (held.ship != ship.getId()) {
            held.stance.letGo();
            held.ship = ship.getId();
        }
        Vector3d pos = new Vector3d(entity.m_20185_(), entity.m_20186_(), entity.m_20189_());
        Vec3 v = entity.m_20184_();
        Vector3d own = new Vector3d(v.f_82479_, v.f_82480_, v.f_82481_);
        double half = 0.5 * entity.m_20205_();
        double high = entity.m_20206_();
        Vector3d walk = walk(entity, legs);
        boolean stands = !(entity instanceof FlyingAnimal || entity instanceof FlyingMob || entity.m_21255_() || entity.m_20069_() || climbs(entity, walk, ship));
        int result = held.stance.step(ship.getTransform().getShipToWorld(), ship.getTransform().getWorldToShip(), pos, own, half, high, walk, stands,
                MagnetBootItem.ticksSinceJump(entity), ShipsConfig.get(ShipsConfig.MAGNET_BOOT_DISTANCE), ShipsConfig.get(ShipsConfig.MAGNET_BOOT_MAX_FORCE),
                new Around(level, entity, half, high));
        if (result == DeckStance.OUT) {
            held.at = Integer.MIN_VALUE;
            return;
        }
        held.at = entity.f_19797_;
        if (pos.distanceSquared(entity.m_20185_(), entity.m_20186_(), entity.m_20189_()) > 1.0e-10) {
            entity.m_6034_(pos.x, pos.y, pos.z);
        }
        entity.m_20334_(own.x, own.y, own.z);
        if (result == DeckStance.HELD) {
            entity.m_6853_(true);
            entity.f_19789_ = 0.0F;
        }
    }

    /**
     * 2.14.0 (bug sweep T7): what stands falls no further. The game sets the speed of a fall back when something lands, but
     * Valkyrien Skies ends Entity.move before that whenever its contact also pushes sideways, as on a tilted deck or beside a block of
     * the ship. A pull straight down then added up tick by tick, to one and a half blocks a tick after a second and a half, and
     * whoever walked about on a deck that lay 35 to 42 degrees over went through it. For everything that pulls down on a ship.
     */
    public static void lands(Entity entity) {
        Vec3 v = entity.m_20184_();
        if (entity.m_20096_() && v.f_82480_ < 0.0) {
            entity.m_20334_(v.f_82479_, 0.0, v.f_82481_);
        }
    }

    /** On its way up or down a ladder, while the deck is not so steep that a ladder leads along it. */
    private static boolean climbs(LivingEntity entity, Vector3d walk, Ship ship) {
        return walk != null && entity.m_6147_() && ship.getTransform().getShipToWorld().transformDirection(new Vector3d(0.0, 1.0, 0.0)).normalize().y > 0.5;
    }

    /** Where the legs carry the entity in a tick on level ground once it is up to speed (LivingEntity.travel), or null. */
    private static Vector3d walk(LivingEntity entity, LivingEntity legs) {
        double side = legs.f_20900_;
        double ahead = legs.f_20902_;
        double much = Math.sqrt(side * side + ahead * ahead);
        if (much < 1.0e-3) {
            return null;
        }
        double k = 2.2 * entity.m_6113_() / Math.max(1.0, much);
        double yaw = Math.toRadians(entity.m_146908_());
        return new Vector3d((side * Math.cos(yaw) - ahead * Math.sin(yaw)) * k, 0.0, (ahead * Math.cos(yaw) + side * Math.sin(yaw)) * k);
    }

    private static Held fresh(LivingEntity entity) {
        Held held = all(entity).get(entity);
        return held != null && held.at != Integer.MIN_VALUE && entity.f_19797_ - held.at <= 1 && entity.f_19797_ >= held.at ? held : null;
    }

    /** A deck has this one in reach: it holds it or pulls it. */
    public static boolean has(LivingEntity entity) {
        return fresh(entity) != null;
    }

    /** Where the deck of {@code ship} holds the feet, in the ship's coordinates, or null. */
    public static Vector3dc spot(LivingEntity entity, long ship) {
        Held held = fresh(entity);
        return held != null && held.ship == ship ? held.stance.spot() : null;
    }

    /** How far above the deck the feet of an upright body are on this ship as it lies, in the ship's own blocks. */
    public static double lift(LivingEntity entity, Ship ship) {
        Vector3d up = ship.getTransform().getShipToWorld().transformDirection(new Vector3d(0.0, 1.0, 0.0));
        double scale = up.length();
        return DeckStance.lift(up.div(scale), 0.5 * entity.m_20205_() / scale, entity.m_20206_() / scale);
    }

    /** How far below the feet a deck counts as the one they stood on. */
    private static final double STOOD = 2.0;

    /**
     * 2.14.0 (bug sweep T14): {@code ship} is about to jump and will lie as {@code after} says: where the feet that are at {@code on}
     * (the ship's coordinates) belong then, or null: they stay ({@link DeckStance#stands}). Asked while the ship is still here.
     */
    public static Vector3d stands(Level level, LivingEntity entity, Vector3dc on, Ship ship, Quaterniondc after) {
        if (entity.f_19794_ || entity.m_20159_() || entity.m_5803_() || entity.m_20069_() || entity.m_21255_() || entity.m_6147_()
                || entity instanceof FlyingAnimal || entity instanceof FlyingMob || entity instanceof Player p && p.m_150110_().f_35935_) {
            return null;
        }
        Vector3d up = ship.getTransform().getShipToWorld().transformDirection(new Vector3d(0.0, 1.0, 0.0));
        double scale = up.length();
        double half = 0.5 * entity.m_20205_() / scale;
        double high = entity.m_20206_() / scale;
        Vector3d[] world = {after.transformInverse(new Vector3d(1.0, 0.0, 0.0)), after.transformInverse(new Vector3d(0.0, 1.0, 0.0)),
                after.transformInverse(new Vector3d(0.0, 0.0, 1.0))};
        return DeckStance.stands(on, up.div(scale), world, half, high, STOOD, new Around(level, entity, half, high));
    }

    private record Around(Level level, LivingEntity entity, double half, double high) implements DeckStance.Blocks {
        @Override
        public void each(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, DeckStance.Box taker) {
            for (VoxelShape shape : level.m_186434_(entity, new AABB(minX, minY, minZ, maxX, maxY, maxZ))) {
                shape.m_83286_(taker::take);
            }
        }

        @Override
        public boolean clear(Vector3dc feet) {
            double w = half - 1.0e-3;
            for (VoxelShape shape : level.m_186434_(entity, new AABB(feet.x() - w, feet.y() + 1.0e-3, feet.z() - w, feet.x() + w, feet.y() + high - 1.0e-3, feet.z() + w))) {
                if (!shape.m_83281_()) {
                    return false;
                }
            }
            return true;
        }
    }
}
