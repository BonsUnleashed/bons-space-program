package bons.spaceprogram.compat;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.lointain.cosmos.procedures.GravityDataProviderProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * T3 absolute gravity bubbles and T4 ship bubbles (Ad Astra sweep).
 *
 * <p>Both mods add their own term to vanilla's pull: Cosmic Horizons (LivingEntityProcedure and seven sibling
 * procedures, from its travel/tick mixins) and Ad Astra (its travel/tick mixins, from GravityApi.getGravity(Entity)).
 * Our planet records keep Ad Astra at 1.0 outside bubbles, so Cosmic Horizons alone decides there. Inside a gravity
 * normalizer's bubble Ad Astra already answers the normalizer's setting, but Cosmic Horizons still added its planet
 * term, so "1 g" on the Moon gave 0.166 g. Here:
 * <ul>
 * <li><b>Coverage registry</b> (server): which positions normalizers cover and at what setting. Ad Astra's PlanetHandler
 * cannot tell (an entry at the dimension's value looks like no entry), so AdAstraGravityCoverageMixin records every
 * GravityApiImpl.setGravity and removes on removeGravity (which calls setGravity with the level's value). In this pack
 * only Ad Astra's GravityNormalizerBlockEntity calls them (census in NOTES_1.4.0.md). After a restart a bubble comes back
 * with the normalizer's next refresh (at most 100 ticks).</li>
 * <li><b>Override</b>: a position covered at the entity's eyes (T3), or the same position mapped onto a nearby Valkyrien
 * Skies ship whose shipyard holds a bubble (T4: a normalizer on a ship fills ship coordinates, people stand in world
 * coordinates), or, for players on a Cosmic Horizons planet, Giselle's gravity gear (its proof, as Giselle's own
 * listener asks it on Ad Astra's planets; zero-gravity space excluded).</li>
 * <li>With an override, Cosmic Horizons' procedure steps aside (CosmicFlyerGravityMixin / CosmicGravityGateMixin, after
 * the 1.3.0 gate) and, where its gravity is 0, the NoGravity it set is cleared (flyers G1 spares keep theirs); Ad Astra's
 * EntityGravityEvent answers the override, so its travel term, fall damage, item hook and its 5-tick client packet use
 * the absolute value. The player's client gets CompatNetwork.Bubble (it runs Cosmic Horizons' gravity for itself).</li>
 * </ul>
 * Cost outside bubbles: a map lookup only in levels that hold coverage; players without gear are re-asked every 10 ticks.
 */
public final class GravityBubbles {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final float NONE = Float.NaN;
    private static final String GISELLE_ID = "ad_astra_giselle_addon";

    /** Normalizer coverage of one level: world positions, and positions inside the level's shipyard (ships). */
    static final class Coverage {
        final Long2FloatOpenHashMap world = new Long2FloatOpenHashMap();
        final Long2FloatOpenHashMap ships = new Long2FloatOpenHashMap();

        Coverage() {
            world.defaultReturnValue(NONE);
            ships.defaultReturnValue(NONE);
        }
    }

    /** Per-entity answers (server thread): reused within a tick; ship lookups and gear refusals cached a little longer. */
    static final class Memo {
        long tick = Long.MIN_VALUE;
        float value = NONE;
        boolean shipAsked;   // (a Long.MIN_VALUE start in "now - shipTick" overflowed and never asked: rig C14, 2026-10-13)
        long shipTick;
        float shipValue = NONE;
        long gearUntil = Long.MIN_VALUE;
    }

    private static final Map<ResourceKey<Level>, Coverage> COVERAGE = new HashMap<>();
    private static final Map<Entity, Memo> MEMO = new WeakHashMap<>();
    private static final ThreadLocal<int[]> REMOVING = ThreadLocal.withInitial(() -> new int[1]);
    private static final Map<UUID, Float> SENT = new HashMap<>();
    private static Boolean giselle;
    private static volatile boolean localOn;
    private static volatile float localValue = 1.0F;

    private GravityBubbles() {
    }

    // ------------------------------------------------------------------ coverage (AdAstraGravityCoverageMixin)

    public static void removing(boolean start) {
        REMOVING.get()[0] += start ? 1 : -1;
    }

