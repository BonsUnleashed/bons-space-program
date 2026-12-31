package bons.spaceprogram.compat;

import bons.spaceprogram.compat.client.CosmicScanGate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * The compat part of Bons Space Program (was Bons Space Compat 1.5.0): Cosmic Horizons, Ad Astra, Valkyrien Skies and
 * Distant Horizons living together in one pack. It silences a Cosmic Horizons debug line, and on the client it keeps
 * Cosmic Horizons' infinite far plane to its own dimensions and gates three of its renderers' per-frame world scans.
 *
 * <p>1.1.0 adds fixes for Ad Astra itself (sweep 2026-10-12): lander auto-brake and crash cargo, sulfur creeper drain by
 * distance, despawning moglers/pygros, distributor bubble rebuilt after a jump and oxygen use as shown, star crawler
 * pounce, planet mob variants, boss bars for the More Structures bosses, solar power in the star systems, and fast paths
 * for Ad Astra's per-entity checks and its planet-data packet (AdAstraHooks, AdAstraFastPaths, the AdAstra* mixins).
 *
 * <p>1.4.0 (sweep batch 2): per-planet weather (PlanetWeather, client PlanetWeatherRenderer; W12), absolute and ship
 * gravity bubbles (GravityBubbles, ShipGravity; T3/T4), Mekanism oxygen gas into Ad Astra's oxygen machines
 * (MekanismOxygen; T5), star-system fauna (SpaceFauna; L9), the dust and bubble messages (CompatNetwork) and
 * /spaceprogram weather, gravity, fauna (CompatCommands), the Lunarian cartographer's map (LunarianTrades; S5) and the
 * fauna wave: Wildfire placement, phantom day rule and spawn light prefilter (SpawnRules; L7, 4.6, 4.7), space suit as
 * gold (PiglinGold; L11), Lunarian curing, launch-pad trader and new trades (LunarianCure, LaunchPadTrader,
 * LunarianTrades; L12).
 *
 * <p>2.1.0: ship roofs shelter from acid rain (AcidShelter, HULL), /spaceprogram air (CompatCommands), hooks applied only
 * to upstream versions they were checked against with one line per upstream mod at server start (Upstream, UPSTREAM),
 * the shared lander and gravity switches in the server config (CompatConfig.defineServer, COMPAT-08).
 */
public final class BonsSpaceCompat {
    public static final String MOD_ID = bons.spaceprogram.BonsSpaceProgram.MOD_ID;

    private BonsSpaceCompat() {
    }

