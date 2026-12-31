package bons.spaceprogram.ships.helm;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.21.0: whoever is aboard a fast ship never loses sight of it.
 *
 * <p>Valkyrien Skies takes a ship out of a player's game when it is more than 196 blocks (shipUnloadDistance) from where the server has that player. For
 * somebody aboard this is not a question of distance but of time. The physics has a thread of its own and goes on while the server stands still, to save the
 * world for example, and afterwards the server compares the ship's new place with the player's old one: on foot that is where their own game last said, in a
 * seat where the tick before had them. At 150 blocks a second a standstill of a little more than a second was enough. The player's game then had no ship any
 * more that could carry anybody: the ship flew on, and whoever walked its deck stayed behind in space.
 *
 * <p>Valkyrien Skies has a list of the ships each player always sees, however far away they are (VsiPlayer.getForceWatchingShips), and uses it for nothing
 * itself. The fast ship somebody is aboard is on it, for as long as they are aboard.
 */
public final class InSight {
    /** Slower than this (blocks per second) the server would have to stand still for ten seconds. */
    private static final double FAST = 20.0;
    /** What this class has put on whose list. */
    private static final Map<UUID, Long> KEPT = new HashMap<>();

    private InSight() {
    }

    /** Once a tick, when it is over. */
    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            Set<Long> always = VSGameUtilsKt.getPlayerWrapper(player).getForceWatchingShips();
            long on = aboard(player);
            Long had = KEPT.get(player.m_20148_());
            if (had != null && had != on) {
                always.remove(had);
                KEPT.remove(player.m_20148_());
            }
            if (on >= 0L && always.add(on)) {   // a player who comes back into the game has a new, empty list
                KEPT.put(player.m_20148_(), on);
            }
        }
    }

    public static void stopped() {
        KEPT.clear();
    }

    /** The fast ship this player is aboard, on foot, in a seat of it or on an animal it carries; or -1. */
    private static long aboard(ServerPlayer player) {
        ServerLevel level = player.m_284548_();
        Entity root = player.m_20201_();
        LoadedServerShip ship = root == player ? null : VSGameUtilsKt.getLoadedShipManagingPos(level, root.m_20185_(), root.m_20186_(), root.m_20189_());
        if (ship == null) {
            long id = Aboard.carrier(root);
            ship = id < 0L ? null : VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips().getById(id);
        }
        return ship != null && ship.getVelocity().lengthSquared() > FAST * FAST ? ship.getId() : -1L;
    }
}