    public static void cover(Level level, BlockPos pos, float gravity) {
        if (level instanceof ServerLevel server && pos != null) {
            apply(server, java.util.List.of(pos), gravity);
        }
    }

    public static void cover(Level level, Collection<BlockPos> positions, float gravity) {
        if (level instanceof ServerLevel server && positions != null && !positions.isEmpty()) {
            apply(server, positions, gravity);
        }
    }

    private static void apply(ServerLevel level, Collection<BlockPos> positions, float gravity) {
        boolean removing = REMOVING.get()[0] > 0;
        Coverage c = COVERAGE.get(level.m_46472_());
        if (c == null) {
            if (removing) {
                return;
            }
            c = new Coverage();
            COVERAGE.put(level.m_46472_(), c);
        }
        // one flood fill never leaves its ship or the world: the first position decides which map it belongs to
        boolean ship = ShipGravity.inShipyard(level, positions.iterator().next());
        Long2FloatOpenHashMap map = ship ? c.ships : c.world;
        for (BlockPos p : positions) {
            if (removing) {
                map.remove(p.m_121878_());
            } else {
                map.put(p.m_121878_(), gravity);
            }
        }
    }

    // ------------------------------------------------------------------ the override (server)

    /** Server: the absolute gravity (g) this entity has from a bubble or gear, NaN for none. */
    public static float override(Entity entity) {
        if (!CompatConfig.gravityBubbles() || entity == null || !(entity.m_9236_() instanceof ServerLevel level)) {
            return NONE;
        }
        Coverage c = COVERAGE.get(level.m_46472_());
        boolean covered = c != null && (!c.world.isEmpty() || !c.ships.isEmpty() && CompatConfig.shipGravityBubbles());
        boolean player = entity instanceof Player;
        boolean wonder = bons.spaceprogram.wonders.Wonders.gravityIn(level);   // 2.11.0: rooms of a wonder with their own gravity
        if (!covered && !wonder && !(player && giselle())) {
            return NONE;
        }
        long now = level.m_46467_();
        Memo m = MEMO.computeIfAbsent(entity, e -> new Memo());
        if (m.tick == now) {
            return m.value;
        }
        float v = NONE;
        double x = entity.m_20185_();
        double eye = entity.m_20188_();
        double z = entity.m_20189_();
        if (c != null && !c.world.isEmpty()) {
            v = c.world.get(BlockPos.m_121882_(Mth.m_14107_(x), Mth.m_14107_(eye), Mth.m_14107_(z)));
        }
        if (Float.isNaN(v) && wonder) {
            v = bons.spaceprogram.wonders.Wonders.gravity(level, Mth.m_14107_(x), Mth.m_14107_(eye), Mth.m_14107_(z));
        }
        if (Float.isNaN(v) && c != null && !c.ships.isEmpty() && CompatConfig.shipGravityBubbles()) {
            if (!m.shipAsked || now - m.shipTick >= (player ? 2 : 10)) {
                m.shipAsked = true;
                m.shipTick = now;
                // 2.14.0 (bug sweep O2-1): on foot aboard a fast ship the server's own place lags behind the cabin
                net.minecraft.world.phys.AABB there = entity instanceof net.minecraft.server.level.ServerPlayer sp ? bons.spaceprogram.ships.helm.Aboard.box(sp) : null;
                m.shipValue = there == null ? ShipGravity.lookup(level, c.ships, x, eye, z)
                        : ShipGravity.lookup(level, c.ships, (there.f_82288_ + there.f_82291_) / 2.0, there.f_82289_ + eye - entity.m_20186_(), (there.f_82290_ + there.f_82293_) / 2.0);
            }
            v = m.shipValue;
        }
        if (Float.isNaN(v) && player && giselle() && now >= m.gearUntil) {
            double g = cosmicGravity(level, entity);
            if (g > 0.0 && g != 1.0 && g != 100.0 && GiselleGear.proof(entity)) {
                v = 1.0F;
            } else {
                m.gearUntil = now + 10;   // no gear (or not a planet): ask again in half a second
            }
        }
        m.tick = now;
        m.value = v;
        return v;
    }

