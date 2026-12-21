package bons.spaceprogram.logistics.client;

import earth.terrarium.adastra.api.planets.Planet;
import earth.terrarium.adastra.common.menus.PlanetsMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Client (F13 fallback): may the planet menu's station "+" be shown for this planet? Only when a space station recipe
 * exists for its orbit dimension and the server has that dimension (the client knows the server's level list).
 * Earth's ad_astra:earth_orbit, removed in this pack, fails the second test if its orbit is ever not rewritten.
 */
public final class StationButton {
    private StationButton() {
    }

    public static boolean buildable(PlanetsMenu menu, Planet planet) {
        ResourceKey<Level> orbit = planet.orbitIfPresent();
        if (menu.ingredients().get(orbit) == null) {
            return false;
        }
        ClientPacketListener connection = Minecraft.m_91087_().m_91403_();
        return connection == null || connection.m_105151_().contains(orbit);
    }
}
