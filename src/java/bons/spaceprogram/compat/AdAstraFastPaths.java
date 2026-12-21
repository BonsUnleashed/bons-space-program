package bons.spaceprogram.compat;

import bons.spaceprogram.compat.mixin.AdAstraPlanetHandlerAccessor;
import earth.terrarium.adastra.api.events.AdAstraEvents;
import earth.terrarium.adastra.api.systems.GravityApi;
import earth.terrarium.adastra.api.systems.OxygenApi;
import earth.terrarium.adastra.api.systems.PlanetData;
import earth.terrarium.adastra.api.systems.TemperatureApi;
import earth.terrarium.adastra.common.handlers.PlanetHandler;
import earth.terrarium.adastra.common.network.NetworkHandler;
import earth.terrarium.adastra.common.network.messages.ClientboundSyncLocalPlanetDataPacket;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Sweep item T13: Ad Astra work that is repeated with an already known answer, skipped without changing any result.
 *
 * <p><b>Per-entity air and temperature checks.</b> Every 20 ticks Ad Astra runs OxygenApi.entityTick and
 * TemperatureApi.entityTick for every living entity in every dimension (tags, suit scans, position lookups). They only
 * act (damage, air supply, fire, freezing) when the entity's eye/feet position has no air or a temperature outside
 * -50..70 C. A position's answer is its own PlanetHandler entry if it has one, else the dimension's value through
 * Ad Astra's API (which Bons Space Life Support answers for Cosmic Horizons' worlds). So in a dimension whose value is
 * safe and whose PlanetHandler holds no entry at all, every answer is safe and both checks are no-ops: they are
 * skipped through Ad Astra's own OxygenTickEvent / TemperatureTickEvent (listeners registered after every mod's setup,
 * so any other listener still runs first). One more input decides the air answer: AdAstraEvents.EntityOxygenEvent
 * listeners may change it per entity. In this pack only Ad Astra Giselle Addon listens, and it keeps "has air" as it is
 * (it only turns "no air" into "air" when its gear pays); the listener list is checked at every server start and the
 * air skip stays off if anything else is registered. SpaceSuitItem.hasOxygen and the tag/suit checks only read.
 *
 * <p><b>Per-block gravity lookup.</b> GravityApiImpl.getGravity(Entity) builds a BlockPos and asks PlanetHandler (a
 * data-storage lookup, then the position map) before the dimension's value. With no entry in that dimension the answer
 * is the dimension's value, so it is asked directly; EntityGravityEvent still fires exactly as before (Giselle's
 * gravity gear pays there).
 *
 * <p><b>Planet-data packet.</b> AdAstra.onServerTick sends every player a ClientboundSyncLocalPlanetDataPacket every
 * 5 ticks (its tick count % 5). The packet carries PlanetData.pack() and the client only stores what it gets
 * (ClientData.updateLocalData; nothing else in the pack writes it), so a packet equal to the last one changes nothing.
 * The three API calls still run at the same moments (Giselle's gear pays during them); the packet is sent when the
 * packed value changed, after joining, respawning or a dimension change, and at least every 100 ticks.
 *
 * <p><b>Join gravity.</b> Until the first packet the client's ClientData is null and Ad Astra's travel hook falls back
 * to 9.807 (m/s^2, read as 9.807 g) for the local player; JOIN_SEED is answered instead (see AdAstraClientDataMixin).
 */
public final class AdAstraFastPaths {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** What the client reads before Ad Astra's first planet-data packet: air, 15 C, 1 g (Ad Astra's own defaults). */
    public static final PlanetData JOIN_SEED = new PlanetData(true, (short) 15, 1.0F);
    private static final int KEEPALIVE_TICKS = 100;
    /** Giselle's only entity-oxygen listener (6.20): "no air" -> "air" when its gear pays, "air" stays "air", nothing paid. */
    private static final String GISELLE = "ad_astra_giselle_addon.common.content.proof.OxygenProofUtils";

    private record LevelHandler(ServerLevel level, PlanetHandler handler) {
    }

    private record Sent(int packed, int tick) {
    }

    private static volatile LevelHandler last;
    private static volatile boolean oxygenListenersKnown;
    private static final Map<UUID, Sent> SENT = new HashMap<>();

    private AdAstraFastPaths() {
    }

    /** The level's PlanetHandler: the instance its DimensionDataStorage keeps for the level's whole life. */
    private static PlanetHandler handler(ServerLevel level) {
        LevelHandler cached = last;
        if (cached != null && cached.level() == level) {
            return cached.handler();
        }
        PlanetHandler handler = PlanetHandler.read(level);
        last = new LevelHandler(level, handler);
        return handler;
    }

    /**
     * No position of this level has its own oxygen/temperature/gravity entry, so every position answers the level's. False
     * (= Ad Astra's own path) when the accessor is not on PlanetHandler (2.1.0, COMPAT-03: a hook that was not applied, or
     * a changed Ad Astra, must switch the fast paths off, never throw from every entity tick).
     */
    public static boolean noEntries(ServerLevel level) {
        return handler(level) instanceof AdAstraPlanetHandlerAccessor accessor && accessor.bsp_compat$planetData().isEmpty();
    }

    /** Ad Astra's air check would find air for every entity of this level (see the class comment). */
    static boolean oxygenSafe(ServerLevel level) {
        return oxygenListenersKnown && CompatConfig.adAstraFastPaths() && noEntries(level) && OxygenApi.API.hasOxygen(level);
    }

    /** Ad Astra's temperature check would find -50..70 C for every entity of this level. */
    static boolean temperatureSafe(ServerLevel level) {
        if (!CompatConfig.adAstraFastPaths() || !noEntries(level)) {
            return false;
        }
        short t = TemperatureApi.API.getTemperature(level);
        return t >= -50 && t <= 70;
    }

    /** Server: the entity's level has no per-position entries, so Ad Astra's gravity for it is the level's value. */
    public static boolean shortcutGravity(Entity entity) {
        return CompatConfig.adAstraFastPaths() && entity.m_9236_() instanceof ServerLevel level && noEntries(level);
    }

    /** What GravityApiImpl.getGravity(Entity) returns then: the level's value (the same API call), through the event. */
    public static float levelGravity(Entity entity) {
        return AdAstraEvents.EntityGravityEvent.fire(entity, GravityApi.API.getGravity(entity.m_9236_()));
    }

    /** FMLLoadCompleteEvent (main thread): last in Ad Astra's listener lists, so a false here skips only Ad Astra's own work. */
    static void registerTickListeners() {
        AdAstraEvents.OxygenTickEvent.register((level, entity) -> !oxygenSafe(level));
        AdAstraEvents.TemperatureTickEvent.register((level, entity) -> !temperatureSafe(level));
        LOG.info("Bons Space Program [compat]: Ad Astra fast paths registered (air and temperature checks skipped where every position is safe)");
    }

    /** Server start: the air skip relies on every EntityOxygenEvent listener leaving "has air" unchanged. */
    static void checkListeners() {
        boolean known;
        StringBuilder names = new StringBuilder();
        try {
            Field f = AdAstraEvents.class.getDeclaredField("ENTITY_OXYGEN_LISTENERS");
            f.setAccessible(true);
            known = true;
            for (Object listener : (List<?>) f.get(null)) {
                String name = listener.getClass().getName();
                names.append(names.length() == 0 ? "" : ", ").append(name);
                known &= name.startsWith(GISELLE);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            known = false;
            names.append("unreadable: ").append(e);
        }
        oxygenListenersKnown = known;
        if (known) {
            LOG.info("Bons Space Program [compat]: Ad Astra air-check skip on (entity oxygen listeners: {})", names.length() == 0 ? "none" : names);
        } else {
            LOG.warn("Bons Space Program [compat]: Ad Astra air-check skip OFF: unknown entity oxygen listener(s) {}", names);
        }
    }

    /** Replaces AdAstra.onServerTick's body: same calls at the same moments, the packet only when its content changed. */
    public static void syncPlanetData(MinecraftServer server) {
        int now = server.m_129921_();
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            if (player.f_19797_ % 5 == 0) {
                boolean oxygen = OxygenApi.API.hasOxygen(player);
                short temperature = TemperatureApi.API.getTemperature(player);
                float gravity = GravityApi.API.getGravity(player);
                PlanetData data = new PlanetData(oxygen, temperature, gravity);
                int packed = data.pack();
                UUID id = player.m_20148_();
                Sent sent = SENT.get(id);
                if (sent == null || sent.packed() != packed || now - sent.tick() >= KEEPALIVE_TICKS) {
                    NetworkHandler.CHANNEL.sendToPlayer(new ClientboundSyncLocalPlanetDataPacket(data), player);
                    SENT.put(id, new Sent(packed, now));
                }
            }
        }
    }

    /** Login, logout, respawn, dimension change: the next 5-tick check sends again. */
    static void forget(UUID player) {
        SENT.remove(player);
    }

    static void clear() {
        SENT.clear();
        last = null;
    }
}
