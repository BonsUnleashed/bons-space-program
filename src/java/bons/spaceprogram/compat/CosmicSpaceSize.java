package bons.spaceprogram.compat;

import bons.spaceprogram.worlds.SpaceSize;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.lointain.cosmos.network.CosmosModVariables;
import net.lointain.cosmos.procedures.InitialiseMainRegistryProcedure;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;

/**
 * 2.13.0: Cosmic Horizons' planet data with the positions of this world's {@link SpaceSize}. Cosmic Horizons reads the data
 * packs into each level's {@code datapack} list and then derives everything from it (planet menu, collision, light, sky,
 * arrival points) in one method, InitialiseregistryProcedure; its two callers fill the list anew every time. The list is
 * changed as that method begins. The planetarium projector alone draws its small model straight from the positions, in the
 * scale they come in, so it keeps the original ones: the model on the table does not grow.
 */
public final class CosmicSpaceSize {
    /** Cosmic Horizons fills its lists on the client's thread too when a world is open in this game. */
    private static final Map<ServerLevel, List<JsonObject>> ORIGINAL = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private CosmicSpaceSize() {
    }

    /** Before Cosmic Horizons derives its maps for this level. */
    public static void spread(LevelAccessor world) {
        if (!(world instanceof ServerLevel level)) {
            return;
        }
        double size = SpaceSize.of(level.m_7654_());
        CosmosModVariables.WorldVariables vars = CosmosModVariables.WorldVariables.get(level);
        Gson gson = new Gson();
        List<JsonObject> docs = new ArrayList<>();
        for (int i = 0; i < vars.datapack.size(); i++) {
            JsonObject doc = gson.fromJson(vars.datapack.m_128778_(i), JsonObject.class);
            if (doc == null || doc.has(SpaceSize.MARK)) {
                return;                                        // moved already
            }
            docs.add(doc);
        }
        ORIGINAL.remove(level);
        if (size == 1.0) {
            return;
        }
        ListTag moved = new ListTag();
        for (JsonObject doc : SpaceSize.spread(docs, size)) {
            moved.add(StringTag.m_129297_(gson.toJson(doc)));
        }
        vars.datapack = moved;
        ORIGINAL.put(level, docs);
    }

    /** After it: the projector's own list from the original positions. */
    public static void projector(LevelAccessor world) {
        List<JsonObject> docs = world instanceof ServerLevel level ? ORIGINAL.get(level) : null;
        if (docs == null) {
            return;
        }
        Gson gson = new Gson();
        ListTag list = new ListTag();
        for (JsonObject doc : docs) {
            if (doc.has("local_id") && doc.has("planet_data")) {
                list.add(StringTag.m_129297_(gson.toJson(doc)));
            }
        }
        CosmosModVariables.WorldVariables vars = CosmosModVariables.WorldVariables.get(world);
        vars.projection_list = list;
        vars.syncData(world);
    }

    /** Reads the data packs again for every level (after the size changed). */
    public static void reload(MinecraftServer server) {
        for (ServerLevel level : server.m_129785_()) {
            InitialiseMainRegistryProcedure.execute(level);
        }
    }
}
