package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.lointain.cosmos.network.CosmosModVariables;
import net.lointain.cosmos.world.inventory.LandingSelectorMenu;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.8 (T1): a player Cosmic Horizons lands on a planet waits in its landing menu until the landing spot is loaded.
 *
 * <p>Cosmic Horizons lands a player (on foot or in a rocket seat) in the tick after the pick in its landing menu, with
 * "execute in &lt;world&gt; run tp" to the picked x, y 550 +- 8, z. On ground that did not exist yet the server generated it on
 * its own thread as the player arrived: 2026-10-30 04:46:47, an 8.1 s freeze landing from Sol Space on new overworld
 * ground. Now CollisionDetectorProcedure's landing step (CosmicLandingMixin, at its "new $2") waits while the 5 x 5 chunks
 * around the spot are not loaded: a chunk ticket loads or generates the 7 x 7 chunks around it in the background (as
 * LandingPrep does for ships), the menu stays open, the player and the rocket stay where they are, and Cosmic Horizons'
 * own landing goes ahead in the first tick the spot is ready, or after player_landing_prep_seconds. When the menu opens,
 * the planet's origin and its landing pads get a head start. After the landing step, a landed player stays where
 * Cosmic Horizons put them (stepDone): the tick no longer moves them back to their old coordinates in the new world,
 * which generated another chunk on the server thread.
 *
 * <p>A player who closes the menu or logs out meanwhile has not landed: Cosmic Horizons' own "=" state (the menu closed
 * without a pick) pushes them back out of the planet, as if no spot had been picked. Server thread only.
 *
 * <p>2.6.9 (the owner 2026-11-12, "Fix it!"): Cosmic Horizons lands at y 550 +- 8 whatever the ground does, and Tectonic's
 * mountains here reach y 736, so over high ground the player (and the rocket seat) came down inside the rock. Once the
 * spot is loaded the ground around it is read, and Cosmic Horizons' 550 is raised for that one landing (CosmicLandingMixin's
 * @ModifyConstant, landingHeight) so the landing starts player_landing_clearance blocks above it, at most 10 below the
 * world's top. Low ground keeps Cosmic Horizons' own height. the live world' explored overworld had 0.014 % of columns at or
 * above y 550 (sweep 6 sample, 2026-11-12); new chunks with the 2026-10-15 profile can go higher.
 */
public final class CosmicLandingHold {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** Landing pads given a head start when the menu opens, at most (plus the origin). */
    private static final int HEAD_START_PADS = 8;
    private static final int SWEEP_TICKS = 20;

    /** A landing that waits: where to, since when, last tick Cosmic Horizons asked. */
    private record Hold(ResourceKey<Level> dimension, ChunkPos centre, long since, long seen) {
    }

    private static final Map<UUID, Hold> HELD = new HashMap<>();
    /** Players Cosmic Horizons lands in the collision step running now, and the world they leave (server thread). */
    private static final Map<UUID, ServerLevel> LANDING = new HashMap<>();
    /** 2.6.9: Cosmic Horizons' landing height: 550 plus Mth.randomBetweenInclusive(-8, 8). */
    private static final int CH_BASE = 550;
    private static final int CH_SPREAD = 8;
    /** The ground is read this far around the spot in x and z (a rocket seat and its rider fit inside). */
    private static final int GROUND_RADIUS = 3;
    /**
     * The raised base of the landing this thread's collision step is making (set by hold, read by landingHeight in the
     * same call). Per thread: in single player the client runs Cosmic Horizons' procedure too and must keep its own 550.
     */
    private static final ThreadLocal<Integer> RAISED = new ThreadLocal<>();

    private CosmicLandingHold() {
    }

    private static boolean enabled() {
        return ShipsConfig.get(ShipsConfig.PLAYER_LANDING_PREP_SECONDS) > 0;
    }

