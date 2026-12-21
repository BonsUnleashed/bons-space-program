package bons.spaceprogram.lifesupport;

import bons.spaceprogram.compat.mixin.AdAstraPlanetHandlerAccessor;
import bons.spaceprogram.lifesupport.mixin.BubbleCellsAccessor;
import bons.spaceprogram.ships.api.ShipTravelEvent;
import earth.terrarium.adastra.api.systems.GravityApi;
import earth.terrarium.adastra.api.systems.OxygenApi;
import earth.terrarium.adastra.api.systems.PlanetData;
import earth.terrarium.adastra.api.systems.TemperatureApi;
import earth.terrarium.adastra.common.blockentities.machines.GravityNormalizerBlockEntity;
import earth.terrarium.adastra.common.blockentities.machines.OxygenDistributorBlockEntity;
import earth.terrarium.adastra.common.handlers.PlanetHandler;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.api.ships.properties.ChunkClaim;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * 2.4.0 (JOURNEY): a ship's cabin air goes with the ship when it jumps between worlds.
 *
 * <p>Ad Astra keeps air, temperature and gravity per block, per level (PlanetHandler). An oxygen distributor or gravity
 * normalizer on a Valkyrien Skies ship fills cells in the ship's shipyard; Valkyrien Skies moves a ship to another world by
 * copying its shipyard chunks (the same cells) into the new level, but Ad Astra's cells stayed in the old level and the
 * machine's copy starts with an empty bubble list (Ad Astra never saves it), so the cabin had no air until the machine's
 * next refresh: 45 to 60 ticks without air after every launch and landing in the journey rigs (2026-10-18/19), and every
 * jump left the old cells behind for good. Now, at the jump (ShipTravelEvent, before anything moves):
 * <ul>
 * <li>each working distributor and normalizer of the ship fills its cells in the new level at once (air and 22 C, or its
 * gravity), after dropping cells an earlier build left in the ship's claim there;</li>
 * <li>once Valkyrien Skies has moved the ship, the machines' copies get their bubble lists back (so their next refresh
 * clears what they no longer fill, or everything if they stop), and the old level forgets the ship's cells.</li>
 * </ul>
 * A ship that never arrives (Valkyrien Skies refused the jump) keeps its cells where it is. Server thread only.
 */
public final class CabinAir {
    /** The distributor's temperature (OxygenDistributorBlockEntity.tickOxygen sets 22 C). */
    private static final short CABIN_TEMPERATURE = 22;
    /** How long after a jump the hand-over waits for Valkyrien Skies to move the ship (it takes 1 to 5 ticks). */
    private static final int FOLLOW_TICKS = 200;

    /** A working machine of the ship: its shipyard position (the same in both worlds), its cells, what it sets there. */
    private record Machine(BlockPos pos, Set<BlockPos> cells, boolean oxygen, float gravity) {
    }

    private static final class Follow {
        final long shipId;
        final ResourceKey<Level> from;
        final ResourceKey<Level> to;
        final ChunkClaim claim;
        final List<Machine> machines;
        final long until;
        boolean arrived;
        /** 2.6.0: which machines' copies have their bubble lists back. */
        final boolean[] handed;

        Follow(long shipId, ResourceKey<Level> from, ResourceKey<Level> to, ChunkClaim claim, List<Machine> machines, long until) {
            this.shipId = shipId;
            this.from = from;
            this.to = to;
            this.claim = claim;
            this.machines = machines;
            this.until = until;
            this.handed = new boolean[machines.size()];
        }
    }

    private static final List<Follow> FOLLOWS = new ArrayList<>();

    private CabinAir() {
    }

