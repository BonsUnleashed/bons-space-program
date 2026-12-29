package bons.spaceprogram.worlds;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.compat.CosmicSpaceSize;
import bons.spaceprogram.logistics.stations.StationRecords;
import bons.spaceprogram.ships.helm.DockingPortBlockEntity;
import bons.spaceprogram.ships.space.ArrivalHold;
import bons.spaceprogram.ships.space.ShipTravel;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.core.internal.joints.VSJoint;
import org.valkyrienskies.core.internal.physics.PhysicsEntityServer;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.entity.handling.VSEntityManager;
import org.valkyrienskies.mod.common.util.EntityDraggingInformation;
import org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider;

/**
 * 2.13.0: changes the space size of a world that is in use (operator command). Ships in the star systems move with the
 * planet they are parked at, or outwards like everything else; blocks cannot, so stations and anything built in space stay
 * where they are. Nobody may be in space while it happens.
 *
 * <p>the owner 2026-12-25: "Make sure to preserve the ship I have built when you double the size of space!" So nothing is
 * changed before everything is ready: the chunks around every ship and around its new spot are loaded first; ships close
 * together stay together; a spot with blocks in it (a wonder, a meteor) is left for one beside it; then, within one tick,
 * the ships move with everything that stands on them, players who left the game in space get their new position for the next
 * login, and the world is saved. When any of it cannot be had, the change is called off and the world is as it was.
 *
 * <p>2.14.0 (bug sweep, lane W): the ships are looked at anew in the very tick they move (W3: they were moved by places up to
 * 90 seconds old); ships held together by a rope or another joint move as one, whatever their distance, a docking port lets
 * go of blocks that stay, any other fastening to such blocks calls the change off (W4); what belongs to a station beside the
 * ship stays there, its paintings, carts, mobs and items as well as somebody who left the game standing on its floor (W1); a
 * new spot is never inside or close above a planet (W5, W7); an error half way puts everything back (W2). The review of that:
 * the wheels of Trackwork are bodies of their own and go along with their ship (RB1); what Clockwork's hinges and hoses hold is
 * read from their blocks, because after a server start their joints are not there yet (RB2); a ship that still flies has its way
 * loaded ahead of it, and the operator reads which ship was not ready (RB7).
 */
final class SpaceSizeMove {
    /** What a change would do; {@code notes}: what the operator should know before confirming it. */
    record Report(int players, int ships, int stations, List<String> lines, List<String> notes) {
    }

    /** Ships whose boxes come this close to each other move as one. Valkyrien Skies does not tell what a ship that is not loaded
     *  is roped to, so this is longer than any rope (2.13.0: 32). */
    private static final double TOGETHER = 128.0;
    /** Everything within this many blocks of a ship is aboard. */
    private static final double ABOARD = 8.0;
    /** The chunks this far around a ship are loaded: one that still drifts stays inside them from one look to the next. */
    private static final double MARGIN = 24.0;
    /** Empty blocks wanted around a ship at its new spot. */
    private static final double FREE = 3.0;
    private static final int[][] SIDEWAYS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
    /** Four rings of spots a ship's length apart, then four further out (512 to 4,096 blocks: out of a planet's way). */
    private static final int NEAR_RINGS = 4;
    private static final int RINGS = 8;
    private static final int LIMIT = 20 * 90;
    /** Valkyrien Skies' list of joints is emptied and filled again by another thread: it is read in this many ticks at least. */
    private static final int LOOKS = 3;
    /** Looks a fastening to blocks that stay may still show after the docking ports have let go. */
    private static final int LETTING_GO = 8;
    /** A ship that still flies has the chunks of its next second loaded, up to this many blocks. */
    private static final double AHEAD = 512.0;
    private static final String CLOCKWORK = "vs_clockwork";
    /** A station this close to a planet's new edge is named before the change. */
    private static final double STATION_NEAR = 256.0;
    private static final TicketType<ChunkPos> TICKET = TicketType.m_9465_("bons_space_program_space_size", Comparator.comparingLong(ChunkPos::m_45588_), LIMIT * 2);
    private static final String HEIGHT_LIMITER = "cosmos:height_limiter";

    private static Change pending;

    private SpaceSizeMove() {
    }

    /** Ships that move by the same way. */
    private static final class Group {
        final ServerLevel level;
        final Map<ServerShip, AABB> ships = new LinkedHashMap<>();
        double x;
        double z;
        double sideX;
        double sideZ;
        /** The spot looked at: 0 = where the group belongs, then the ones beside it. */
        int tries;
        boolean clear;

        Group(ServerLevel level, ServerShip ship) {
            this.level = level;
            this.ships.put(ship, box(ship));
        }

        double dx() {
            return x + sideX;
        }

        double dz() {
            return z + sideZ;
        }

        List<AABB> here() {
            return List.copyOf(ships.values());
        }

        List<AABB> there() {
            return ships.values().stream().map(b -> b.m_82386_(dx(), 0.0, dz())).toList();
        }

        boolean close(Group other) {
            return ships.values().stream().anyMatch(a -> other.ships.values().stream().anyMatch(b -> b.m_82400_(TOGETHER).m_82381_(a)));
        }

