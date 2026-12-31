package bons.spaceprogram;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * The mod's one network channel. Messages, in registration order: the magnetic boots key (client to server), a planet's
 * dust storm strength and the gravity bubble flag (server to client), 2.6.10: a mount rider's control keys (client to
 * server). Server and client run the same jar.
 */
public final class SpaceNetwork {
    // 2.10.0: "3" (the helm's messages; "2" is the unreleased re-entry branch's)
    private static final String PROTOCOL = "6";   // 2.21.0
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(BonsSpaceProgram.MOD_ID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static int next;

    private SpaceNetwork() {
    }

    /** The next free message index. */
    public static int nextId() {
        return next++;
    }

    static void register() {
        bons.spaceprogram.ships.Network.register();
        bons.spaceprogram.compat.CompatNetwork.register();
        bons.spaceprogram.thirdkind.MountNet.register();
        bons.spaceprogram.ships.helm.HelmNet.register();   // 2.10.0; always last, so the older messages keep their numbers
        bons.spaceprogram.frontier.FrontierNet.register();   // 2.19.0
        bons.spaceprogram.lifesupport.OwnAirNet.register();   // 2.21.0: the air where a player is, without Ad Astra
    }
}