    /** ShipTravelEvent (every ship of a jumping group, still in the old level). */
    static void travel(ShipTravelEvent event) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        ServerLevel from = server.m_129880_(event.getOldLevel());
        ServerLevel to = server.m_129880_(event.getNewLevel());
        ServerShip ship = event.getShip();
        if (from == null || to == null) {
            return;
        }
        // 2.5.1 (space sweep 4 review): a jump inside one world (Cosmic Horizons' Travel to a planet of the same system) needs
        // the arrival mapping too: the crew stands at the target while Valkyrien Skies still places the ship where it was
        ArrivalMap.arrive(ship, to, event.getPosition(), event.getRotation(), server.m_129921_());
        if (from == to) {
            return;   // the shipyard, and the cabin air in it, stays in this world: nothing to carry
        }
        if (!LifeConfig.carryCabinAir()) {
            return;
        }
        ChunkClaim claim = ship.getChunkClaim();
        List<Machine> machines = machines(from, ship);
        int dropped = drop(to, claim);
        int cells = 0;
        for (Machine m : machines) {
            if (m.oxygen) {
                OxygenApi.API.setOxygen(to, m.cells, true);
                TemperatureApi.API.setTemperature(to, m.cells, CABIN_TEMPERATURE);
            } else {
                GravityApi.API.setGravity(to, m.cells, m.gravity);
            }
            cells += m.cells.size();
        }
        FOLLOWS.removeIf(f -> f.shipId == ship.getId());
        FOLLOWS.add(new Follow(ship.getId(), event.getOldLevel(), event.getNewLevel(), claim, machines, server.m_129921_() + FOLLOW_TICKS));
        if (cells > 0 || dropped > 0) {
            BonsLifeSupport.LOG.info("Bons Space Program [life support]: {} ({}) takes its cabin air to {}: {} machines, {} cells{}",
                    ship.getSlug(), ship.getId(), event.getNewLevel().m_135782_(), machines.size(), cells,
                    dropped > 0 ? ", " + dropped + " stale cells dropped there" : "");
        }
    }

    /** Server tick end: hand the bubble lists to the machines' copies once the ship has arrived; forget the old cells. */
    static void tick(MinecraftServer server) {
        if (FOLLOWS.isEmpty()) {
            return;
        }
        long now = server.m_129921_();
        Iterator<Follow> it = FOLLOWS.iterator();
        while (it.hasNext()) {
            Follow f = it.next();
            ServerLevel from = server.m_129880_(f.from);
            ServerLevel to = server.m_129880_(f.to);
            LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getLoadedShips().getById(f.shipId);
            if (from == null || to == null || ship == null) {
                if (now >= f.until) {
                    expire(server, f, from, to);
                    it.remove();
                }
                continue;
            }
            String dim = ship.getChunkClaimDimension();
            if (f.arrived && dim.equals(VSGameUtilsKt.getDimensionId(from))) {
                it.remove();   // back where it came from already: its cells there are its own again
                continue;
            }
            if (!f.arrived && dim.equals(VSGameUtilsKt.getDimensionId(to))) {
                f.arrived = true;
                drop(from, f.claim);
            }
            if (f.arrived && handOver(to, f)) {
                it.remove();
            } else if (now >= f.until) {
                expire(server, f, from, to);
                it.remove();
            }
        }
    }

    static void clear() {
        FOLLOWS.clear();
        ArrivalMap.clear();
    }

    /** The ship's working distributors and normalizers (a stopped one has an empty list) in its loaded shipyard chunks. */
    private static List<Machine> machines(ServerLevel level, ServerShip ship) {
        List<Machine> out = new ArrayList<>();
        ship.getActiveChunksSet().forEach((x, z) -> {
            LevelChunk chunk = level.m_7726_().m_7131_(x, z);
            if (chunk == null) {
                return;
            }
            for (BlockEntity be : chunk.m_62954_().values()) {
                if ((be instanceof OxygenDistributorBlockEntity || be instanceof GravityNormalizerBlockEntity) && !be.m_58901_()
                        && be instanceof BubbleCellsAccessor machine) {
                    Set<BlockPos> cells = machine.bsp_life$cells();
                    if (!cells.isEmpty()) {
                        float gravity = be instanceof GravityNormalizerBlockEntity n ? n.targetGravity() : 0.0F;
                        out.add(new Machine(be.m_58899_().m_7949_(), Set.copyOf(cells), be instanceof OxygenDistributorBlockEntity, gravity));
                    }
                }
            }
        });
        return out;
    }

    /**
     * The copies Valkyrien Skies made in the new level take their bubble lists back, each as soon as it is there (2.6.0:
     * 2.5.x waited until all were); false while one is not there yet.
     */
    private static boolean handOver(ServerLevel to, Follow f) {
        boolean all = true;
        for (int i = 0; i < f.machines.size(); i++) {
            if (f.handed[i]) {
                continue;
            }
            Machine m = f.machines.get(i);
            LevelChunk chunk = to.m_7726_().m_7131_(m.pos.m_123341_() >> 4, m.pos.m_123343_() >> 4);
            BlockEntity be = chunk == null ? null : chunk.m_7702_(m.pos);
            if ((be instanceof OxygenDistributorBlockEntity || be instanceof GravityNormalizerBlockEntity) && be instanceof BubbleCellsAccessor machine) {
                machine.bsp_life$cells().addAll(m.cells);
                f.handed[i] = true;
            } else {
                all = false;
            }
        }
        return all;
    }

    /**
     * 2.6.0 (space sweep 4 R3): the hand-over did not finish in FOLLOW_TICKS (a crewless ship that unloaded right after the
     * jump, a machine broken on the way, a refused jump). The cells carried for machines that never took them back are
     * dropped in the new world: 2.5.x left that air there for good with no machine behind it (a working machine fills its
     * bubble again at its next refresh). The old world forgets the ship's cells unless the ship is still there.
     */
    private static void expire(MinecraftServer server, Follow f, ServerLevel from, ServerLevel to) {
        int dropped = 0;
        if (to != null) {
            for (int i = 0; i < f.machines.size(); i++) {
                if (!f.handed[i]) {
                    dropped += forget(to, f.machines.get(i).cells);
                }
            }
        }
        ServerShip ship = VSGameUtilsKt.getShipObjectWorld(server).getAllShips().getById(f.shipId);
        if (from != null && (ship == null || !ship.getChunkClaimDimension().equals(VSGameUtilsKt.getDimensionId(from)))) {
            drop(from, f.claim);
        }
        if (dropped > 0) {
            BonsLifeSupport.LOG.info("Bons Space Program [life support]: ship {}: the cabin air hand-over in {} timed out; {} cells without a machine dropped",
                    f.shipId, f.to.m_135782_(), dropped);
        }
    }

    /** Remove these cells of {@code level} from Ad Astra's store; how many there were (see drop). */
    private static int forget(ServerLevel level, Set<BlockPos> cells) {
        // 2.6.12 (space sweep 6 K3): and from the gravity bubble coverage, which only Ad Astra's own setGravity calls update
        bons.spaceprogram.compat.GravityBubbles.forgetCells(level, cells);
        if (!((Object) PlanetHandler.read(level) instanceof AdAstraPlanetHandlerAccessor store)) {
            return 0;
        }
        Map<BlockPos, PlanetData> data = store.bsp_compat$planetData();
        int before = data.size();
        data.keySet().removeAll(cells);
        return before - data.size();
    }

    /** Remove every Ad Astra cell of {@code level} inside the ship's chunk claim; how many there were. */
    private static int drop(ServerLevel level, ChunkClaim claim) {
        // 2.6.12 (space sweep 6 K3): the gravity bubble coverage forgets the claim too (it kept a departed ship's cabin cells
        // until the server stopped: its gravity stayed on there with the normalizer gone)
        bons.spaceprogram.compat.GravityBubbles.forgetClaim(level, claim);
        // the compat part's accessor (AdAstraFastPaths); the map is the live store, cleared here like Ad Astra's own removals.
        // Not applied (an Ad Astra outside the checked range): nothing is dropped, the air still travels.
        if (!((Object) PlanetHandler.read(level) instanceof AdAstraPlanetHandlerAccessor store)) {
            return 0;
        }
        Map<BlockPos, PlanetData> data = store.bsp_compat$planetData();
        int before = data.size();
        data.keySet().removeIf(p -> claim.contains(p.m_123341_() >> 4, p.m_123343_() >> 4));
        return before - data.size();
    }
}