    private static CosmosModVariables.PlayerVariables vars(Entity entity) {
        return entity.getCapability(CosmosModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
    }

    /** One ticket per player and spot; ship ids are small positive numbers, these spread over the whole long range. */
    private static long key(ServerPlayer player) {
        UUID id = player.m_20148_();
        return id.getMostSignificantBits() ^ id.getLeastSignificantBits();
    }

    /** Cosmic Horizons' own number reading ($2/$3.convert): trimmed, 0 when it is not a number. */
    private static double number(String text) {
        try {
            return Double.parseDouble(text.trim());
        } catch (RuntimeException notANumber) {
            return 0.0;
        }
    }

    /** x and z of a "*x|z~" landing choice, as Cosmic Horizons reads them; null when the text has another form. */
    private static double[] xz(String coords) {
        if (coords == null) {
            return null;
        }
        int xs = coords.indexOf('*');
        int zs = coords.indexOf('|');
        int ze = coords.indexOf('~');
        if (xs < 0 || zs <= xs || ze <= zs) {
            return null;
        }
        return new double[] {number(coords.substring(xs + 1, zs)), number(coords.substring(zs + 1, ze))};
    }

    /** The chunk of a "*x|z~" landing choice, as Cosmic Horizons reads it; null when the text has another form. */
    static ChunkPos spot(String coords) {
        double[] at = xz(coords);
        return at == null ? null : new ChunkPos(SectionPos.m_235865_(at[0]), SectionPos.m_235865_(at[1]));
    }

    /**
     * 2.6.9: Cosmic Horizons' base landing height for this landing, raised so that its lowest landing (base - 8) is
     * player_landing_clearance blocks above the highest ground (MOTION_BLOCKING: leaves and water count) within
     * GROUND_RADIUS of the spot, but at most 10 below the world's top. Null = Cosmic Horizons' own 550: the ground is low
     * enough, the clearance is 0, or a chunk of that square is not loaded (reading it would generate it right here).
     * {@code ground} receives the ground height read.
     */
    private static Integer raisedBase(ServerLevel to, double[] at, int[] ground) {
        int clearance = ShipsConfig.get(ShipsConfig.PLAYER_LANDING_CLEARANCE);
        if (clearance <= 0 || at == null) {
            return null;
        }
        int bx = Mth.m_14107_(at[0]);
        int bz = Mth.m_14107_(at[1]);
        int top = Integer.MIN_VALUE;
        ServerChunkCache chunks = to.m_7726_();
        for (int x = bx - GROUND_RADIUS; x <= bx + GROUND_RADIUS; x++) {
            for (int z = bz - GROUND_RADIUS; z <= bz + GROUND_RADIUS; z++) {
                LevelChunk chunk = chunks.m_7131_(SectionPos.m_123171_(x), SectionPos.m_123171_(z));
                if (chunk == null) {
                    return null;
                }
                top = Math.max(top, chunk.m_5885_(Heightmap.Types.MOTION_BLOCKING, x, z) + 1);   // first free y above it
            }
        }
        ground[0] = top;
        if (top + clearance <= CH_BASE - CH_SPREAD) {
            return null;
        }
        int base = Math.min(top + clearance + CH_SPREAD, to.m_151558_() - CH_SPREAD - 2);
        return base > CH_BASE ? base : null;
    }

    /**
     * 2.6.9: CosmicLandingMixin's @ModifyConstant on Cosmic Horizons' landing height (its one 550, to which it then adds
     * -8..8): the raised base of the landing this thread's collision step is making, else Cosmic Horizons' own value.
     */
    public static int landingHeight(int original) {
        Integer raised = RAISED.get();
        if (raised == null) {
            return original;
        }
        RAISED.remove();
        return raised;
    }

    /** The world a planet object of Cosmic Horizons' collision data lands in (its travel_to), or null. */
    private static ServerLevel destination(MinecraftServer server, CompoundTag target) {
        if (target == null || !(target.m_128423_("travel_to") instanceof StringTag tag)) {
            return null;
        }
        ResourceLocation id = ResourceLocation.m_135820_(tag.m_7916_());
        return id == null ? null : server.m_129880_(ResourceKey.m_135785_(Registries.f_256858_, id));
    }

    /**
     * The landing menu opens (CosmicLandingMixin, before Cosmic Horizons' NetworkHooks.openScreen): the planet's origin
     * and its first landing pads start loading while the player chooses. The tickets lapse 15 s later unless a landing
     * renews one.
     */
    public static void menuOpening(LevelAccessor world, Entity entity, CompoundTag target) {
        if (!enabled() || !(world instanceof ServerLevel here) || !(entity instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel to = destination(here.m_7654_(), target);
        CosmosModVariables.PlayerVariables v = vars(player);
        if (to == null || v == null) {
            return;
        }
        long key = key(player);
        LandingPrep.request(to, new ChunkPos(0, 0), key);
        ListTag pads = v.entry_world;
        int asked = 0;
        for (int i = 0; pads != null && i < pads.size() && asked < HEAD_START_PADS; i++) {
            if (!(pads.get(i) instanceof CompoundTag pad)) {
                continue;
            }
            for (String name : pad.m_128431_()) {
                Tag value = pad.m_128423_(name);
                ChunkPos at = value instanceof StringTag s ? spot(s.m_7916_()) : null;
                if (at != null && asked < HEAD_START_PADS) {
                    LandingPrep.request(to, at, key);
                    asked++;
                }
            }
        }
    }

    /**
     * Cosmic Horizons is about to land {@code entity} (CosmicLandingMixin, at its landing step): true = not yet, the spot
     * is still loading (this tick's landing is skipped; Cosmic Horizons asks again next tick while the menu stays open).
     */
    public static boolean hold(LevelAccessor world, Entity entity, CompoundTag target) {
        if (!(world instanceof ServerLevel here) || !(entity instanceof ServerPlayer player)
                || player.f_36096_ instanceof CosmicLanding.ShipLandingMenu) {
            return false;
        }
        if (waits(here, player, target)) {
            return true;
        }
        LANDING.put(player.m_20148_(), here);   // Cosmic Horizons lands the player in this call: see stepDone
        RAISED.remove();   // nothing left over from a step that ended in an exception
        ServerLevel to = destination(here.m_7654_(), target);
        CosmosModVariables.PlayerVariables v = vars(player);
        double[] at = v == null ? null : xz(v.landing_coords);
        int[] ground = {0};
        Integer base = to == null ? null : raisedBase(to, at, ground);
        if (base != null) {
            RAISED.set(base);   // read a few instructions on, at Cosmic Horizons' 550 (landingHeight)
            LOG.info("Bons Space Program [ships]: {}'s landing on {} at {} {} comes down from y {}..{} instead of {}..{}: the ground there"
                            + " reaches y {}", player.m_36316_().getName(), to.m_46472_().m_135782_(), Mth.m_14107_(at[0]), Mth.m_14107_(at[1]),
                    base - CH_SPREAD, base + CH_SPREAD, CH_BASE - CH_SPREAD, CH_BASE + CH_SPREAD, ground[0]);
        }
        return false;
    }

    /**
     * Cosmic Horizons' collision step returned (CosmicLandingMixin, at every return). A player it teleported to another
     * world in that step gets their connection's "last good" position set to where they are now. Cosmic Horizons
     * teleports inside the player's own tick, and the connection's tick then puts the player back at the x y z the tick
     * began with (ServerGamePacketListenerImpl.tick: absMoveTo(firstGoodX...)): their old space coordinates, now in the
     * planet's world. Forge loads the chunk under every position set, so that chunk, usually never generated, was
     * generated on the server thread: a 7.4 s tick in the 2026-10-31 rig even with the landing spot loaded first. The
     * client's teleport confirmation moved them on afterwards.
     */
    public static void stepDone(Entity entity) {
        RAISED.remove();   // never carried into a later step
        if (LANDING.isEmpty() || !(entity instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel from = LANDING.remove(player.m_20148_());
        if (from != null && player.m_9236_() != from) {
            player.f_8906_.m_9953_();
        }
    }

    /** The landing spot still loads: wait (renew its ticket, keep the player still, say so); false = land now. */
    private static boolean waits(ServerLevel here, ServerPlayer player, CompoundTag target) {
        if (!enabled()) {
            return false;
        }
        MinecraftServer server = here.m_7654_();
        ServerLevel to = destination(server, target);
        CosmosModVariables.PlayerVariables v = vars(player);
        ChunkPos centre = v == null ? null : spot(v.landing_coords);
        if (to == null || centre == null) {
            return false;   // nothing this hook can prepare: Cosmic Horizons does as it always did
        }
        UUID id = player.m_20148_();
        long now = server.m_129921_();
        Hold held = HELD.get(id);
        if (held == null || !held.dimension().equals(to.m_46472_()) || !held.centre().equals(centre)) {
            held = null;
        }
        if (LandingPrep.ready(to, centre)) {
            if (held != null) {
                HELD.remove(id);
                LOG.info("Bons Space Program [ships]: {} lands on {} at chunk {} {}: the landing spot was loaded first ({} s)",
                        player.m_36316_().getName(), to.m_46472_().m_135782_(), centre.f_45578_, centre.f_45579_, (now - held.since()) / 20.0);
            }
            return false;
        }
        long since = held == null ? now : held.since();
        long waited = now - since;
        if (waited >= ShipsConfig.get(ShipsConfig.PLAYER_LANDING_PREP_SECONDS) * 20L) {
            HELD.remove(id);
            LOG.warn("Bons Space Program [ships]: {}'s landing spot on {} at chunk {} {} is still loading after {} s; landing anyway",
                    player.m_36316_().getName(), to.m_46472_().m_135782_(), centre.f_45578_, centre.f_45579_, waited / 20);
            return false;
        }
        if (held == null) {
            LOG.info("Bons Space Program [ships]: {}'s landing on {} at chunk {} {} waits until the spot is loaded",
                    player.m_36316_().getName(), to.m_46472_().m_135782_(), centre.f_45578_, centre.f_45579_);
        }
        HELD.put(id, new Hold(to.m_46472_(), centre, since, now));
        if (waited % 20 == 0) {
            LandingPrep.request(to, centre, key(player));
        }
        if (waited % 40 == 0) {
            player.m_5661_(Component.m_237110_("bons_space_program.message.landing.spot_loading",
                    new Object[] {bons.spaceprogram.logistics.StarSystems.planetName(to.m_46472_())}), true);
        }
        Entity mover = player.m_20201_();   // the rocket seat, or the player: no drifting through the planet meanwhile
        mover.m_20256_(Vec3.f_82478_);
        mover.f_19864_ = true;
        if (mover != player) {
            player.m_20256_(Vec3.f_82478_);
        }
        return true;
    }

    /** No landing made: Cosmic Horizons' "menu closed without a pick" state, which pushes the player back out. */
    private static void notLanded(ServerPlayer player, boolean sync) {
        CosmosModVariables.PlayerVariables v = vars(player);
        if (v != null && spot(v.landing_coords) != null) {
            v.landing_coords = "=";
            if (sync) {
                v.syncPlayerVariables(player);
            }
        }
    }

    /** Logout while a landing waits: saved as not landed (the save comes after this event). */
    public static void loggedOut(ServerPlayer player) {
        if (HELD.remove(player.m_20148_()) != null) {
            notLanded(player, false);
        }
    }

    /** Every second: a waiting landing whose menu was closed is called off; ones Cosmic Horizons stopped asking about end. */
    public static void tick(MinecraftServer server) {
        if (HELD.isEmpty() || server.m_129921_() % SWEEP_TICKS != 0) {
            return;
        }
        long now = server.m_129921_();
        for (UUID id : List.copyOf(HELD.keySet())) {
            ServerPlayer player = server.m_6846_().m_11259_(id);
            if (player == null) {
                HELD.remove(id);
            } else if (!(player.f_36096_ instanceof LandingSelectorMenu)) {
                HELD.remove(id);
                notLanded(player, true);
                player.m_5661_(Component.m_237115_("bons_space_program.message.landing.spot_cancelled"), true);
                LOG.info("Bons Space Program [ships]: {} closed the landing menu while the landing spot was loading: not landed",
                        player.m_36316_().getName());
            } else if (now - HELD.get(id).seen() > 2 * SWEEP_TICKS) {
                HELD.remove(id);
            }
        }
    }

    public static void stopped() {
        HELD.clear();
        LANDING.clear();
    }
}
