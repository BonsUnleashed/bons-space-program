package bons.spaceprogram.ships;

import bons.spaceprogram.ships.space.LandingChoosers;
import bons.spaceprogram.ships.space.ShipGravity;
import bons.spaceprogram.ships.space.ShipTravel;
import bons.spaceprogram.ships.space.SpaceWorlds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.valkyrienskies.core.impl.config.VSCoreConfig;

/** Forge-bus listeners (server side unless noted). */
public final class ServerEvents {
    private static final int GRAVITY_RECHECK_TICKS = 100;

    private ServerEvents() {
    }

    /** Ship travel after everything else in the level ticked (as Starlance: END phase, HIGH priority). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) {
            ShipTravel.tick(level);
        }
    }

    /** Ship gravity per dimension; LOW so Cosmic Horizons has filled its world data for this level first. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ShipGravity.update(level, true);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            SpaceWorlds.forget(level);
            if (level instanceof ServerLevel server) {
                ShipGravity.forget(server);
                if (SpaceWorlds.cosmosLoaded()) {
                    bons.spaceprogram.ships.space.ShipLightspeed.forget(server);
                }
            }
        }
    }

    /** Cosmic Horizons rebuilds its data on data-pack reloads: gravity follows within 5 seconds (Starlance needed a command). */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.m_129921_() % GRAVITY_RECHECK_TICKS == 0) {
            for (ServerLevel level : server.m_129785_()) {
                ShipGravity.update(level, false);
            }
        }
        LandingChoosers.tick(server);
        ShipTravel.afterTick(server);
        bons.spaceprogram.ships.space.CrewReturn.tick(server);   // 2.6.0: crew members back from a logout during a hold
        bons.spaceprogram.ships.helm.InSight.tick(server);   // 2.21.0: whoever is aboard a fast ship keeps it in sight
    }

    /** 2.4.0: arrival holds of this run end (ArrivalHold). */
    @SubscribeEvent
    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        ShipTravel.stopped();
        LandingChoosers.stopped();   // 2.6.8 (T1)
        bons.spaceprogram.ships.helm.InSight.stopped();   // 2.21.0
    }

    /** SHIPS-03 (2.1.1): a landing commander who logs out gets Cosmic Horizons' planet entry back before the save. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LandingChoosers.loggedOut(player);
            // 2.6.0 (R3): their place in a held ship is kept; 2.6.12 (space sweep 6 F3): so is their place aboard any ship
            if (!bons.spaceprogram.ships.space.ArrivalHold.loggedOut(player)) {
                bons.spaceprogram.ships.space.CrewReturn.loggedOutAboard(player);
            }
        }
    }

    /** SHIPS-03: ... or dies (Cosmic Horizons copies the flag to the respawned player); LOWEST: a cancelled death is none. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LandingChoosers.died(player);
        }
    }

    /** SHIPS-03: ... or goes to another world. */
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LandingChoosers.changedDimension(player);
        }
    }

    /** The lodDetail warning, to operators and the single-player owner only since 2.1.0 (nobody else can change it). */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer joined) {
            LandingChoosers.loggedIn(joined);   // SHIPS-03: a flag an interrupted landing menu left off
            bons.spaceprogram.ships.space.CrewReturn.loggedIn(joined);   // 2.6.0 (R3): back aboard a ship that moved on
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || ShipsConfig.on(ShipsConfig.DISABLE_LOD_WARNING)) {
            return;
        }
        if (!player.m_20310_(2) && !player.f_8924_.m_7779_(player.m_36316_())) {
            return;
        }
        int lod;
        try {
            lod = VSCoreConfig.SERVER.getPhysics().getLodDetail();
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        if (lod < 4096) {
            player.m_213846_(Component.m_237110_("bons_space_program.lod_warning", new Object[] {lod}).m_130940_(ChatFormatting.YELLOW));
        }
    }

    /** Hooks woven into classes that loaded after common setup are counted now. */
    @SubscribeEvent
    public static void onServerStarted(net.minecraftforge.event.server.ServerStartedEvent event) {
        bons.spaceprogram.ships.mixin.Plugin.verifyLate();
    }

    /** With enable_empty_space_chunk, nothing can be built off-ship in space (those chunks are never saved). */
    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && !level.f_46443_ && ShipsConfig.on(ShipsConfig.EMPTY_SPACE_CHUNKS)) {
            ChunkPos pos = new ChunkPos(event.getPos());
            if (bons.spaceprogram.ships.space.EmptySpaceChunks.applies(level, pos.f_45578_, pos.f_45579_)) {
                event.setCanceled(true);
            }
        }
    }
}
