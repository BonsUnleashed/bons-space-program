package bons.spaceprogram.species7;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * A11 f, server half: which of our species live in the land 200-800 blocks around each player, read from the biomes'
 * own spawn lists (Forge biome modifiers applied: the same data the server spawns from), so the client can draw far
 * herds of exactly those species.
 * <ul>
 *   <li>The world is cut into cells of 512 x 512 blocks. A cell holds at most one far herd, decided once from the world
 *       seed and the cell (so every player sees the same herds, and a reload shows them again): 70 % of the cells, the
 *       herd's spot hashed inside the cell, its species a weighted pick among the spawn entries of the biome there whose
 *       species has a far cut-out (Saturn and Neptune: the sky leviathan too), its size the entry's group size (doubled:
 *       a herd seen from afar is a herd), its height the noise surface (ChunkGenerator.getBaseHeight, no chunk is loaded
 *       or generated) or, for flyers, the world's flight band.</li>
 *   <li>Every 40 ticks per player on a living world (Venus, Glacio, Europa's ice, J-1900, the five giants): when the set
 *       of cells within 800 blocks changed, the herds of those cells go to the player (Species7Network.Roster).
 *       Never on the Moon, Mercury, Mars, Pluto, in space or in the overworld.</li>
 * </ul>
 * Cost: a cell is computed once per server run (one biome lookup, at most one getBaseHeight); afterwards only a set
 * comparison every two seconds per player.
 */
public final class HorizonRoster {
    public static final int CELL = 512;
    /** Living worlds: the dimensions whose far land can show life. */
    static final Set<String> LIVING = Set.of("cosmos:venuslands", "cosmos:glacio_lands", "cosmos:europa_lands", "cosmos:j_1900",
            "cosmos:jupiterlands", "cosmos:saturn_lands", "cosmos:uranus_lands", "cosmos:neptune_lands", "cosmos:j_1407blands");
    static final Set<String> GIANTS = Set.of("cosmos:jupiterlands", "cosmos:saturn_lands", "cosmos:uranus_lands", "cosmos:neptune_lands",
            "cosmos:j_1407blands");
    /** Species with a far cut-out, and whether they fly (kind 1). */
    static final Map<String, Integer> FAR = new LinkedHashMap<>();

    static {
        for (String id : new String[]{"cathedral_ray", "jovian_bell", "haze_comb", "spindrift", "glass_harrier", "veilwing", "sky_leviathan"}) {
            FAR.put(Species7.ID + ":" + id, 1);
        }
        for (String id : new String[]{"bastion_maw", "choir_spindle", "thornback", "lode_grazer", "pavement_crawler", "silt_pilgrim"}) {
            FAR.put(Species7.ID + ":" + id, 0);
        }
    }

    private static final Map<String, Species7Network.Herd> CELLS = new LinkedHashMap<>(256, .75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Species7Network.Herd> eldest) {
            return size() > 8192;
        }
    };
    private static final Species7Network.Herd NONE = new Species7Network.Herd(0, 0, 0, 0, 0, "", 0, 0);
    static void reset(){
        CELLS.clear();
        SENT.clear();
    }
    public static void disconnect(){
        received=new Species7Network.Roster("",List.of());
    }
    private static final Map<UUID, String> SENT = new HashMap<>();

    private HorizonRoster() {
    }

    // ------------------------------------------------------------------------------------------------ server

    static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.m_46467_() % 40L != 0L) {
            return;
        }
        String dim = level.m_46472_().m_135782_().toString();
        boolean living = LIVING.contains(dim) && Species7Config.horizonRoster();
        for (ServerPlayer player : level.m_6907_()) {
            if (!living) {
                if (SENT.remove(player.m_20148_()) != null) {
                    Species7Network.send(player, new Species7Network.Roster(dim, List.of()));
                }
                continue;
            }
            int cx = Math.floorDiv((int) Math.floor(player.m_20185_()), CELL);
            int cz = Math.floorDiv((int) Math.floor(player.m_20189_()), CELL);
            String key = dim + "/" + cx + "/" + cz;
            if (key.equals(SENT.get(player.m_20148_()))) {
                continue;
            }
            SENT.put(player.m_20148_(), key);
            List<Species7Network.Herd> herds = new ArrayList<>();
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    Species7Network.Herd h = cell(level, dim, cx + dx, cz + dz);
                    if (h != NONE) {
                        herds.add(h);
                    }
                }
            }
            Species7Network.send(player, new Species7Network.Roster(dim, herds));
        }
    }

    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().m_20148_());
    }

    static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        SENT.remove(event.getEntity().m_20148_());
    }

    /** The far herd of one cell (computed once, then cached), or NONE. */
    public static Species7Network.Herd cell(ServerLevel level, String dim, int cx, int cz) {
        String key = dim + "/" + cx + "/" + cz;
        Species7Network.Herd h = CELLS.get(key);
        if (h == null) {
            h = compute(level, dim, cx, cz);
            CELLS.put(key, h);
        }
        return h;
    }

    private static long mix(long seed, long a, long b, long salt) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L);
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return h;
    }

    private static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    private static Species7Network.Herd compute(ServerLevel level, String dim, int cx, int cz) {
        long seed = level.m_7328_();
        if (unit(mix(seed, cx, cz, 1)) > 0.7) {
            return NONE;
        }
        int x = cx * CELL + 64 + (int) (unit(mix(seed, cx, cz, 2)) * (CELL - 128));
        int z = cz * CELL + 64 + (int) (unit(mix(seed, cx, cz, 3)) * (CELL - 128));
        boolean giant = GIANTS.contains(dim);
        int sampleY = giant ? 212 : 64;
        var biome = level.m_204166_(new BlockPos(x, sampleY, z));         // getBiome: the noise biome, no chunk is loaded
        List<String> ids = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        List<int[]> groups = new ArrayList<>();
        for (MobSpawnSettings.SpawnerData data : biome.m_203334_().m_47518_().m_151798_(MobCategory.CREATURE).m_146338_()) {
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(data.f_48404_);
            if (id == null || !FAR.containsKey(id.toString())) {
                continue;
            }
            ids.add(id.toString());
            weights.add(Math.max(1, data.m_142631_().m_146281_()));
            groups.add(new int[]{data.f_48405_, data.f_48406_});
        }
        if (dim.equals("cosmos:saturn_lands") || dim.equals("cosmos:neptune_lands")) {
            ids.add(Species7.ID + ":sky_leviathan");
            weights.add(2);
            groups.add(new int[]{1, 1});
        }
        if (ids.isEmpty()) {
            return NONE;
        }
        int total = 0;
        for (int w : weights) {
            total += w;
        }
        int pick = (int) (unit(mix(seed, cx, cz, 4)) * total);
        int i = 0;
        while (i < ids.size() - 1 && pick >= weights.get(i)) {
            pick -= weights.get(i);
            i++;
        }
        String species = ids.get(i);
        int[] g = groups.get(i);
        int count = species.endsWith("sky_leviathan") ? 1
                : Math.min(10, 2 * (g[0] + (int) (unit(mix(seed, cx, cz, 5)) * (g[1] - g[0] + 1))));
        count = Math.max(1, count);
        int kind = FAR.get(species);
        double y;
        if (kind == 1 && giant) {
            y = species.endsWith("sky_leviathan") ? 150 + unit(mix(seed, cx, cz, 6)) * 30 : 226 + unit(mix(seed, cx, cz, 6)) * 26;
        } else {
            var source = level.m_7726_();
            int ground = source.m_8481_().m_214096_(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, source.m_214994_());
            y = kind == 1 ? ground + 18 + unit(mix(seed, cx, cz, 6)) * 14 : ground;
        }
        return new Species7Network.Herd(cx, cz, x + .5, y, z + .5, species, count, kind);
    }

    // ------------------------------------------------------------------------------------------------ client storage

    private static volatile Species7Network.Roster received = new Species7Network.Roster("", List.of());

    static void received(Species7Network.Roster roster) {
        received = roster;
    }

    /** The newest roster this client was sent (read by the client renderer). */
    public static Species7Network.Roster roster() {
        return received;
    }
}
