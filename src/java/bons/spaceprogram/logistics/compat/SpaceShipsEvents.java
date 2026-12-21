package bons.spaceprogram.logistics.compat;

import bons.spaceprogram.logistics.advancement.SpaceTriggers;
import bons.spaceprogram.ships.api.ShipTravelEvent;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.mod.common.util.EntityDraggingInformation;
import org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider;

/**
 * Space Program "a ship in space" / "a ship landing on the Moon": Bons Space Ships posts ShipTravelEvent on the Forge bus
 * for every ship it moves between a planet and its star system (still in the old level; Starlance's PreShipTravelEvent
 * until 1.1.0); everyone aboard then (inside the ship's world box + 4, or stood on it within 40 ticks) gets ship_travel
 * with direction and target dimension.
 */
public final class SpaceShipsEvents {
    private SpaceShipsEvents() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.MONITOR, false, ShipTravelEvent.PlanetToSpace.class,
                e -> award(e.getShip(), e.getOldLevel(), "to_space", e.getSpace()));
        MinecraftForge.EVENT_BUS.addListener(EventPriority.MONITOR, false, ShipTravelEvent.SpaceToPlanet.class,
                e -> award(e.getShip(), e.getOldLevel(), "to_planet", e.getPlanet()));
    }

    private static void award(ServerShip ship, ResourceKey<Level> from, String direction, ResourceKey<Level> target) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || ship == null) {
            return;
        }
        ServerLevel level = server.m_129880_(from);
        if (level == null) {
            return;
        }
        AABBdc box = ship.getWorldAABB();
        long id = ship.getId();
        boolean vs = ModList.get().isLoaded("valkyrienskies");
        for (ServerPlayer p : level.m_6907_()) {
            boolean aboard = box != null && p.m_20185_() >= box.minX() - 4 && p.m_20185_() <= box.maxX() + 4 && p.m_20186_() >= box.minY() - 4
                    && p.m_20186_() <= box.maxY() + 4 && p.m_20189_() >= box.minZ() - 4 && p.m_20189_() <= box.maxZ() + 4;
            if (!aboard && vs && p instanceof IEntityDraggingInformationProvider provider) {
                EntityDraggingInformation info = provider.getDraggingInformation();
                aboard = info.getLastShipStoodOn() != null && info.getLastShipStoodOn() == id && info.getTicksSinceStoodOnShip() <= 40;
            }
            if (aboard) {
                SpaceTriggers.SHIP_TRAVEL.fire(p, Map.of("direction", direction, "dimension", target.m_135782_().toString()));
            }
        }
    }
}