    /** Giselle's gear needs Giselle (its proof) and Cosmic Horizons (the planet gravity it replaces). */
    private static boolean giselle() {
        Boolean g = giselle;
        if (g == null) {
            g = ModList.get().isLoaded(GISELLE_ID) && ModList.get().isLoaded("cosmos");
            giselle = g;
        }
        return g;
    }

    /** Server tick start: a removeGravity that threw can never leave the registry in "removing" mode. */
    static void tickStart() {
        REMOVING.get()[0] = 0;
    }

    /** Cosmic Horizons' gravity of the entity's dimension (its own lookup: 0 in space, 100 where it has no entry). */
    static double cosmicGravity(LevelAccessor world, Entity entity) {
        return GravityDataProviderProcedure.execute(world, entity.m_9236_().m_46472_().m_135782_().toString());
    }

    /**
     * The CH hooks (both sides), after the gate: true = Cosmic Horizons' gravity steps aside for this entity this tick.
     * Server: the entity has an override. Client: it is the local player and the server said it stands in a bubble.
     */
    public static boolean stepAside(LevelAccessor world, Entity entity) {
        if (entity == null || !CompatConfig.gravityBubbles()) {
            return false;
        }
        boolean inside;
        if (entity.m_9236_().f_46443_) {
            inside = localOn && entity instanceof Player p && p.m_7578_();
        } else {
            inside = !Float.isNaN(override(entity));
        }
        if (!inside) {
            return false;
        }
        // in zero gravity Cosmic Horizons set NoGravity on its previous ticks; inside the bubble normal falling resumes
        if (entity.m_20068_() && !FlyerGuard.spare(entity) && cosmicGravity(world, entity) == 0.0) {
            entity.m_20242_(false);
        }
        return true;
    }

    /** Ad Astra's EntityGravityEvent listener (registered after every mod's setup, so Giselle's own runs first). */
    public static float adAstraGravity(Entity entity, float gravity) {
        if (entity == null || entity.m_9236_().f_46443_) {
            return gravity;
        }
        float v = override(entity);
        return Float.isNaN(v) ? gravity : v;
    }

    // ------------------------------------------------------------------ the player's client

    /** Client (CompatNetwork.Bubble): the local player stands in a bubble of this gravity, or not. */
    static void localBubble(boolean on, float value) {
        localOn = on;
        localValue = value;
    }

    public static boolean localInBubble() {
        return localOn;
    }

    public static float localBubbleValue() {
        return localValue;
    }

    public static void resetLocal() {
        localOn = false;
        localValue = 1.0F;
    }

    // ------------------------------------------------------------------ ships that left (2.6.12, space sweep 6 K3)

    /**
     * A ship left this level (or its cells were dropped there): forget the ship cells of its chunk claim here. Ad Astra's
     * cells of a jumping ship are dropped straight from its store (CabinAir), which never passes setGravity, so the old
     * level's coverage kept them until the server stopped: crew back there got the normalizer's gravity with the machine off,
     * and every gravity question in that level kept paying a ship lookup. Server thread.
     */
    public static int forgetClaim(ServerLevel level, org.valkyrienskies.core.api.ships.properties.ChunkClaim claim) {
        Coverage c = COVERAGE.get(level.m_46472_());
        if (c == null || c.ships.isEmpty() || claim == null) {
            return 0;
        }
        int before = c.ships.size();
        it.unimi.dsi.fastutil.longs.LongIterator it = c.ships.keySet().iterator();
        while (it.hasNext()) {
            long p = it.nextLong();
            if (claim.contains(BlockPos.m_121983_(p) >> 4, BlockPos.m_122015_(p) >> 4)) {
                it.remove();
            }
        }
        return before - c.ships.size();
    }

    /** These ship cells of this level are no one's any more (CabinAir dropped them from Ad Astra's store). Server thread. */
    public static void forgetCells(ServerLevel level, Collection<BlockPos> cells) {
        Coverage c = COVERAGE.get(level.m_46472_());
        if (c == null || c.ships.isEmpty() || cells == null) {
            return;
        }
        for (BlockPos p : cells) {
            c.ships.remove(p.m_121878_());
        }
    }

