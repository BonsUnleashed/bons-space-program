package bons.spaceprogram.ships.space;

import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.lointain.cosmos.network.CosmosModVariables;
import net.lointain.cosmos.world.inventory.LandingSelectorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.network.NetworkHooks;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * PLAYER_MENU / AUTO_HISTORY landing: the ship's commander picks the landing spot in Cosmic Horizons' own landing
 * selector (its client screen writes the choice into the player's Cosmic Horizons variables as "*x|z~"). While the
 * commander chooses, Cosmic Horizons' own planet collision is switched off for that player (check_collision), so the
 * player is not pulled down alone. Only touched when Cosmic Horizons is installed (ShipTravel checks).
 *
 * <p>2.1.1 (SHIPS-03): CHOOSING holds every player whose flag this class switched off; each way out gives it back
 * (LandingChoosers forwards logout, death and dimension changes; sweep() catches a closed menu or a vanished ship), and a
 * player whose flag is still off at login, with no landing menu of ours, gets it back then.
 */
final class CosmicLanding {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** Players whose check_collision this class switched off and has not given back yet (server thread). */
    private static final Set<UUID> CHOOSING = new HashSet<>();

    private CosmicLanding() {
    }

    /** Cosmic Horizons' landing menu, remembering which ship it is for. */
    static final class ShipLandingMenu extends LandingSelectorMenu {
        final long shipId;

        ShipLandingMenu(int id, Inventory inventory, long shipId, BlockPos pos) {
            super(id, inventory, new FriendlyByteBuf(Unpooled.buffer()).m_130064_(pos));
            this.shipId = shipId;
        }
    }

    private static CosmosModVariables.PlayerVariables vars(Player player) {
        return player.getCapability(CosmosModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
    }

    /** The commander starts (true) or stops (false) choosing: Cosmic Horizons' own collision is off meanwhile. */
    static void choosing(ServerPlayer player, boolean choosing) {
        if (choosing) {
            CHOOSING.add(player.m_20148_());
        } else {
            CHOOSING.remove(player.m_20148_());
        }
        CosmosModVariables.PlayerVariables v = vars(player);
        if (v != null && v.check_collision == choosing) {
            v.check_collision = !choosing;
            v.syncPlayerVariables(player);
        }
    }

    static boolean isChoosing(ServerPlayer player) {
        return CHOOSING.contains(player.m_20148_());
    }

    /**
     * A commander who goes without a pick (logout, death, another dimension, menu closed, ship gone): planet entry back.
     * sync false = the player is leaving (logout, death), the value only has to be in the saved or copied capability.
     */
    static void giveBack(ServerPlayer player, boolean sync) {
        if (!CHOOSING.remove(player.m_20148_())) {
            return;
        }
        CosmosModVariables.PlayerVariables v = vars(player);
        if (v != null && !v.check_collision) {
            v.check_collision = true;
            if (sync) {
                v.syncPlayerVariables(player);
            }
        }
        if (sync && player.f_36096_ instanceof ShipLandingMenu) {
            player.m_6915_();
        }
    }

    /** Login: a flag left off by an interrupted landing menu (a crash, an earlier build, Starlance) is switched back on. */
    static void repairAtLogin(ServerPlayer player) {
        if (CHOOSING.contains(player.m_20148_())) {
            return;
        }
        CosmosModVariables.PlayerVariables v = vars(player);
        if (v != null && !v.check_collision) {
            v.check_collision = true;
            v.syncPlayerVariables(player);
            player.m_5661_(Component.m_237115_("bons_space_program.message.landing.collision_restored"), false);
            LOG.info("Bons Space Program [ships]: Cosmic Horizons' planet entry given back to {} (a landing menu had left it off)",
                    player.m_36316_().getName());
        }
    }

    /** Every second: a commander with no landing menu of ours open any more gets the flag back. */
    static void sweep(MinecraftServer server) {
        if (CHOOSING.isEmpty()) {
            return;
        }
        for (UUID id : List.copyOf(CHOOSING)) {
            ServerPlayer player = server.m_6846_().m_11259_(id);
            if (player == null) {
                CHOOSING.remove(id);   // gone without a logout event: its saved flag is repaired at the next login
            } else if (!(player.f_36096_ instanceof ShipLandingMenu)) {
                giveBack(player, true);
            }
        }
    }

    static boolean isOpenFor(ServerPlayer player, LoadedServerShip ship) {
        AbstractContainerMenu menu = player.f_36096_;
        return menu instanceof ShipLandingMenu m && m.shipId == ship.getId();
    }

    static void open(ServerPlayer player, LoadedServerShip ship) {
        if (isOpenFor(player, ship)) {
            return;
        }
        final long id = ship.getId();
        final BlockPos pos = player.m_20183_();
        NetworkHooks.openScreen(player, new MenuProvider() {
            @Override
            public Component m_5446_() {
                return Component.m_237113_("LandingSelector");
            }

            @Override
            public AbstractContainerMenu m_7208_(int windowId, Inventory inventory, Player p) {
                return new ShipLandingMenu(windowId, inventory, id, pos);
            }
        }, pos);
    }

    /** The ship left capture range: close its menu and give the player Cosmic Horizons' collision back. */
    static void release(ServerPlayer player, LoadedServerShip ship) {
        if (isOpenFor(player, ship)) {
            choosing(player, false);
            player.m_6915_();
        }
    }

    /** The chunk the commander picked for this ship, or null while still choosing. */
    static ChunkPos picked(ServerPlayer player, LoadedServerShip ship) {
        if (!isOpenFor(player, ship)) {
            return null;
        }
        CosmosModVariables.PlayerVariables v = vars(player);
        if (v == null || v.landing_coords == null) {
            return null;
        }
        String c = v.landing_coords;
        if (c.equals("^") || c.equals("=")) {
            return null;
        }
        int xs = c.indexOf('*');
        int zs = c.indexOf('|');
        int ze = c.indexOf('~');
        if (xs < 0 || zs < xs || ze < zs) {
            return null;
        }
        double x;
        double z;
        try {
            x = Double.parseDouble(c.substring(xs + 1, zs));
            z = Double.parseDouble(c.substring(zs + 1, ze));
        } catch (NumberFormatException bad) {
            v.landing_coords = "^";
            v.syncPlayerVariables(player);
            return null;
        }
        v.landing_coords = "^";
        v.syncPlayerVariables(player);
        choosing(player, false);
        return new ChunkPos(SectionPos.m_235865_(x), SectionPos.m_235865_(z));
    }
}
