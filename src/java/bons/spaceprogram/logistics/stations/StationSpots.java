package bons.spaceprogram.logistics.stations;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import bons.spaceprogram.logistics.compat.SpaceShipsBridge;
import bons.spaceprogram.logistics.compat.VsBridge;
import earth.terrarium.adastra.common.handlers.SpaceStationHandler;
import earth.terrarium.adastra.common.handlers.base.SpaceStation;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Where a station goes around a planet in a star system. Ring: the smallest horizontal radius around the planet centre
 * at which a station box at station_y keeps clearance_blocks of box distance (Starlance's measure, never more than the
 * round-surface one) from every planet of the system at all 24 test angles (research/scripts/rs_station_spots.py:
 * 650-2425 blocks; Bons Space Ships, like Starlance before it, pulls ships within
 * 128, Cosmic Horizons' landing cube is the planet itself). Slots every slot_spacing blocks along that ring, then on
 * three wider rings; the first slot whose real box (snapped like Ad Astra's own handler: the station chunk's middle
 * block is the hub's landing pit) keeps the clearance, stays clear of other stations and of Valkyrien Skies ships
 * (their blocks live in the shipyard, so a parked ship reads as air: LOGISTICS-07) and is empty, wins. search() also
 * says which of the four reasons left no slot, for the player (EXPLAIN).
 */
public final class StationSpots {
    public record Spot(ChunkPos chunk, BlockPos origin, double ring) {
    }

    /** Why no slot was found: the planet is unknown to Bons Space Ships, station_y does not fit, no ring, every slot taken. */
    public enum Failure { NO_PLANET_DATA, STATION_Y, NO_RING, NO_SLOT }

    /** A spot, or why there is none (shipBlocked: slots skipped because a ship was there). */
    public record Search(Spot spot, Failure failure, int shipBlocked) {
    }

    private static final int TEST_ANGLES = 24;
    private static final int STATION_GAP = 24;
    /** Blocks kept between a new station box and any ship's world box. */
    private static final int SHIP_GAP = 4;

    private StationSpots() {
    }

    /** Template origin for a station whose hub sits at the middle of chunk c (Ad Astra's own formula). */
    public static BlockPos origin(ChunkPos c, Vec3i size, int y) {
        return BlockPos.m_274561_(c.m_151390_() - size.m_123341_() / 2.0F, y, c.m_151393_() - size.m_123343_() / 2.0F);
    }

    public static Spot find(ServerLevel system, ResourceKey<Level> planet, Vec3i size) {
        return search(system, planet, size).spot();
    }

    public static Search search(ServerLevel system, ResourceKey<Level> planet, Vec3i size) {
        SpaceShipsBridge.Planets planets = SpaceShipsBridge.planets(system, planet);
        if (planets == null) {
            Logistics.LOG.warn("Bons Space Program [logistics]: Bons Space Ships knows no planet {} in {} (Cosmic Horizons collision data): no station",
                    planet.m_135782_(), system.m_46472_().m_135782_());
            return new Search(null, Failure.NO_PLANET_DATA, 0);
        }
        int y = SpaceConfig.stationY();
        if (y < system.m_141937_() + 8 || y + size.m_123342_() > system.m_151558_() - 8) {
            Logistics.LOG.warn("Bons Space Program [logistics]: station_y {} does not fit {} (build height {} to {})", y,
                    system.m_46472_().m_135782_(), system.m_141937_(), system.m_151558_());
            return new Search(null, Failure.STATION_Y, 0);
        }
        double clearance = SpaceConfig.stationClearance();
        int spacing = SpaceConfig.stationSlotSpacing();
        double cx = planets.target().position().f_82479_;
        double cz = planets.target().position().f_82481_;
        double ring = -1;
        for (double r = 50; r <= 20000; r += 25) {
            boolean ok = true;
            for (int k = 0; k < TEST_ANGLES && ok; k++) {
                double a = k * 2 * Math.PI / TEST_ANGLES;
                double px = cx + r * Math.cos(a), pz = cz + r * Math.sin(a);
                BlockPos o = BlockPos.m_274561_(px - size.m_123341_() / 2.0, y, pz - size.m_123343_() / 2.0);
                ok = clearance(planets.all(), o, size) >= clearance;
            }
            if (ok) {
                ring = r;
                break;
            }
        }
        if (ring < 0) {
            Logistics.LOG.warn("Bons Space Program [logistics]: no ring within 20,000 blocks of {} keeps {} blocks from every planet", planet.m_135782_(),
                    (int) clearance);
            return new Search(null, Failure.NO_RING, 0);
        }
        List<StationRecords.Station> ours = StationRecords.get(system).stations();
        List<ChunkPos> theirs = new ArrayList<>();
        for (Set<SpaceStation> set : SpaceStationHandler.getAllSpaceStations(system).values()) {
            for (SpaceStation s : set) {
                theirs.add(s.position());
            }
        }
        int ships = 0;
        for (int band = 0; band < 4; band++) {
            double r = ring + band * spacing * 2.0;
            int slots = Math.max(8, (int) Math.floor(2 * Math.PI * r / spacing));
            for (int k = 0; k < slots; k++) {
                double a = k * 2 * Math.PI / slots;
                ChunkPos c = new ChunkPos(BlockPos.m_274561_(cx + r * Math.cos(a), y, cz + r * Math.sin(a)));
                BlockPos o = origin(c, size, y);
                if (clearance(planets.all(), o, size) < clearance || near(ours, theirs, o, size)) {
                    continue;
                }
                if (shipIn(system, o, size)) {
                    ships++;
                    continue;
                }
                if (!empty(system, o, size)) {
                    continue;
                }
                if (ships > 0) {
                    Logistics.LOG.info("Bons Space Program [logistics]: {} station slot(s) near {} skipped: a ship is parked there", ships, planet.m_135782_());
                }
                return new Search(new Spot(c, o, r), null, ships);
            }
        }
        Logistics.LOG.warn("Bons Space Program [logistics]: every slot on 4 rings around {} (from {} blocks) is taken, built over, too close or has a ship in it ({} with a ship)",
                planet.m_135782_(), (int) ring, ships);
        return new Search(null, Failure.NO_SLOT, ships);
    }

    /** A Valkyrien Skies ship (loaded or not: VS keeps every ship's world box) reaching within SHIP_GAP blocks of the box. */
    private static boolean shipIn(ServerLevel level, BlockPos o, Vec3i size) {
        return VsBridge.anyShipIn(level, new AABB(o.m_123341_() - SHIP_GAP, o.m_123342_() - SHIP_GAP, o.m_123343_() - SHIP_GAP,
                o.m_123341_() + size.m_123341_() + SHIP_GAP, o.m_123342_() + size.m_123342_() + SHIP_GAP, o.m_123343_() + size.m_123343_() + SHIP_GAP));
    }

    /** Least box distance from any corner of the station box to any planet. */
    public static double clearance(List<SpaceShipsBridge.Body> bodies, BlockPos o, Vec3i size) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            double x = o.m_123341_() + ((i & 1) == 0 ? 0 : size.m_123341_());
            double yy = o.m_123342_() + ((i & 2) == 0 ? 0 : size.m_123342_());
            double z = o.m_123343_() + ((i & 4) == 0 ? 0 : size.m_123343_());
            for (SpaceShipsBridge.Body b : bodies) {
                best = Math.min(best, b.distance(x, yy, z));
            }
        }
        return best;
    }

    private static boolean near(List<StationRecords.Station> ours, List<ChunkPos> theirs, BlockPos o, Vec3i size) {
        for (StationRecords.Station s : ours) {
            if (s.near(o, size, STATION_GAP)) {
                return true;
            }
        }
        // Ad Astra's own entries only know a chunk: keep every new box 2 chunks clear of it (its own isInSpaceStation radius)
        for (ChunkPos c : theirs) {
            int minX = c.m_45604_() - 32, maxX = c.m_45604_() + 48, minZ = c.m_45605_() - 32, maxZ = c.m_45605_() + 48;
            if (o.m_123341_() < maxX && o.m_123341_() + size.m_123341_() > minX && o.m_123343_() < maxZ && o.m_123343_() + size.m_123343_() > minZ) {
                return true;
            }
        }
        return false;
    }

    /** Nothing but air in the box (players may have built anywhere in a star system). Loads up to four flat chunks. */
    private static boolean empty(ServerLevel level, BlockPos o, Vec3i size) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = 0; x < size.m_123341_(); x++) {
            for (int z = 0; z < size.m_123343_(); z++) {
                for (int y = 0; y < size.m_123342_(); y++) {
                    p.m_122178_(o.m_123341_() + x, o.m_123342_() + y, o.m_123343_() + z);
                    if (!level.m_8055_(p).m_60795_()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
