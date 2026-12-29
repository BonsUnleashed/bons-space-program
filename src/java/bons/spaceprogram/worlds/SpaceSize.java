package bons.spaceprogram.worlds;

import bons.spaceprogram.BonsSpaceProgram;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * 2.13.0 (the owner 2026-12-25: "double the size of space", 2026-12-27: double it again, so 4 for new worlds since 2.14.0):
 * how far apart the bodies of Cosmic Horizons' star systems stand.
 * Size 2 = every sun, planet and moon at twice its distance from the middle of its system; the bodies themselves, their
 * rings and their heights stay as they are. Cosmic Horizons reads all of it from the data packs' cosmos/cosmic_data files,
 * so the numbers are changed on the way in ({@code CosmicSpaceSizeMixin}, MeteorFields' keep-out zones, the observatory)
 * and everything after that, travel, arrival, light, collision, the client's sky, follows by itself.
 *
 * <p>A point close to a body (where a rocket or a ship arrives, a parked ship) keeps its place beside that body; any other
 * point (a system's arrival point out in the open) moves out like a body does.
 *
 * <p>The size belongs to the world, not to the config: a new world takes [worlds] space_size, a world that already has
 * chunks in a star system keeps size 1 until an operator changes it (/spaceprogram worlds space_size), because ships and
 * stations stand beside the planets as they are.
 */
public final class SpaceSize extends SavedData {
    static final String FILE = "bons_space_program_space_size";
    /** Marks a cosmic_data document whose positions are the moved ones already. */
    public static final String MARK = "bons_space_program_space_size";
    static final List<String> SYSTEMS = List.of("solar_system", "alpha_system", "b_1400_centauri", "gaia_bh_1");
    /** Within a body's radius + this many blocks (horizontally) a point belongs to the body. */
    private static final double NEAR = 2500.0;
    /** The running server's size, NaN while none is loaded. */
    private static volatile double current = Double.NaN;

    private double size;
    /** Players who were away in a star system when the size changed: {Dimension, X, Z on disk, ToX, ToZ}, until they come back. */
    private final Map<UUID, CompoundTag> away = new HashMap<>();

    private SpaceSize(double size) {
        this.size = size;
    }

    private static SpaceSize load(CompoundTag tag) {
        double size = tag.m_128459_("Size");
        SpaceSize out = new SpaceSize(size >= 1.0 ? size : 1.0);
        CompoundTag all = tag.m_128469_("Away");
        for (String key : all.m_128431_()) {
            try {
                out.away.put(UUID.fromString(key), all.m_128469_(key));
            } catch (IllegalArgumentException notAPlayer) {
                // not a player id: ignored
            }
        }
        return out;
    }

    @Override
    public CompoundTag m_7176_(CompoundTag tag) {
        tag.m_128347_("Size", size);
        CompoundTag all = new CompoundTag();
        away.forEach((id, place) -> all.m_128365_(id.toString(), place));
        tag.m_128365_("Away", all);
        return tag;
    }

    /** The running server's space size (any thread); 1 before its first level is loaded. */
    public static double now() {
        double c = current;
        return Double.isNaN(c) ? 1.0 : c;
    }

    /** The server's space size, read or decided when its first level loads (server thread). */
    public static double of(MinecraftServer server) {
        double c = current;
        if (!Double.isNaN(c)) {
            return c;
        }
        ServerLevel overworld = server.m_129880_(Level.f_46428_);
        if (overworld == null) {
            return 1.0;
        }
        SpaceSize data = overworld.m_8895_().m_164858_(SpaceSize::load, FILE);
        if (data == null) {
            boolean old = hasSpace(server);
            data = new SpaceSize(old ? 1.0 : WorldsConfig.spaceSize());
            data.m_77762_();
            overworld.m_8895_().m_164855_(FILE, data);
            BonsSpaceProgram.LOG.info(old && WorldsConfig.spaceSize() != 1.0
                    ? "Bons Space Program [worlds]: this world has been to space before, its planets stay where they are (space size 1; "
                            + "/spaceprogram worlds space_size changes it)"
                    : "Bons Space Program [worlds]: space size {} for this new world", data.size);
        } else {
            BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: space size {}", data.size);
        }
        current = data.size;
        return data.size;
    }

    static void set(MinecraftServer server, double size, Map<UUID, CompoundTag> away) {
        of(server);
        SpaceSize data = new SpaceSize(size);
        data.away.putAll(away);
        data.m_77762_();
        server.m_129880_(Level.f_46428_).m_8895_().m_164855_(FILE, data);
        current = size;
    }

    static Map<UUID, CompoundTag> away(MinecraftServer server) {
        of(server);
        SpaceSize data = server.m_129880_(Level.f_46428_).m_8895_().m_164858_(SpaceSize::load, FILE);
        return data == null ? Map.of() : Map.copyOf(data.away);
    }

    /** A player who was away in space when the size changed comes back beside the same planet (aboard a ship: CrewReturn's work). */
    static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.m_9236_() instanceof ServerLevel level)) {
            return;
        }
        of(level.m_7654_());
        SpaceSize data = level.m_7654_().m_129880_(Level.f_46428_).m_8895_().m_164858_(SpaceSize::load, FILE);
        CompoundTag place = data == null ? null : data.away.remove(player.m_20148_());
        if (place == null) {
            return;
        }
        data.m_77762_();
        if (level.m_46472_().m_135782_().toString().equals(place.m_128461_("Dimension"))
                && Math.hypot(player.m_20185_() - place.m_128459_("X"), player.m_20189_() - place.m_128459_("Z")) < 64.0) {
            // 2.14.0 (W6): with the horse, boat or rover they sat on
            bons.spaceprogram.ships.space.CrewReturn.carry(player, level, place.m_128459_("ToX"), player.m_20186_(), place.m_128459_("ToZ"), player.m_146908_());
            BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: {} was in space when its size changed and is back beside the same planet",
                    player.m_7755_().getString());
        }
    }

    static void forget() {
        current = Double.NaN;
    }

    /** Whether anything of a star system has ever been saved in this world. */
    private static boolean hasSpace(MinecraftServer server) {
        Path root = server.m_129843_(LevelResource.f_78182_);
        for (String system : SYSTEMS) {
            Path region = root.resolve("dimensions").resolve("cosmos").resolve(system).resolve("region");
            if (Files.isDirectory(region)) {
                try (Stream<Path> files = Files.list(region)) {
                    if (files.anyMatch(f -> f.getFileName().toString().endsWith(".mca"))) {
                        return true;
                    }
                } catch (IOException e) {
                    return true;                          // cannot tell: leave the planets where they are
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- moving positions

    /** A body as the data packs have it (size 1). */
    record Body(double x, double z, double radius) {
    }

    /** Every star system's bodies, by dimension id. */
    static Map<String, List<Body>> bodies(Collection<JsonObject> docs) {
        Map<String, List<Body>> out = new HashMap<>();
        for (JsonObject doc : docs) {
            JsonObject planets = object(doc, "planet_data");
            if (planets == null || !doc.has("attached_dimention_id")) {
                continue;
            }
            List<Body> list = out.computeIfAbsent(doc.get("attached_dimention_id").getAsString(), k -> new ArrayList<>());
            for (Map.Entry<String, JsonElement> e : planets.entrySet()) {
                if (e.getValue().isJsonObject()) {
                    JsonObject b = e.getValue().getAsJsonObject();
                    if (number(b, "x") && number(b, "z")) {
                        list.add(new Body(b.get("x").getAsDouble(), b.get("z").getAsDouble(), number(b, "scale") ? b.get("scale").getAsDouble() / 2.0 : 0.0));
                    }
                }
            }
        }
        return out;
    }

    /** Horizontal distance from a point to the nearest body's edge at this size (endless without bodies). */
    static double gap(List<Body> bodies, double x, double z, double size) {
        double best = Double.MAX_VALUE;
        for (Body b : bodies) {
            best = Math.min(best, Math.hypot(x - b.x() * size, z - b.z() * size) - b.radius());
        }
        return best;
    }

    /** Where a point of one star system goes when its size changes: {x, z}. */
    static double[] moved(List<Body> bodies, double x, double z, double from, double to) {
        Body near = null;
        double best = Double.MAX_VALUE;
        for (Body b : bodies == null ? List.<Body>of() : bodies) {
            double gap = Math.hypot(x - b.x() * from, z - b.z() * from) - b.radius();
            // 2.14.0 (W5): shrinking, a point farther out than NEAR came to lie inside a large star (its distance shrinks, the star
            // does not): whatever would end up closer than NEAR shrunk belongs to the body too
            if (gap <= NEAR + Math.max(0.0, b.radius() * (from / to - 1.0)) && gap < best) {
                best = gap;
                near = b;
            }
        }
        return near == null ? new double[]{x * to / from, z * to / from}
                : new double[]{x + near.x() * (to - from), z + near.z() * (to - from)};
    }

    /** The cosmic_data documents (as in the data packs) with every position moved; the originals are left alone. */
    public static List<JsonObject> spread(Collection<JsonObject> docs, double size) {
        Map<String, List<Body>> bodies = bodies(docs);
        List<JsonObject> out = new ArrayList<>(docs.size());
        for (JsonObject doc : docs) {
            out.add(size == 1.0 ? doc : spread(doc.deepCopy(), bodies, size));
        }
        return out;
    }

    private static JsonObject spread(JsonObject doc, Map<String, List<Body>> bodies, double size) {
        doc.addProperty(MARK, size);
        JsonObject planets = object(doc, "planet_data");
        if (planets != null) {
            for (Map.Entry<String, JsonElement> e : planets.entrySet()) {
                if (e.getValue().isJsonObject() && number(e.getValue().getAsJsonObject(), "x") && number(e.getValue().getAsJsonObject(), "z")) {
                    JsonObject b = e.getValue().getAsJsonObject();
                    b.addProperty("x", b.get("x").getAsDouble() * size);
                    b.addProperty("z", b.get("z").getAsDouble() * size);
                }
            }
        }
        JsonObject pages = object(doc, "gui_data");
        if (pages != null) {
            for (Map.Entry<String, JsonElement> e : pages.entrySet()) {
                if (!e.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject page = e.getValue().getAsJsonObject();
                List<Body> here = page.has("travel_dimension") ? bodies.get(page.get("travel_dimension").getAsString()) : null;
                point(page, "origin_x", "origin_z", here, size);
                JsonObject objects = object(page, "object_data");
                if (objects != null) {
                    for (Map.Entry<String, JsonElement> o : objects.entrySet()) {
                        if (o.getValue().isJsonObject()) {
                            point(o.getValue().getAsJsonObject(), "travel_x", "travel_z", here, size);
                        }
                    }
                }
            }
        }
        JsonObject world = object(doc, "dimensional_data");
        JsonObject up = world == null ? null : object(world, "atmospheric_data");
        if (up != null && up.has("travel_to")) {               // where one comes out above this planet
            point(up, "origin_x", "origin_z", bodies.get(up.get("travel_to").getAsString()), size);
        }
        return doc;
    }

    private static void point(JsonObject o, String x, String z, List<Body> bodies, double size) {
        if (number(o, x) && number(o, z)) {
            double[] to = moved(bodies, o.get(x).getAsDouble(), o.get(z).getAsDouble(), 1.0, size);
            o.addProperty(x, to[0]);
            o.addProperty(z, to[1]);
        }
    }

    private static JsonObject object(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : null;
    }

    private static boolean number(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber();
    }
}
