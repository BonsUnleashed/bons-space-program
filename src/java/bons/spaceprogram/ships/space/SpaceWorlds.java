package bons.spaceprogram.ships.space;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.lointain.cosmos.network.CosmosModVariables;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * What Cosmic Horizons says about the worlds, read from a level's own {@code cosmos_worldvars} (CosmosModVariables
 * .WorldVariables; every level carries the maps of all dimensions). Cosmic Horizons rebuilds those maps on every level
 * load and data-pack reload by ASSIGNING new CompoundTags, so a cached answer is re-read when one of the five source tags
 * is a different object, and at the latest every 10 seconds (in case something edits a map in place). Starlance cached
 * it per level forever, so it went stale after /reload. Server and client threads both read this (per level object).
 */
public final class SpaceWorlds {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final long MAX_AGE_NANOS = 10_000_000_000L;
    private static final Map<Level, Snapshot> CACHE = new WeakHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile Boolean cosmosLoaded;

    private SpaceWorlds() {
    }

    public static boolean cosmosLoaded() {
        Boolean loaded = cosmosLoaded;
        if (loaded == null) {
            ModList mods = ModList.get();
            loaded = mods != null && mods.isLoaded("cosmos");
            cosmosLoaded = loaded;
        }
        return loaded;
    }

    /** {@code level}'s dimension as Cosmic Horizons describes it (never null; empty when Cosmic Horizons is absent). */
    public static WorldInfo of(Level level) {
        if (!cosmosLoaded()) {
            return WorldInfo.empty(level.m_46472_());
        }
        return CosmicData.read(level);
    }

    /** Forget a level (on unload). */
    public static void forget(Level level) {
        synchronized (CACHE) {
            CACHE.remove(level);
        }
    }

    /** Separate class so Cosmic Horizons' classes are only touched when it is installed. */
    private static final class CosmicData {
        static WorldInfo read(Level level) {
            CosmosModVariables.WorldVariables vars = CosmosModVariables.WorldVariables.get(level);
            long now = System.nanoTime();
            Snapshot snap;
            synchronized (CACHE) {
                snap = CACHE.get(level);
            }
            if (snap == null || !snap.matches(vars) || now - snap.madeAt > MAX_AGE_NANOS) {
                snap = new Snapshot(vars.dimension_type, vars.gravity_data, vars.friction_data, vars.atmospheric_collision_data_map,
                        vars.collision_data_map, parse(vars), now);
                synchronized (CACHE) {
                    CACHE.put(level, snap);
                }
            }
            WorldInfo info = snap.worlds.get(level.m_46472_());
            if (info == null) {
                info = WorldInfo.empty(level.m_46472_());
                info.universe = snap.worlds;
            }
            return info;
        }

        private static Map<ResourceKey<Level>, WorldInfo> parse(CosmosModVariables.WorldVariables vars) {
            Set<String> dims = new HashSet<>();
            dims.addAll(vars.dimension_type.m_128431_());
            dims.addAll(vars.gravity_data.m_128431_());
            dims.addAll(vars.friction_data.m_128431_());
            dims.addAll(vars.atmospheric_collision_data_map.m_128431_());
            dims.addAll(vars.collision_data_map.m_128431_());
            Map<ResourceKey<Level>, WorldInfo> worlds = new HashMap<>();
            for (String dim : dims) {
                ResourceKey<Level> key = key(dim);
                if (key == null) {
                    continue;
                }
                String type = vars.dimension_type.m_128461_(dim);
                double gravity = vars.gravity_data.m_128441_(dim) ? vars.gravity_data.m_128459_(dim) : 1.0;
                double friction = vars.friction_data.m_128441_(dim) ? vars.friction_data.m_128459_(dim) : 0.0;
                CompoundTag atmo = vars.atmospheric_collision_data_map.m_128469_(dim);
                ResourceKey<Level> upper = null;
                double atmosphereY = 0.0;
                if (atmo.m_128441_("travel_to")) {
                    upper = key(atmo.m_128461_("travel_to"));
                    atmosphereY = atmo.m_128459_("atmosphere_y");
                }
                List<Planet> planets = new ArrayList<>();
                Set<ResourceKey<Level>> seen = new HashSet<>();
                ListTag list = vars.collision_data_map.m_128437_(dim, 10);
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag c = list.m_128728_(i);
                    String travelTo = c.m_128461_("travel_to");
                    ResourceKey<Level> planetDim = travelTo.isEmpty() ? null : key(travelTo);
                    if (planetDim == null) {
                        warnOnce(dim + "|" + c.m_128461_("object_name"),
                                "Cosmic Horizons planet {} in {} has no travel_to dimension; ships cannot enter it", c.m_128461_("object_name"), dim);
                        continue;
                    }
                    if (!seen.add(planetDim)) {
                        warnOnce(dim + "|dup|" + travelTo, "{} lists two planets leading to {}; the first one is used", dim, travelTo);
                        continue;
                    }
                    planets.add(Planet.of(planetDim, c));
                }
                worlds.put(key, new WorldInfo(key, type, gravity, friction, upper, atmosphereY, List.copyOf(planets)));
            }
            Map<ResourceKey<Level>, WorldInfo> universe = Map.copyOf(worlds);
            for (WorldInfo w : universe.values()) {
                w.universe = universe;
            }
            return universe;
        }
    }

    private static ResourceKey<Level> key(String id) {
        ResourceLocation rl = ResourceLocation.m_135820_(id);
        return rl == null ? null : ResourceKey.m_135785_(Registries.f_256858_, rl);
    }

    private static void warnOnce(String key, String message, Object... args) {
        if (WARNED.add(key)) {
            LOG.warn("Bons Space Program [ships]: " + message, args);
        }
    }

    private record Snapshot(CompoundTag type, CompoundTag gravity, CompoundTag friction, CompoundTag atmo, CompoundTag collision,
                            Map<ResourceKey<Level>, WorldInfo> worlds, long madeAt) {
        boolean matches(CosmosModVariables.WorldVariables v) {
            return type == v.dimension_type && gravity == v.gravity_data && friction == v.friction_data
                    && atmo == v.atmospheric_collision_data_map && collision == v.collision_data_map;
        }
    }
}