    /**
     * Every 600 ticks: ship cells whose chunk no ship of that level manages any more (a ship that jumped away while cabin
     * air carrying is off, a ship deleted or disassembled) are dropped. One Valkyrien Skies lookup per covered chunk.
     */
    private static void sweepShips(MinecraftServer server) {
        for (Map.Entry<ResourceKey<Level>, Coverage> e : COVERAGE.entrySet()) {
            Coverage c = e.getValue();
            if (c.ships.isEmpty()) {
                continue;
            }
            ServerLevel level = server.m_129880_(e.getKey());
            if (level == null) {
                continue;
            }
            it.unimi.dsi.fastutil.longs.LongOpenHashSet orphan = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            it.unimi.dsi.fastutil.longs.LongOpenHashSet kept = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            it.unimi.dsi.fastutil.longs.LongIterator it = c.ships.keySet().iterator();
            while (it.hasNext()) {
                long p = it.nextLong();
                int cx = BlockPos.m_121983_(p) >> 4;
                int cz = BlockPos.m_122015_(p) >> 4;
                long chunk = net.minecraft.world.level.ChunkPos.m_45589_(cx, cz);
                if (kept.contains(chunk)) {
                    continue;
                }
                if (orphan.contains(chunk) || org.valkyrienskies.mod.common.VSGameUtilsKt.getShipManagingPos(level, cx, cz) == null) {
                    orphan.add(chunk);
                    it.remove();
                } else {
                    kept.add(chunk);
                }
            }
            if (!orphan.isEmpty()) {
                LOG.debug("Bons Space Program [compat]: gravity bubbles in {}: cells of {} chunks no ship manages any more dropped",
                        e.getKey().m_135782_(), orphan.size());
            }
        }
    }

    /** Server tick end: every 5 ticks each player's client learns when it enters or leaves a bubble. */
    static void syncPlayers(MinecraftServer server) {
        if (server.m_129921_() % 600 == 0) {
            sweepShips(server);   // 2.6.12 (K3)
        }
        if (server.m_129921_() % 5 != 0) {
            return;
        }
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            float v = override(player);
            Float last = SENT.get(player.m_20148_());
            float now = Float.isNaN(v) ? -1F : v;
            if (last == null || last != now) {
                SENT.put(player.m_20148_(), now);
                if (last != null || now >= 0F) {
                    CompatNetwork.send(player, new CompatNetwork.Bubble(now >= 0F, now >= 0F ? now : 1F));
                }
            }
        }
    }

    /** Login, respawn, dimension change: tell the client again at the next 5-tick check. */
    static void forget(Player player) {
        SENT.remove(player.m_20148_());
        if (player instanceof ServerPlayer sp) {
            CompatNetwork.send(sp, new CompatNetwork.Bubble(false, 1F));
        }
    }

    /** /spacegravity: what a position is covered by (world, ship, none). */
    public static String describe(ServerLevel level, BlockPos pos) {
        Coverage c = COVERAGE.get(level.m_46472_());
        float w = c == null ? NONE : c.world.get(pos.m_121878_());
        if (!Float.isNaN(w)) {
            return String.format(java.util.Locale.ROOT, "bubble %.2f (world) at %d %d %d in %s", w, pos.m_123341_(), pos.m_123342_(), pos.m_123343_(),
                    level.m_46472_().m_135782_());
        }
        float s = c == null || c.ships.isEmpty() ? NONE : ShipGravity.lookup(level, c.ships, pos.m_123341_() + 0.5, pos.m_123342_() + 0.5, pos.m_123343_() + 0.5);
        if (!Float.isNaN(s)) {
            return String.format(java.util.Locale.ROOT, "bubble %.2f (ship) at %d %d %d in %s", s, pos.m_123341_(), pos.m_123342_(), pos.m_123343_(),
                    level.m_46472_().m_135782_());
        }
        return String.format(java.util.Locale.ROOT, "bubble none at %d %d %d in %s (coverage: %d world, %d ship positions)", pos.m_123341_(),
                pos.m_123342_(), pos.m_123343_(), level.m_46472_().m_135782_(), c == null ? 0 : c.world.size(), c == null ? 0 : c.ships.size());
    }

    public static void clear() {
        COVERAGE.clear();
        MEMO.clear();
        SENT.clear();
        LOG.debug("Bons Space Program [compat]: gravity bubble registry cleared");
    }
}