        boolean holds(long id) {
            return ships.keySet().stream().anyMatch(s -> s.getId() == id);
        }

        Set<Long> ids() {
            Set<Long> out = new TreeSet<>();
            ships.keySet().forEach(s -> out.add(s.getId()));
            return out;
        }

        String names() {
            return String.join(", ", ships.keySet().stream().map(SpaceSizeMove::name).toList());
        }

        /** The spot number {@code tries}. */
        void side() {
            if (tries == 0) {
                sideX = sideZ = 0.0;
                return;
            }
            AABB all = ships.values().stream().reduce(AABB::m_82367_).orElseThrow();
            double step = Math.max(all.f_82291_ - all.f_82288_, all.f_82293_ - all.f_82290_) + 48.0;
            int ring = (tries - 1) / SIDEWAYS.length + 1;
            int[] way = SIDEWAYS[(tries - 1) % SIDEWAYS.length];
            double far = ring <= NEAR_RINGS ? ring * step : NEAR_RINGS * step + (256 << (ring - NEAR_RINGS));
            sideX = way[0] * far;
            sideZ = way[1] * far;
        }
    }

    /** Somebody who left the game in a star system: where they are on disk, and where they belong since an earlier change. */
    private record Sleeper(UUID player, ServerLevel level, double x, double y, double z, double toX, double toZ, boolean moved) {
    }

    private record Pair(long a, long b) {
    }

    private static final class Change {
        CommandSourceStack source;
        double from;
        double to;
        int stations;
        int ticks;
        int looks;
        int fastened;
        Map<String, List<SpaceSize.Body>> bodies;
        List<Group> groups = List.of();
        List<Sleeper> sleepers = List.of();
        /** Ships seen joined to each other in any look so far. */
        final Set<Pair> joined = new HashSet<>();
        /** Ships seen joined to blocks of the world, or to a ship that is not there, in the latest look. */
        final Set<Long> grounded = new HashSet<>();
        /** Bodies of Valkyrien Skies that are no ships and hang on one (a wheel of Trackwork), with that ship. */
        final Map<Long, Long> parts = new HashMap<>();
        final Map<ServerLevel, Set<ChunkPos>> held = new HashMap<>();
        /** Chunks as they are on disk, asked for once. */
        final Map<ServerLevel, Map<ChunkPos, CompletableFuture<Optional<CompoundTag>>>> saved = new HashMap<>();
        /** What the last look still had to wait for. */
        final List<String> late = new ArrayList<>();
        boolean opened;

        List<SpaceSize.Body> bodies(ServerLevel level) {
            return bodies.getOrDefault(id(level), List.of());
        }
    }

    private static List<ServerLevel> systems(MinecraftServer server) {
        List<ServerLevel> out = new ArrayList<>();
        for (String system : SpaceSize.SYSTEMS) {
            ServerLevel level = server.m_129880_(ResourceKey.m_135785_(Registries.f_256858_, new ResourceLocation("cosmos", system)));
            if (level != null) {
                out.add(level);
            }
        }
        return out;
    }

    private static int players(MinecraftServer server) {
        return systems(server).stream().mapToInt(l -> l.m_6907_().size()).sum();
    }

    private static String id(ServerLevel level) {
        return level.m_46472_().m_135782_().toString();
    }

    private static String name(ServerShip ship) {
        return ship.getSlug() + " (" + ship.getId() + ")";
    }

