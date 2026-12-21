package bons.spaceprogram.logistics.stations;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * This jar's own record of the stations it built in one star system (file bons_space_program_stations in that
 * level's data folder): which planet each belongs to and its exact box. Ad Astra's own store only keeps a chunk and a
 * name per owner; this one is used for free ring slots and for the low landing drop.
 */
public final class StationRecords extends SavedData {
    public static final String FILE = "bons_space_program_stations";

    public record Station(ResourceKey<Level> planet, BlockPos origin, Vec3i size, UUID owner, ChunkPos chunk) {
        public int top() {
            return origin.m_123342_() + size.m_123342_();
        }

        /** True when x/z lies inside the station's footprint widened by margin. */
        public boolean covers(double x, double z, double margin) {
            return x >= origin.m_123341_() - margin && x <= origin.m_123341_() + size.m_123341_() + margin
                    && z >= origin.m_123343_() - margin && z <= origin.m_123343_() + size.m_123343_() + margin;
        }

        /** True when the two boxes come closer than gap blocks on every axis (they overlap once widened by gap). */
        public boolean near(BlockPos o, Vec3i s, int gap) {
            return o.m_123341_() < origin.m_123341_() + size.m_123341_() + gap && origin.m_123341_() < o.m_123341_() + s.m_123341_() + gap
                    && o.m_123342_() < origin.m_123342_() + size.m_123342_() + gap && origin.m_123342_() < o.m_123342_() + s.m_123342_() + gap
                    && o.m_123343_() < origin.m_123343_() + size.m_123343_() + gap && origin.m_123343_() < o.m_123343_() + s.m_123343_() + gap;
        }
    }

    private final List<Station> stations = new ArrayList<>();

    public static StationRecords get(ServerLevel level) {
        return level.m_8895_().m_164861_(StationRecords::load, StationRecords::new, FILE);
    }

    private static StationRecords load(CompoundTag tag) {
        StationRecords out = new StationRecords();
        ListTag list = tag.m_128437_("Stations", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag s = list.m_128728_(i);
            ResourceLocation planet = ResourceLocation.m_135820_(s.m_128461_("Planet"));
            if (planet == null || !s.m_128403_("Owner")) {
                continue;
            }
            out.stations.add(new Station(ResourceKey.m_135785_(Registries.f_256858_, planet), BlockPos.m_122022_(s.m_128454_("Origin")),
                    new Vec3i(s.m_128451_("SizeX"), s.m_128451_("SizeY"), s.m_128451_("SizeZ")), s.m_128342_("Owner"),
                    new ChunkPos(s.m_128454_("Chunk"))));
        }
        return out;
    }

    @Override
    public CompoundTag m_7176_(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Station s : stations) {
            CompoundTag c = new CompoundTag();
            c.m_128359_("Planet", s.planet().m_135782_().toString());
            c.m_128356_("Origin", s.origin().m_121878_());
            c.m_128405_("SizeX", s.size().m_123341_());
            c.m_128405_("SizeY", s.size().m_123342_());
            c.m_128405_("SizeZ", s.size().m_123343_());
            c.m_128362_("Owner", s.owner());
            c.m_128356_("Chunk", s.chunk().m_45588_());
            list.add(c);
        }
        tag.m_128365_("Stations", list);
        return tag;
    }

    public void add(Station station) {
        stations.add(station);
        m_77762_();
    }

    public List<Station> stations() {
        return Collections.unmodifiableList(stations);
    }

    /** The station whose footprint covers x/z, or null. */
    public Station at(double x, double z) {
        for (Station s : stations) {
            if (s.covers(x, z, 1.0)) {
                return s;
            }
        }
        return null;
    }

    public int countFor(UUID owner, ResourceKey<Level> planet) {
        int n = 0;
        for (Station s : stations) {
            if (s.owner().equals(owner) && s.planet().equals(planet)) {
                n++;
            }
        }
        return n;
    }
}
