package bons.spaceprogram.ships.space;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * SHIPS-03 (2.1.1): while a ship's commander picks a landing spot (PLAYER_MENU / AUTO_HISTORY), Cosmic Horizons' own planet
 * collision is switched off for that player (check_collision). Cosmic Horizons saves the flag with the player, copies it
 * to the respawned player and never sets it back (javap 2026-10-16: only CollisionDetectorProcedure reads it, nothing in
 * Cosmic Horizons writes false), so every way a commander can go without a pick gives it back here: logging out, dying,
 * another dimension, the menu closed, the ship gone, a new commander (ShipTravel). A player whose flag an earlier build
 * (or Starlance) left off gets it back at the next login. The landing menu itself is in CosmicLanding; this class only
 * forwards the server's events, and does nothing without Cosmic Horizons.
 */
public final class LandingChoosers {
    private static final int SWEEP_TICKS = 20;

    private LandingChoosers() {
    }

    public static void loggedOut(ServerPlayer player) {
        if (SpaceWorlds.cosmosLoaded()) {
            CosmicLanding.giveBack(player, false);
            CosmicLandingHold.loggedOut(player);   // 2.6.8 (T1): a landing still waiting for its spot is not made
        }
        // 2.6.17 (bug sweep B4): no ship's landing record keeps a player who left (PLAYER_MENU / AUTO_HISTORY). It held the
        // whole ServerPlayer (inventory, connection) until that ship was next in capture range or the server stopped; with
        // the commander gone ShipTravel picks the next one as for a commander who died (planet entry was given back above).
        for (org.valkyrienskies.core.api.ships.LoadedServerShip ship
                : org.valkyrienskies.mod.common.VSGameUtilsKt.getShipObjectWorld(player.f_8924_).getLoadedShips()) {
            LandingRecord record = LandingRecord.peek(ship);
            if (record != null && record.commander == player) {
                record.commander = null;
            }
        }
    }

    public static void died(ServerPlayer player) {
        if (SpaceWorlds.cosmosLoaded()) {
            CosmicLanding.giveBack(player, false);
        }
    }

    public static void changedDimension(ServerPlayer player) {
        if (SpaceWorlds.cosmosLoaded()) {
            CosmicLanding.giveBack(player, true);
        }
    }

    public static void loggedIn(ServerPlayer player) {
        if (SpaceWorlds.cosmosLoaded()) {
            CosmicLanding.repairAtLogin(player);
        }
    }

    /** Server tick end: a commander whose landing menu is no longer open (closed, or its ship gone) gets the flag back. */
    public static void tick(MinecraftServer server) {
        if (server.m_129921_() % SWEEP_TICKS == 0 && SpaceWorlds.cosmosLoaded()) {
            CosmicLanding.sweep(server);
            CosmicLandingHold.tick(server);
        }
    }

    /** 2.6.8 (T1): the server stopped; landings waiting for their spot end with it. */
    public static void stopped() {
        if (SpaceWorlds.cosmosLoaded()) {
            CosmicLandingHold.stopped();
        }
    }
}
