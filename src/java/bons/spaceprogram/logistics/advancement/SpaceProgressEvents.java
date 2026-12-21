package bons.spaceprogram.logistics.advancement;

import bons.spaceprogram.logistics.SpaceConfig;
import earth.terrarium.adastra.api.systems.OxygenApi;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

/**
 * Server-side checks for two Space Program criteria. Warp: Cosmic Horizons' planet selector buttons (handled through
 * PlanetSelectorButtonMessage.handleButtonAction, hooked by CosmicWarpMixin) teleport the player and re-mount the
 * rocket later, so a press is remembered and counts once the player changed dimension or moved warp_min_distance
 * within warp_window_ticks. Cabin: every cabin_check_ticks, a player in an airless world, on a Valkyrien Skies ship,
 * with breathable air at his eyes (Bons Space Life Support makes Ad Astra's check ship-aware).
 */
public final class SpaceProgressEvents {
    private record Press(ResourceKey<Level> level, Vec3 pos, long until) {
    }

    /** Cosmic Horizons' warp buttons: 0 travel to coordinates, 7 back to origin, 10 travel to the selected planet. */
    private static final int[] WARP_BUTTONS = {0, 7, 10};
    private static final Map<UUID, Press> PRESSED = new ConcurrentHashMap<>();
    private static final boolean VS = ModList.get().isLoaded("valkyrienskies");

    private SpaceProgressEvents() {
    }

    /** From CosmicWarpMixin (HEAD of the button handler; the client screen calls it too, ignored there). */
    public static void warpButton(Player entity, int button) {
        if (!(entity instanceof ServerPlayer player) || !SpaceConfig.triggers()) {
            return;
        }
        for (int b : WARP_BUTTONS) {
            if (b == button) {
                PRESSED.put(player.m_20148_(), new Press(player.m_9236_().m_46472_(), player.m_20182_(),
                        player.m_284548_().m_7654_().m_129921_() + (long) SpaceConfig.warpWindow()));
                return;
            }
        }
    }

    public static void tick(MinecraftServer server) {
        int now = server.m_129921_();
        if (!PRESSED.isEmpty()) {
            double min = SpaceConfig.warpDistance();
            for (Iterator<Map.Entry<UUID, Press>> it = PRESSED.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Press> e = it.next();
                ServerPlayer p = server.m_6846_().m_11259_(e.getKey());
                Press press = e.getValue();
                if (p == null) {
                    it.remove();
                } else if (!p.m_9236_().m_46472_().equals(press.level()) || p.m_20238_(press.pos()) >= min * min) {
                    SpaceTriggers.COSMIC_WARP.fire(p, Map.of("dimension", p.m_9236_().m_46472_().m_135782_().toString()));
                    it.remove();
                } else if (now > press.until()) {
                    it.remove();
                }
            }
        }
        if (!VS || !SpaceConfig.triggers() || now % SpaceConfig.cabinTicks() != 0) {
            return;
        }
        for (ServerPlayer p : server.m_6846_().m_11314_()) {
            ServerLevel level = p.m_284548_();
            if (!p.m_5833_() && !OxygenApi.API.hasOxygen(level) && bons.spaceprogram.logistics.compat.VsBridge.onShip(p) && OxygenApi.API.hasOxygen(p)) {
                SpaceTriggers.OXYGENATED_CABIN.fire(p, Map.of("dimension", level.m_46472_().m_135782_().toString()));
            }
        }
    }

    public static void clear() {
        PRESSED.clear();
    }
}
