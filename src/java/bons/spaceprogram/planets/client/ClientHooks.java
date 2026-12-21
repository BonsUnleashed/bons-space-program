package bons.spaceprogram.planets.client;

import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Client-only setup, kept out of the mod class so a dedicated server never loads client classes. */
public final class ClientHooks {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");

    private ClientHooks() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            LOG.info("Bons Space Program [planets]: {} at logout; releasing them", SphereOwnership.stats());
            SphereOwnership.clear();
            SphereBatch.clearDecisions();
            PlanetContext.clear();   // 2.6.17 (bug sweep D2): the left world is not kept until the next one's first frame
        });
    }
}
