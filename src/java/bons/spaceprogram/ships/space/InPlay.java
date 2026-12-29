package bons.spaceprogram.ships.space;

/**
 * 2.14.0 (bug sweep T21): whether a player's game runs in the world they came to.
 *
 * <p>One movement packet after the accepted teleport used to be the proof (ArrivalHold, ArrivalShield, WonderSight). A game
 * ticks once in the new world and only then draws its first picture of it, and with a shader pack and a big pack of mods
 * that picture takes seconds: on 2026-12-26 a client sent its first packet at 09:59:03.4 and stood still until 09:59:08.0;
 * the ship was let go half a second into that and sank 65 blocks, and its pilot, on foot, was left in empty air above it.
 *
 * <p>A game that runs sends one at least every 20 ticks, also of a player who stands still (LocalPlayer.sendPosition; in a
 * seat every tick). So: movement packets without a break over PROOF ticks, counted from the first one after a break, and none
 * overdue now. Server thread only.
 */
public final class InPlay {
    /** More ticks than this between two packets: the game stood still. */
    private static final int BREAK = 40;
    /** Less than 20: the second packet of a player who stands still is proof enough. */
    private static final int PROOF = 15;

    private long first = -1;
    private long last = -1;

    /** A movement packet was handled with no teleport pending. */
    public void moved(long now) {
        if (last < 0 || now - last > BREAK) {
            first = now;
        }
        last = now;
    }

    /** The game that accepted the move here at tick {@code accepted} runs. The packet that answers the teleport does not count. */
    public boolean runs(long accepted, long now) {
        return last >= 0 && now - last <= BREAK && last - Math.max(first, accepted + 2) >= PROOF;
    }
}