    public static void init(IEventBus mod) {
        // 1.4.0 fauna wave: Wildfire placement (L7), phantom day rule, spawn light prefilter
        mod.addListener(SpawnRules::registerPlacements);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, SpawnRules::finalizeSpawn);
        MinecraftForge.EVENT_BUS.addListener(SpawnRules::placementCheck);
        if (ModList.get().isLoaded("ad_astra")) {
            AdAstraHooks.register(mod);
        } else {
            OwnHooks.register();   // 2.21.0: Ad Astra is optional
        }
        if (ModList.get().isLoaded("mekanism")) {
            try {
                MekanismOxygen.register();
            } catch (LinkageError | RuntimeException e) {
                // 2.1.0 (COMPAT-03): a changed Mekanism API switches the gas input off instead of stopping the game
                org.apache.logging.log4j.LogManager.getLogger("Bons Space Program").warn(
                        "Bons Space Program [compat]: Mekanism's gas API not usable ({}); no Mekanism oxygen gas into the oxygen machines", e.toString());
            }
        }
        MinecraftForge.EVENT_BUS.addListener(BonsSpaceCompat::serverTick);
        StallSampler.register();   // 2.6.8 (space sweep 5 P1): what a long server tick did
        MinecraftForge.EVENT_BUS.addListener(SpaceFauna::levelTick);
        MinecraftForge.EVENT_BUS.addListener(GasGiantSkies::levelTick);   // 2.4.0 (C3): lightning in the gas giants' clouds
        MinecraftForge.EVENT_BUS.addListener(SpaceFauna::onJoin);
        MinecraftForge.EVENT_BUS.addListener(SpaceFauna::onDeath);
        MinecraftForge.EVENT_BUS.addListener(BonsSpaceCompat::loggedIn);
        MinecraftForge.EVENT_BUS.addListener(BonsSpaceCompat::respawn);
        MinecraftForge.EVENT_BUS.addListener(BonsSpaceCompat::changedDimension);
        MinecraftForge.EVENT_BUS.addListener(BonsSpaceCompat::loggedOut);   // 2.5.1: lightning timers of players gone
        MinecraftForge.EVENT_BUS.addListener(BonsSpaceCompat::started);
        MinecraftForge.EVENT_BUS.addListener(BonsSpaceCompat::stopped);
        AirParticles.register(mod);   // 2.6.18 (space sweep 7, lane air): the motes', glints', embers' and small life's types
        if (FMLEnvironment.dist == Dist.CLIENT) {
            // their sprite sets, always: a particle definition without a registered sprite set stops the resource reload
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> bons.spaceprogram.compat.client.AirEffects.registerParticles(mod));
        }
        if (FMLEnvironment.dist == Dist.CLIENT && ModList.get().isLoaded("cosmos")) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> CosmicScanGate::register);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> bons.spaceprogram.compat.client.PlanetWeatherRenderer::register);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> bons.spaceprogram.compat.client.GasGiantFog::register);   // 2.4.0 (C3)
            // 2.6.18 (space sweep 7, lane air): sheet lightning, the giants' sky veil, lightning blooms, small life
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> bons.spaceprogram.compat.client.AirEffects::register);
            if (ModList.get().isLoaded("distanthorizons")) {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> bons.spaceprogram.compat.client.DhSpaceRendering::register);
                // 2.6.6; 2.6.7 (space sweep 5 review W1): DhLodMaterials extends an event class Distant Horizons has only since
                // 3.2, and loading it fails before register() could catch anything: an older DH keeps its own materials
                if (dhClass("com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockStateWrapperCreatedEvent")) {
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> bons.spaceprogram.compat.client.DhLodMaterials::register);
                }
                // 2.6.18 round 8 (lane air_big): a Mars dust storm fogs DH's far terrain as it fogs the ground (without a shader
                // pack); DustStormDhFog extends DH's fog event, which an older DH lacks: then its own far fog stays
                if (dhClass("com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent")) {
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> bons.spaceprogram.compat.client.DustStormDhFog::register);
                }
            }
        }
        if (FMLEnvironment.dist == Dist.CLIENT && ModList.get().isLoaded("oculus")) {
            // 2.6.7 (space sweep 5): the report of OculusPatchCacheMixin, one line per world's shader build
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> bons.spaceprogram.compat.client.ShaderPatchCache::register);
            // 2.6.8 (space sweep 5 T2): the worlds' shaders built at the title screen
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> bons.spaceprogram.compat.client.ShaderWarmup::register);
        }
    }

    /** 2.6.7: a class of an optional mod is there (looked up, not initialised). */
    private static boolean dhClass(String name) {
        try {
            Class.forName(name, false, BonsSpaceCompat.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            org.apache.logging.log4j.LogManager.getLogger("Bons Space Program").info(
                    "Bons Space Program [compat]: Distant Horizons without {} (older than 3.2): its own LOD materials stay", name);
            return false;
        }
    }

    private static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            GravityBubbles.tickStart();
        } else {
            GravityBubbles.syncPlayers(event.getServer());
        }
    }

    private static void arrived(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GravityBubbles.forget(player);
            PlanetWeather.sendDust(player);
            PlanetWeather.sendSky(player);   // 2.6.18 (lane air_big): fronts, squalls, a shower running there
            GasGiantSkies.forget(player);
        }
    }

    private static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        arrived(event);
    }

    private static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        arrived(event);
    }

    private static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        arrived(event);
    }

    private static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GasGiantSkies.forget(player);
        }
    }

    /** 2.1.0 (UPSTREAM): one line per upstream mod whose private code is hooked: checked range, running version, hooks in. */
    private static void started(ServerStartedEvent event) {
        Upstream.logSummary();
    }

    private static void stopped(ServerStoppedEvent event) {
        PlanetWeather.clear();
        GravityBubbles.clear();
        SpawnRules.clear();
        GasGiantSkies.clear();
    }
}
