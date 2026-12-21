package bons.spaceprogram.planets;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * The planets part of Bons Space Program (was Bons Round Planets 1.1.0): Cosmic Horizons draws every planet, moon, sun,
 * cloud layer and atmosphere as a cube. This turns those cubes into spheres with the same textures and Cosmic Horizons'
 * own lighting, and makes the places where you enter a planet (on foot or in a rocket) follow the round shape too (ships
 * follow it through the ships part).
 */
public final class BonsRoundPlanets {
    public static final String MOD_ID = bons.spaceprogram.BonsSpaceProgram.MOD_ID;

    private BonsRoundPlanets() {
    }

    public static void init(IEventBus mod) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            bons.spaceprogram.planets.client.ClientHooks.init();
        }
    }
}