    private static AABB box(ServerShip ship) {
        AABBdc b = ship.getShipAABB() == null ? null : ship.getWorldAABB();
        if (b != null && b.maxX() - b.minX() > 0.0 && b.maxX() - b.minX() < 4096.0 && b.maxZ() - b.minZ() < 4096.0) {
            return new AABB(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
        }
        Vector3dc at = ship.getTransform().getPositionInWorld();     // a ship without blocks
        return new AABB(at.x() - 1.0, at.y() - 1.0, at.z() - 1.0, at.x() + 1.0, at.y() + 1.0, at.z() + 1.0);
    }

    // ---------------------------------------------------------------- the plan

    private static Change begin(MinecraftServer server, double to) {
        Change c = new Change();
        c.from = SpaceSize.of(server);
        c.to = to;
        c.bodies = SpaceSize.bodies(MeteorFields.cosmicData());
        look(server, c);
        fastenings(c, false);
        return c;
    }

    /** The ships as they are now, in groups, and which way each group goes. Spots tried before are kept. */
    private static void look(MinecraftServer server, Change c) {
        Map<Set<Long>, Integer> tried = new HashMap<>();
        c.groups.forEach(g -> tried.put(g.ids(), g.tries));
        c.groups = new ArrayList<>();
        c.stations = 0;
        c.grounded.clear();
        for (ServerLevel level : systems(server)) {
            c.stations += StationRecords.get(level).stations().size();
            String dim = VSGameUtilsKt.getDimensionId(level);
            List<Group> here = new ArrayList<>();
            for (ServerShip ship : VSGameUtilsKt.getShipObjectWorld(level).getAllShips()) {
                if (dim.equals(ship.getChunkClaimDimension())) {
                    here.add(new Group(level, ship));
                }
            }
            joints(c, level, dim, here);
            for (int i = 0; i < here.size(); ) {
                Group g = here.get(i);
                Group other = here.stream().filter(o -> o != g && (g.close(o) || joined(c, g, o))).findFirst().orElse(null);
                if (other == null) {
                    i++;
                    continue;
                }
                here.remove(other);
                g.ships.putAll(other.ships);
                i = 0;                                         // the larger group may reach another one
            }
            List<SpaceSize.Body> bodies = c.bodies(level);
            for (Group g : here) {
                Vector3dc lead = null;                         // the ship closest to a planet leads
                for (ServerShip ship : g.ships.keySet()) {
                    Vector3dc at = ship.getTransform().getPositionInWorld();
                    if (lead == null || SpaceSize.gap(bodies, at.x(), at.z(), c.from) < SpaceSize.gap(bodies, lead.x(), lead.z(), c.from)) {
                        lead = at;
                    }
                }
                double[] xz = SpaceSize.moved(bodies, lead.x(), lead.z(), c.from, c.to);
                g.x = xz[0] - lead.x();
                g.z = xz[1] - lead.z();
                g.tries = tried.getOrDefault(g.ids(), 0);
                g.side();
            }
            c.groups.addAll(here);
        }
    }

    /** Which of these ships hang together, and which hang on something that will not move. */
    private static void joints(Change c, ServerLevel level, String dim, List<Group> here) {
        Map<Long, PhysicsEntityServer> loose = VSGameUtilsKt.getShipObjectWorld(level).retrieveLoadedPhysicsEntities();
        for (VSJoint joint : ValkyrienSkiesMod.getOrCreateGTPA(dim).getAllJoints().values()) {
            Long a = joint.getShipId0();
            Long b = joint.getShipId1();
            boolean hasA = a != null && here.stream().anyMatch(g -> g.holds(a));
            boolean hasB = b != null && here.stream().anyMatch(g -> g.holds(b));
            if (hasA && hasB) {
                c.joined.add(new Pair(a, b));
            } else if (hasA || hasB) {
                Long end = hasA ? b : a;
                if (end != null && loose.containsKey(end)) {
                    c.parts.put(end, hasA ? a : b);
                } else {
                    c.grounded.add(hasA ? a : b);
                }
            }
        }
    }

    /**
     * Clockwork's hinges, extendons and gas hoses keep in their block entities what they hold; the joint is made when those tick,
     * and without a player near that never happens after a server start. So their blocks are asked: those of the world around
     * each ship, and the ship's own where they are loaded. False while a chunk is still being read from the disk (only with
     * {@code disk}: a hose that has not ticked yet does not even tell where its other end is).
     */
    private static boolean fastenings(Change c, boolean disk) {
        boolean known = true;
        for (Group g : c.groups) {
            Set<ChunkPos> near = new LinkedHashSet<>();
            g.ships.values().forEach(b -> near.addAll(chunks(b, MARGIN)));
            g.ships.keySet().forEach(s -> s.getActiveChunksSet().forEach((x, z) -> {
                near.add(new ChunkPos(x, z));
            }));
            for (ChunkPos p : near) {
                LevelChunk chunk = g.level.m_7726_().m_7131_(p.f_45578_, p.f_45579_);
                for (BlockEntity be : chunk == null ? List.<BlockEntity>of() : List.copyOf(chunk.m_62954_().values())) {
                    ResourceLocation type = ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(be.m_58903_());
                    if (type != null && CLOCKWORK.equals(type.m_135827_())) {
                        known &= fastening(c, g.level, be, type.m_135815_(), disk);
                    }
                }
            }
        }
        return known;
    }

    private static boolean fastening(Change c, ServerLevel level, BlockEntity be, String type, boolean disk) {
        CompoundTag tag = be.m_187482_();
        if (tag.m_128441_("ShiptraptionID")) {
            tie(c, level, be.m_58899_(), null, tag.m_128454_("ShiptraptionID"));
            return true;
        }
        BlockPos end = end(tag);
        if (end == null && disk && (type.contains("hose") || type.contains("extendon"))) {
            ChunkPos p = new ChunkPos(be.m_58899_());
            CompletableFuture<Optional<CompoundTag>> saved = c.saved.computeIfAbsent(level, l -> new HashMap<>())
                    .computeIfAbsent(p, q -> level.m_7726_().f_8325_.m_223454_(q));
            if (!saved.isDone()) {
                return false;
            }
            CompoundTag chunk = saved.isCompletedExceptionally() ? null : saved.join().orElse(null);
            for (Tag one : chunk == null ? new ListTag() : chunk.m_128437_("block_entities", 10)) {
                if (one instanceof CompoundTag t && new BlockPos(t.m_128451_("x"), t.m_128451_("y"), t.m_128451_("z")).equals(be.m_58899_())) {
                    end = end(t);
                }
            }
        }
        if (end != null) {
            tie(c, level, be.m_58899_(), end, null);
        }
        return true;
    }

    /** Where a hose, an extendon or a spinoff bearing has its other end. */
    private static BlockPos end(CompoundTag tag) {
        for (String key : new String[]{"ConnectedPos", "partner"}) {
            if (tag.m_128441_(key + "X")) {
                return new BlockPos(tag.m_128451_(key + "X"), tag.m_128451_(key + "Y"), tag.m_128451_(key + "Z"));
            }
        }
        return null;
    }

    /** The block at {@code from} holds the block at {@code to}, or the ship {@code whole}. */
    private static void tie(Change c, ServerLevel level, BlockPos from, BlockPos to, Long whole) {
        Ship a = VSGameUtilsKt.getShipManagingPos(level, from);
        Ship b = to == null ? null : VSGameUtilsKt.getShipManagingPos(level, to);
        Long first = a == null ? null : a.getId();
        Long second = b == null ? whole : Long.valueOf(b.getId());
        if (first != null && second != null) {
            c.joined.add(new Pair(first, second));
            return;
        }
        BlockPos ground = first == null ? from : to;
        if (ground == null || VSGameUtilsKt.isBlockInShipyard(level, ground)) {
            return;                                                  // of a ship that is gone
        }
        Long ship = first == null ? second : first;
        if (ship != null && c.groups.stream().anyMatch(g -> g.level == level && g.holds(ship))) {
            c.grounded.add(ship);
        }
    }

    private static boolean joined(Change c, Group g, Group o) {
        return c.joined.stream().anyMatch(p -> g.holds(p.a()) && o.holds(p.b()) || g.holds(p.b()) && o.holds(p.a()));
    }

    private static List<String> lines(Change c) {
        List<String> out = new ArrayList<>();
        for (Group g : c.groups) {
            for (ServerShip ship : g.ships.keySet()) {
                Vector3dc at = ship.getTransform().getPositionInWorld();
                out.add(String.format(Locale.ROOT, "%s in %s: %.0f %.0f %.0f -> %.0f %.0f %.0f", name(ship), g.level.m_46472_().m_135782_().m_135815_(),
                        at.x(), at.y(), at.z(), at.x() + g.dx(), at.y(), at.z() + g.dz()));
            }
        }
        return out;
    }

    /** What an operator should read before confirming. */
    private static List<String> notes(MinecraftServer server, Change c) {
        List<String> out = new ArrayList<>();
        String tied = grounded(c);
        if (!tied.isEmpty()) {
            out.add(tied + ": fastened to blocks that stay behind. A docking port of this mod lets go by itself; a rope, a bearing or anything "
                    + "else has to be taken off first, or the change is called off");
        }
        if (!c.groups.isEmpty() && ModList.get().isLoaded(CLOCKWORK)) {
            out.add("Clockwork's bearings, extendons and gas hoses between a ship and blocks that stay are looked for again when the change begins (up to "
                    + (int) MARGIN + " blocks from the ship); when there is one, the change is called off and names the ship");
        }
        for (Group g : c.groups) {
            for (ServerShip ship : g.ships.keySet()) {
                double speed = ship.getVelocity().length();
                if (speed > 1.0) {
                    out.add(String.format(Locale.ROOT, "%s still flies (%.0f blocks/s): it will stand still at its new place", name(ship), speed));
                }
            }
        }
        for (ServerLevel level : systems(server)) {
            for (StationRecords.Station s : StationRecords.get(level).stations()) {
                double x = s.origin().m_123341_() + s.size().m_123341_() / 2.0;
                double z = s.origin().m_123343_() + s.size().m_123343_() / 2.0;
                double gap = SpaceSize.gap(c.bodies(level), x, z, c.to);
                if (gap < STATION_NEAR) {
                    out.add(String.format(Locale.ROOT, "the station at %.0f %d %.0f in %s (built at %s) would then stand %s", x, s.origin().m_123342_(), z,
                            level.m_46472_().m_135782_().m_135815_(), s.planet().m_135782_(),
                            gap <= 0.0 ? "inside the space of a planet that moves there" : Math.round(gap) + " blocks from a planet that moves there"));
                }
            }
        }
        return out;
    }

    private static String grounded(Change c) {
        return String.join(", ", c.groups.stream().flatMap(g -> g.ships.keySet().stream()).filter(s -> c.grounded.contains(s.getId()))
                .map(SpaceSizeMove::name).toList());
    }

    static boolean busy() {
        return pending != null;
    }

    /** What the change would do; {@code go}: begins it, too (tick() finishes it within seconds and tells the source). */
    static Report run(CommandSourceStack source, double to, boolean go) {
        MinecraftServer server = source.m_81377_();
        Change c = begin(server, to);
        int players = players(server);
        List<String> lines = lines(c);
        List<String> notes = notes(server, c);
        if (go && players == 0 && pending == null) {
            c.source = source;
            c.sleepers = sleepers(server);
            pending = c;
        }
        return new Report(players, lines.size(), c.stations, lines, notes);
    }

    // ---------------------------------------------------------------- getting ready

    static void tick(TickEvent.ServerTickEvent event) {
        Change c = pending;
        if (c == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        try {
            if (players(server) > 0) {
                callOff(c, "nothing was moved: somebody went to space");
            } else if (++c.ticks > LIMIT) {
                callOff(c, "nothing was moved: not ready in time: " + (c.late.isEmpty() ? "the ships" : String.join("; ", c.late)));
            } else if (c.ticks % 5 == 0) {
                attempt(server, c);
            }
        } catch (RuntimeException e) {                               // apply() has put everything back by itself
            BonsSpaceProgram.LOG.error("Bons Space Program [worlds]: the space size could not be changed", e);
            callOff(c, "nothing was moved: an error, see the log");
        }
    }

    /** One look at everything; changes the size in this same tick when all of it is ready. */
    private static void attempt(MinecraftServer server, Change c) {
        look(server, c);
        c.late.clear();
        for (Group g : c.groups) {
            hold(c, g, 0.0, 0.0);
            if (!loaded(g.level, g.here())) {
                c.late.add("the surroundings of " + g.names() + flying(g));
            }
        }
        for (Sleeper s : c.sleepers) {
            List<AABB> at = List.of(new AABB(s.x, s.y, s.z, s.x, s.y, s.z));
            hold(c, s.level, at);
            if (!loaded(s.level, at)) {
                c.late.add(String.format(Locale.ROOT, "the place of the player %s (%.0f %.0f %.0f)", s.player, s.x, s.y, s.z));
            }
        }
        if (!c.late.isEmpty()) {
            return;
        }
        if (!fastenings(c, true)) {
            c.late.add("what Clockwork's hoses are fastened to");
            return;
        }
        for (Group g : c.groups) {
            if (!settle(c, g)) {
                c.late.add("the new place of " + g.names() + flying(g));
                if (g.tries > RINGS * SIDEWAYS.length) {
                    callOff(c, "nothing was moved: no free spot for " + g.names());
                }
                return;
            }
        }
        if (++c.looks < LOOKS) {
            return;
        }
        int opened = 0;
        for (Group g : c.groups) {
            opened += DockingPortBlockEntity.letGoOfOthers(g.level, g.ids());
        }
        if (opened > 0) {
            c.opened = true;
            return;                                                  // the joint is gone a moment later
        }
        if (!c.grounded.isEmpty()) {
            if (++c.fastened > LETTING_GO) {
                callOff(c, "nothing was moved: fastened to blocks that stay behind (a rope, a bearing, a hose): " + grounded(c) + ". Take that off first");
            }
            return;
        }
        apply(server, c);
    }

    static void stopped(ServerStoppedEvent event) {
        pending = null;
    }

    private static void callOff(Change c, String because) {
        String why = because + (c.opened ? ". Docking ports to a station had let go already: look whether they have locked again" : "");
        release(c);
        pending = null;
        BonsSpaceProgram.LOG.warn("Bons Space Program [worlds]: space size stays {}, {}", c.from, why);
        c.source.m_81352_(Component.m_237113_("Space size stays " + c.from + ", " + why));
    }

    private static List<ChunkPos> chunks(AABB box, double margin) {
        List<ChunkPos> out = new ArrayList<>();
        AABB b = box.m_82400_(margin);
        for (int x = (int) Math.floor(b.f_82288_) >> 4; x <= (int) Math.floor(b.f_82291_) >> 4; x++) {
            for (int z = (int) Math.floor(b.f_82290_) >> 4; z <= (int) Math.floor(b.f_82293_) >> 4; z++) {
                out.add(new ChunkPos(x, z));
            }
        }
        return out;
    }

    private static void hold(Change c, ServerLevel level, List<AABB> boxes) {
        Set<ChunkPos> held = c.held.computeIfAbsent(level, l -> new LinkedHashSet<>());
        for (AABB box : boxes) {
            for (ChunkPos p : chunks(box, MARGIN)) {
                if (held.add(p)) {
                    level.m_7726_().m_8387_(TICKET, p, 1, p);
                }
            }
        }
    }

    /** Around the ships of {@code g}, {@code dx} and {@code dz} from where they are; one that still flies has its next second's way loaded, too. */
    private static void hold(Change c, Group g, double dx, double dz) {
        List<AABB> boxes = new ArrayList<>();
        g.ships.forEach((ship, box) -> {
            Vector3dc v = ship.getVelocity();
            boxes.add(box.m_82386_(dx, 0.0, dz).m_82363_(ahead(v.x()), 0.0, ahead(v.z())));
        });
        hold(c, g.level, boxes);
    }

    private static double ahead(double speed) {
        return Double.isFinite(speed) ? Math.max(-AHEAD, Math.min(AHEAD, speed)) : 0.0;
    }

    private static String flying(Group g) {
        double most = g.ships.keySet().stream().mapToDouble(s -> s.getVelocity().length()).max().orElse(0.0);
        return most > 1.0 ? String.format(Locale.ROOT, " (still flying at %.0f blocks/s: stop it first)", most) : "";
    }

    private static void release(Change c) {
        c.held.forEach((level, held) -> held.forEach(p -> level.m_7726_().m_8438_(TICKET, p, 1, p)));
        c.held.clear();
    }

    private static boolean loaded(ServerLevel level, List<AABB> boxes) {
        for (AABB box : boxes) {
            for (ChunkPos p : chunks(box, ABOARD)) {
                if (level.m_7726_().m_7131_(p.f_45578_, p.f_45579_) == null || !level.m_143319_(p.m_45588_())) {
                    return false;
                }
            }
        }
        return true;
    }

    /** True when the group's new spot is free; false while its chunks load, or (tries past the last spot) when none is. */
    private static boolean settle(Change c, Group g) {
        for (; g.tries <= RINGS * SIDEWAYS.length; g.tries++) {
            g.side();
            if (!clearOfPlanets(c, g)) {
                continue;
            }
            hold(c, g, g.dx(), g.dz());
            if (!loaded(g.level, g.there())) {
                return false;
            }
            if (free(c, g)) {
                g.clear = true;
                return true;
            }
        }
        return false;
    }

    /**
     * No planet closer than where one takes a ship down by itself (ShipTravel), unless the ship was that close before.
     * 2.13.0 asked this for the spots beside the first one only, with 64 blocks from the planet's edge.
     */
    private static boolean clearOfPlanets(Change c, Group g) {
        for (AABB box : g.ships.values()) {
            double x = (box.f_82288_ + box.f_82291_) / 2.0;
            double z = (box.f_82290_ + box.f_82293_) / 2.0;
            double reach = Math.max(Math.hypot(box.f_82291_ - box.f_82288_, box.f_82293_ - box.f_82290_) / 2.0 + 64.0, ShipTravel.CAPTURE_RANGE + 32.0);
            double before = SpaceSize.gap(c.bodies(g.level), x, z, c.from);
            if (SpaceSize.gap(c.bodies(g.level), x + g.dx(), z + g.dz(), c.to) < Math.min(before - 1.0, reach)) {
                return false;
            }
        }
        return true;
    }

    private static boolean free(Change c, Group g) {
        for (AABB there : g.there()) {
            AABB want = there.m_82400_(FREE);
            for (Group o : c.groups) {
                if (o != g && o.clear && o.level == g.level && o.there().stream().anyMatch(b -> b.m_82381_(want))) {
                    return false;
                }
            }
            if (!empty(g, want)) {
                return false;
            }
        }
        return true;
    }

    private static boolean empty(Group g, AABB want) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int low = Math.max(g.level.m_141937_(), (int) Math.floor(want.f_82289_));
        int high = Math.min(g.level.m_151558_() - 1, (int) Math.floor(want.f_82292_));
        for (ChunkPos p : chunks(want, 0.0)) {
            LevelChunk chunk = g.level.m_7726_().m_7131_(p.f_45578_, p.f_45579_);
            if (chunk == null) {
                return false;
            }
            for (int y = low; y <= high; y++) {
                if (chunk.m_7103_()[chunk.m_151564_(y)].m_188008_()) {
                    y |= 15;                                         // an empty section
                    continue;
                }
                for (int x = Math.max(p.m_45604_(), (int) Math.floor(want.f_82288_)); x <= Math.min(p.m_45608_(), (int) Math.floor(want.f_82291_)); x++) {
                    for (int z = Math.max(p.m_45605_(), (int) Math.floor(want.f_82290_)); z <= Math.min(p.m_45609_(), (int) Math.floor(want.f_82293_)); z++) {
                        BlockState state = chunk.m_8055_(at.m_122178_(x, y, z));
                        if (!state.m_60795_() && !limiter(state)) {
                            BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: {} would arrive in {} at {} {} {}; it goes beside it",
                                    g.names(), ForgeRegistries.BLOCKS.getKey(state.m_60734_()), x, y, z);
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    /** Cosmic Horizons' invisible ceiling and floor of space. */
    private static boolean limiter(BlockState state) {
        return HEIGHT_LIMITER.equals(String.valueOf(ForgeRegistries.BLOCKS.getKey(state.m_60734_())));
    }

    // ---------------------------------------------------------------- the change itself

    private static void apply(MinecraftServer server, Change c) {
        List<String> lines = lines(c);
        Map<Entity, Group> aboard = aboard(c);
        Map<UUID, CompoundTag> before = SpaceSize.away(server);
        Map<UUID, CompoundTag> away = away(c);
        List<Runnable> undo = new ArrayList<>();
        try {
            for (Group g : c.groups) {
                for (ServerShip ship : g.ships.keySet()) {
                    Vector3dc at = new Vector3d(ship.getTransform().getPositionInWorld());
                    boolean frozen = ship.isStatic();
                    undo.add(() -> put(server, ship, at, frozen));
                    put(server, ship, new Vector3d(at.x() + g.dx(), at.y(), at.z() + g.dz()), frozen);
                }
            }
            Map<Long, PhysicsEntityServer> loose = VSGameUtilsKt.getShipObjectWorld(server).retrieveLoadedPhysicsEntities();
            c.parts.forEach((id, ship) -> {
                PhysicsEntityServer part = loose.get(id);
                Group g = c.groups.stream().filter(o -> o.holds(ship)).findFirst().orElse(null);
                if (part != null && g != null) {
                    Vector3dc at = new Vector3d(part.getShipTransform().getPositionInWorld());
                    undo.add(() -> put(server, part, at));
                    put(server, part, new Vector3d(at.x() + g.dx(), at.y(), at.z() + g.dz()));
                }
            });
            aboard.forEach((e, g) -> {
                Vec3 at = e.m_20182_();
                undo.add(() -> put(e, at));
                put(e, at.m_82520_(g.dx(), 0.0, g.dz()));
            });
            undo.add(() -> SpaceSize.set(server, c.from, before));
            SpaceSize.set(server, c.to, away);
        } catch (Throwable t) {
            boolean all = true;
            for (int i = undo.size() - 1; i >= 0; i--) {
                try {
                    undo.get(i).run();
                } catch (RuntimeException | LinkageError again) {
                    all = false;
                    BonsSpaceProgram.LOG.error("Bons Space Program [worlds]: something could not be put back", again);
                }
            }
            if (t instanceof VirtualMachineError fatal) {
                throw fatal;
            }
            BonsSpaceProgram.LOG.error("Bons Space Program [worlds]: the space size could not be changed", t);
            callOff(c, all ? "an error stopped it (see the log) and everything is back where it was"
                    : "but an error stopped it half way and not everything could be put back (see the log): stop the server and restore the world's backup");
            return;
        }
        String trouble = null;
        try {                                                        // from here on the size IS the new one
            CosmicSpaceSize.reload(server);
            ServerLevel gaia = server.m_129880_(GaiaObservatory.GAIA);
            if (gaia != null) {
                ObservatoryRecord.get(gaia).moveOn();
            }
            bons.spaceprogram.wonders.Wonders.forgetPlans();
        } catch (RuntimeException | LinkageError e) {
            BonsSpaceProgram.LOG.error("Bons Space Program [worlds]: the space size is {} now and the ships have moved, but the planets were not told", c.to, e);
            trouble = "The planets did not follow yet (an error, see the log): restart the server before anybody goes to space";
        }
        release(c);
        pending = null;
        lines.forEach(l -> BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: ship {}", l));
        BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: space size changed from {} to {}; {} ships moved with {} entities aboard, {} players away in space, {} stations stay",
                c.from, c.to, lines.size(), aboard.size(), away.size(), c.stations);
        try {
            server.m_195514_(true, false, true);                     // ships, size and positions belong together on disk
        } catch (RuntimeException | LinkageError e) {                // all of it has moved: never "nothing was moved"
            BonsSpaceProgram.LOG.error("Bons Space Program [worlds]: the space size is {} now and the ships have moved, but the world could not be saved", c.to, e);
            trouble = (trouble == null ? "" : trouble + ". ") + "The world could not be saved (an error, see the log): run save-all before the server stops, and do not repeat this command";
        }
        lines.forEach(l -> c.source.m_288197_(() -> Component.m_237113_("Moved " + l), false));
        c.source.m_288197_(() -> Component.m_237113_("Space size is now " + c.to + ": " + lines.size() + " ships moved, " + c.stations + " stations stay where they are"), true);
        if (trouble != null) {
            c.source.m_81352_(Component.m_237113_(trouble));
        }
    }

    /** The ship stands still at {@code at}, turned as it was; one that was frozen stays frozen. */
    private static void put(MinecraftServer server, ServerShip ship, Vector3dc at, boolean frozen) {
        if (ship.isStatic()) {
            ship.setStatic(false);
        }
        VSGameUtilsKt.getShipObjectWorld(server).teleportShip(ship, ValkyrienSkiesMod.getVsCore().newShipTeleportData(
                new Vector3d(at), new Quaterniond(ship.getTransform().getShipToWorldRotation()),
                new Vector3d(), new Vector3d(), ship.getChunkClaimDimension(), null, ship.getTransform().getPositionInShip()));
        if (frozen) {
            ship.setStatic(true);
        }
        ArrivalHold.moved(ship.getId(), at);
    }

    /** A wheel, turned as it was. */
    private static void put(MinecraftServer server, PhysicsEntityServer part, Vector3dc at) {
        VSGameUtilsKt.getShipObjectWorld(server).teleportPhysicsEntity(part, ValkyrienSkiesMod.getVsCore().newShipTeleportData(new Vector3d(at),
                new Quaterniond(part.getShipTransform().getShipToWorldRotation()), new Vector3d(), new Vector3d(), null, null, null));
    }

    private static void put(Entity entity, Vec3 at) {
        forget(entity);
        entity.m_146897_().forEach(SpaceSizeMove::forget);
        entity.m_6021_(at.f_82479_, at.f_82480_, at.f_82481_);
    }

    /** Else Valkyrien Skies drags it along with its ship a second time. */
    private static void forget(Entity entity) {
        if (entity instanceof IEntityDraggingInformationProvider p) {
            EntityDraggingInformation info = p.getDraggingInformation();
            info.setLastShipStoodOn(null);
            info.setAddedMovementLastTick(new Vector3d());
        }
    }

    /** Everything that stands on the ships. */
    private static Map<Entity, Group> aboard(Change c) {
        Map<Entity, Group> out = new LinkedHashMap<>();
        for (Group g : c.groups) {
            for (AABB box : g.ships.values()) {
                for (Entity e : g.level.m_6249_((Entity) null, box.m_82400_(ABOARD), e -> aboard(g.level, e, box))) {
                    out.putIfAbsent(e, g);
                }
            }
        }
        return out;
    }

    /**
     * Valkyrien Skies keeps a painting, frame, armour stand, cart, seat or contraption of a ship in the shipyard: it goes with
     * the ship's blocks, and one in the world's own coordinates belongs to the station beside it (as ShipTeleporter.addRider).
     */
    private static boolean aboard(ServerLevel level, Entity e, AABB ship) {
        return !(e instanceof ServerPlayer) && !(e instanceof PartEntity<?>) && !(e instanceof HangingEntity) && !e.m_20159_()
                && !VSGameUtilsKt.isBlockInShipyard(level, e.m_20185_(), e.m_20186_(), e.m_20189_()) && !VSEntityManager.isShipyardEntity(e)
                && !onBlocks(level, e.m_20185_(), e.m_20186_(), e.m_20189_(), e.m_20205_() / 2.0, inside(ship, e.m_20185_(), e.m_20186_(), e.m_20189_()));
    }

    /** In the ship's box, or standing on its highest blocks. */
    private static boolean inside(AABB ship, double x, double y, double z) {
        return ship.m_82363_(0.0, 0.5, 0.0).m_82393_(x, y, z);
    }

    /**
     * Whether something stands on blocks of the world itself, which stay: directly on them inside a ship's box (under a wing),
     * within two blocks of them (a jump, a saddle) outside of it. A deck is in the shipyard and never found here.
     */
    private static boolean onBlocks(ServerLevel level, double x, double y, double z, double half, boolean insideShip) {
        double r = Math.max(0.0, half - 0.01);
        for (int dy = 0; dy <= (insideShip ? 0 : 2); dy++) {
            for (int i = -1; i <= 1; i++) {
                for (int k = -1; k <= 1; k++) {
                    BlockPos p = BlockPos.m_274561_(x + i * r, y - 0.05 - dy, z + k * r);
                    BlockState state = level.m_8055_(p);
                    if (!state.m_60812_(level, p).m_83281_() && !limiter(state)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Everybody who left the game in a star system. */
    private static List<Sleeper> sleepers(MinecraftServer server) {
        Map<UUID, CompoundTag> before = SpaceSize.away(server);
        List<Sleeper> out = new ArrayList<>();
        File[] files = server.m_129843_(LevelResource.f_78176_).toFile().listFiles((d, n) -> n.endsWith(".dat"));
        for (File f : files == null ? new File[0] : files) {
            try {
                UUID player = UUID.fromString(f.getName().substring(0, f.getName().length() - 4));
                if (server.m_6846_().m_11259_(player) != null) {
                    continue;                                        // in the game, and not in space (checked)
                }
                CompoundTag tag = NbtIo.m_128937_(f);
                ListTag pos = tag.m_128437_("Pos", 6);
                ServerLevel level = systems(server).stream().filter(l -> id(l).equals(tag.m_128461_("Dimension"))).findFirst().orElse(null);
                if (level == null || pos.size() != 3) {
                    continue;
                }
                CompoundTag was = before.get(player);                // not back since an earlier change
                double x = pos.m_128772_(0);
                double z = pos.m_128772_(2);
                out.add(new Sleeper(player, level, x, pos.m_128772_(1), z, was == null ? x : was.m_128459_("ToX"), was == null ? z : was.m_128459_("ToZ"), was != null));
            } catch (IllegalArgumentException | IOException e) {
                BonsSpaceProgram.LOG.debug("Bons Space Program [worlds]: {} is no player file: {}", f.getName(), e.toString());
            }
        }
        return out;
    }

    /** Where those players stand on disk and where they belong now; nothing for one whose floor stays (a station). */
    private static Map<UUID, CompoundTag> away(Change c) {
        Map<UUID, CompoundTag> out = new HashMap<>();
        for (Sleeper s : c.sleepers) {
            double[] to = SpaceSize.moved(c.bodies(s.level), s.toX, s.toZ, c.from, c.to);
            boolean inside = false;
            for (Group g : c.groups) {
                for (AABB box : g.ships.values()) {
                    if (g.level == s.level && box.m_82400_(ABOARD).m_82393_(s.toX, s.y, s.toZ)) {
                        to = new double[]{s.toX + g.dx(), s.toZ + g.dz()};
                        inside |= inside(box, s.toX, s.y, s.toZ);
                    }
                }
            }
            if (!s.moved && onBlocks(s.level, s.x, s.y, s.z, 0.3, inside)) {
                continue;
            }
            CompoundTag place = new CompoundTag();
            place.m_128359_("Dimension", id(s.level));
            place.m_128347_("X", s.x);
            place.m_128347_("Z", s.z);
            place.m_128347_("ToX", to[0]);
            place.m_128347_("ToZ", to[1]);
            out.put(s.player, place);
        }
        return out;
    }
}
