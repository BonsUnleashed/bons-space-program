package bons.spaceprogram.ships.space;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Moves an entity (with everything riding it) to another level, the way vanilla's own dimension change does it for
 * non-players (a fresh copy in the new level, the old one removed as CHANGED_DIMENSION) and through
 * ServerPlayer.teleportTo for players (Forge's travel event fires, the client gets a proper respawn). Riders are mounted
 * again afterwards.
 *
 * <p>2.4.0 (JOURNEY): every rider's destination is worked out from its own position, before anything moves ({@code to}
 * maps it: world positions travel with the ship group, shipyard positions stay). 2.3.0 added the rider's offset from its
 * vehicle to the vehicle's destination: for a player on a seat that lives in the ship's shipyard (Valkyrien Skies keeps the
 * player at world coordinates beside it) that offset was the whole distance between the world and the shipyard, and the
 * offset was not turned with the group either. A rider of a vehicle in the shipyard mounts again only once the ship stands
 * at its arrival point ({@code later}, ArrivalHold): Valkyrien Skies would place it by the ship's old position until then.
 */
final class EntityTravel {
    private EntityTravel() {
    }

    /** A rider to mount again on its vehicle once the ship is placed. */
    record Remount(Entity rider, Entity vehicle) {
        void mount() {
            if (!rider.m_213877_() && !vehicle.m_213877_() && rider.m_9236_() == vehicle.m_9236_() && rider.m_20202_() != vehicle) {
                rider.m_7998_(vehicle, true);
            }
        }
    }

    private record Rider(Entity entity, Vec3 destination) {
    }

    /**
     * 2.4.0 (JOURNEY, journey3 2026-10-23): Valkyrien Skies drags an entity that stood on a ship by that ship's movement since
     * the last tick (EntityDragger: ship.shipToWorld x ship.prevTickTransform.worldToShip, any dimension). A jump is such a
     * movement: the crew member we had just placed was moved a second time by the whole jump (y -2510 in the star system:
     * void damage, then the client put them back). The moved entity forgets the ship it stood on; standing on the deck in
     * the new world sets it again.
     */
    private static void forgetShip(Entity entity) {
        if (entity instanceof org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider p) {
            org.valkyrienskies.mod.common.util.EntityDraggingInformation info = p.getDraggingInformation();
            info.setLastShipStoodOn(null);
            info.setAddedMovementLastTick(new org.joml.Vector3d());
        }
    }

    /**
     * Move {@code entity} to {@code pos} in {@code to}, its riders to {@code dest} of their own positions. {@code later}: where
     * riders of a shipyard vehicle wait to be mounted again (null = at once).
     */
    static Entity move(Entity entity, ServerLevel to, Vec3 pos, Function<Entity, Vec3> dest, List<Remount> later) {
        if (entity instanceof net.minecraftforge.entity.PartEntity<?>) {
            return null;   // 2.6.12 (space sweep 6 F2): a body part travels with its parent, never as a mob of its own
        }
        List<Rider> riders = new ArrayList<>();
        for (Entity passenger : entity.m_20197_()) {
            riders.add(new Rider(passenger, dest.apply(passenger)));
        }
        Entity moved = null;
        if (entity instanceof ServerPlayer player) {
            if (player.m_5803_()) {
                BlockPos bed = player.m_21257_().orElse(null);
                player.m_6145_(true, true);   // 2.14.0: this teleport does not wake a sleeper (vanilla's others do)
                free(to, bed, player);
            }
            player.m_8999_(to, pos.f_82479_, pos.f_82480_, pos.f_82481_, player.m_146908_(), player.m_146909_());
            moved = player;
        } else if (entity.m_9236_() == to) {
            place(entity, entity, pos);
            moved = entity;
        } else {
            entity.m_20153_();
            Entity copy = entity.m_6095_().m_20615_(to);
            if (copy == null) {
                // 2.6.12 (space sweep 6 F4): it cannot exist in the new world; its riders, ejected above, still travel
                // (2.6.11 returned here and left them behind)
                LOG.warn("Bons Space Program [ships]: {} cannot be created in {}; it stays behind, its riders travel on",
                        net.minecraft.world.entity.EntityType.m_20613_(entity.m_6095_()), to.m_46472_().m_135782_());
            } else {
                copy.m_20361_(entity);
                place(copy, entity, pos);
                copy.m_5616_(entity.m_6080_());
                copy.m_5618_(entity.m_146908_());
                to.m_143334_(copy);
                entity.m_142467_(Entity.RemovalReason.CHANGED_DIMENSION);
                moved = copy;
            }
        }
        if (moved != null) {
            forgetShip(moved);
        }
        boolean shipyardVehicle = moved != null && VSGameUtilsKt.isBlockInShipyard(to, moved.m_20182_());
        for (Rider r : riders) {
            Entity rider;
            try {
                rider = move(r.entity, to, r.destination, dest, later);
            } catch (Throwable t) {
                if (t instanceof VirtualMachineError fatal) {
                    throw fatal;
                }
                // 2.6.12 (F4): one rider that cannot travel stays behind; its vehicle and the other riders go on
                LOG.error("Bons Space Program [ships]: a rider ({}) could not travel to {}; it stays behind",
                        net.minecraft.world.entity.EntityType.m_20613_(r.entity.m_6095_()), to.m_46472_().m_135782_(), t);
                continue;
            }
            if (rider == null || moved == null || rider.m_20202_() == moved) {
                continue;
            }
            if (later != null && shipyardVehicle) {
                later.add(new Remount(rider, moved));
            } else {
                rider.m_7998_(moved, true);
            }
        }
        return moved;
    }

    /** A ship's bed is in the new world by now: getting up freed the empty place it had been in, and nobody could lie down in it again. */
    private static void free(ServerLevel to, BlockPos bed, ServerPlayer player) {
        if (bed == null || !VSGameUtilsKt.isBlockInShipyard(to, bed)) {
            return;
        }
        BlockState state = to.m_8055_(bed);
        if (state.isBed(to, bed, player)) {
            state.setBedOccupied(to, bed, player, false);
        }
    }

    /**
     * Put {@code target} (the entity itself, or its copy in the new world) at {@code pos}, {@code source}'s destination.
     * 2.6.12 (space sweep 6 F8): a painting or item frame keeps its block. HangingEntity.setPos turns a position into the
     * block it lies in, and the centre of a painting 2 or 4 blocks high lies on a block edge: every jump moved such a
     * painting up a block until it popped off. Its block moves by the same offset as its centre instead (none for one
     * hanging in the shipyard, where everything stays put).
     */
    private static void place(Entity target, Entity source, Vec3 pos) {
        if (source instanceof net.minecraft.world.entity.decoration.HangingEntity hanging
                && target instanceof net.minecraft.world.entity.decoration.HangingEntity placed) {
            Vec3 offset = pos.m_82546_(source.m_20182_());
            Vec3 block = Vec3.m_82512_(hanging.m_31748_()).m_82549_(offset);
            placed.m_6034_(block.f_82479_, block.f_82480_, block.f_82481_);
            return;
        }
        target.m_7678_(pos.f_82479_, pos.f_82480_, pos.f_82481_, source.m_146908_(), source.m_146909_());
    }

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("Bons Space Program");
}
