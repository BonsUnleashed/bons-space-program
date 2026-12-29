package bons.spaceprogram.wonders;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

/** What {@link WonderSight} asks of the mod that draws far terrain (compat.DhFarView: Distant Horizons). No class of it here. */
public interface FarView {
    /** Far terrain is kept for this level. */
    boolean open(ServerLevel level);

    /** This player's game draws far terrain and is ready to receive some. */
    boolean sees(ServerLevel level, ServerPlayer player);

    /** Those of these chunks whose far terrain is not on disk as the real chunks look (answered off the server thread). */
    CompletableFuture<List<ChunkPos>> missing(ServerLevel level, Collection<ChunkPos> chunks);

    /** Has the far terrain of these chunks made from the real ones, whatever it was busy with there; those not loaded are left out. */
    void offer(ServerLevel level, Collection<ChunkPos> chunks);

    /** Whether some far terrain, however coarse, is there in all these chunks: asked in this order up to the first one without (off the server thread). */
    CompletableFuture<Boolean> land(ServerLevel level, List<ChunkPos> chunks);

    /** Sends it to this player; nothing to do where player and server share one store (singleplayer). */
    void send(ServerLevel level, ServerPlayer player, Collection<ChunkPos> chunks);
}
