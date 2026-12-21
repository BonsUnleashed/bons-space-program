package bons.spaceprogram.ships.space;

/**
 * 2.4.0 (JOURNEY): added to the server's player connection (ServerGamePacketListenerImpl) by ArrivalPacketMixin.
 * ServerPlayer.teleportTo into another level never sets isChangingDimension (only changeDimension does, javap 2026-10-23);
 * the connection's awaitingPositionFromClient is what tells that the client has not accepted a teleport yet.
 */
public interface ArrivalListener {
    /** A teleport was sent to this client and not accepted yet (awaitingPositionFromClient is set). */
    boolean bsp_ships$awaitingTeleport();
}
