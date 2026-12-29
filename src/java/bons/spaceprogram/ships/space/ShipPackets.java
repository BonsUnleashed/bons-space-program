package bons.spaceprogram.ships.space;

import kotlin.Unit;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function2;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraftforge.common.util.LogicalSidedProvider;
import net.minecraftforge.fml.LogicalSide;
import org.valkyrienskies.mod.common.networking.PacketEntityShipMotion;
import org.valkyrienskies.mod.common.networking.PacketMobShipRotation;
import org.valkyrienskies.mod.common.util.MinecraftPlayer;

/**
 * 2.14.0 (bug sweep T19): Valkyrien Skies answers its own packets on the network's thread, and there it moves whoever stands on
 * a ship, on the server, and what lies loose on one, in a player's game. The game does the same at the same time on its own
 * thread, and its lists of who is where are not made for that: a player was missing from them (T14), or the game stopped with
 * "Index -1 out of bounds". On a ship at 60 blocks a second somebody changes such a list all the time. The packets wait for
 * the game's own thread now, in the order they came in, as the game's own packets do. Already there (Bons and Furious brings the
 * same repair for the server's side): nothing to do.
 */
public final class ShipPackets {
    private ShipPackets() {
    }

    /** What the server does with a player's packet. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Function2 onServer(Function2 handler) {
        return (packet, who) -> {
            if (who instanceof MinecraftPlayer of && of.getPlayerEntityReference().get() instanceof ServerPlayer player) {
                MinecraftServer server = player.f_8924_;
                if (server != null && !server.m_18695_()) {   // isSameThread
                    server.m_201446_(() -> {                   // executeIfPossible, as for the game's own packets
                        if (player.f_8906_.m_6198_()) {        // connection.isAcceptingMessages
                            handler.invoke(packet, who);
                        }
                    });
                    return Unit.INSTANCE;
                }
            }
            return handler.invoke(packet, who);
        };
    }

    /** What a player's game does with the server's packet; only the two that touch what is in the world wait. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Function1 onClient(Function1 handler) {
        return packet -> {
            if (packet instanceof PacketEntityShipMotion || packet instanceof PacketMobShipRotation) {
                BlockableEventLoop<?> game = LogicalSidedProvider.WORKQUEUE.get(LogicalSide.CLIENT);
                if (!game.m_18695_()) {
                    game.m_201446_(() -> handler.invoke(packet));
                    return Unit.INSTANCE;
                }
            }
            return handler.invoke(packet);
        };
    }
}
