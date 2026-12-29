package bons.spaceprogram.worlds;

import bons.spaceprogram.BonsSpaceProgram;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 2.6.0 (space sweep 4, C3; the owner "Go ahead and do it all!"): sparse meteor fields in Cosmic Horizons' four star systems
 * (cosmos:solar_system, alpha_system, b_1400_centauri, gaia_bh_1), a mining destination for ships, no life.
 *
 * <p>Space runs the vanilla flat generator with features off; its {@code "structure_overrides": ""} does not decode, so
 * every structure set whose biomes include cosmos:space may place there. A field is therefore a structure
 * (worldgen/structure/meteor_field.json, set meteor_fields, biome tag has_structure/meteor_field = cosmos:space): no
 * dimension file is overridden and no other mod's feature is switched on (30 overworld features leak into cosmos:space
 * through forge:any, KNOWLEDGE 2026-10-21; with features off they stay inert). /locate finds fields.
 *
 * <p>Where: one field per placement cell (data spacing 96 x Structurify's global 1.33 = about 128 chunks), never within
 * KEEP-OUT of a body (its radius, or its largest ring, + BODY_MARGIN; stars and other bodies without collision +
 * STAR_MARGIN) or of a system's arrival point (gui_data origin, ARRIVAL_KEEP_OUT: Gaia's observatory stands 64-208
 * blocks from it), read from the data packs' cosmos/cosmic_data files at every data reload (thread-safe snapshot).
 * BODY_MARGIN covers ship capture (128), the approach hint (256), the arrival point (radius + 120) and the four station
 * rings (planet clearance 300 + 3 x 128). Rocks stay at y 102-608: Valkyrien Skies only collides ships with blocks
 * between y -496 and 751 in the star systems (vs_real_height_range).
 *
 * <p>2.13.0: the zones are those of this world's space size ({@link SpaceSize}); the fields are as dense as before.
 *
 * <p>Distant Horizons generates nothing in the star systems in this pack (compat dh_no_distant_generation_in; since
 * 2026-10-30 it may draw there, dh_no_rendering_in = []), so fields are seen at the normal render distance; the action bar hint
 * ([worlds] meteor_field_hint_range) tells a player the kind and distance of the nearest field.
 */
public final class MeteorFields {
    public static final ResourceLocation FIELD_ID = new ResourceLocation(BonsSpaceProgram.MOD_ID, "meteor_field");
    static final ResourceKey<Structure> FIELD_KEY = ResourceKey.m_135785_(Registries.f_256944_, FIELD_ID);
    /** Field radius cap: every rock box must stay within the 8 chunks around the start chunk that references reach. */
    static final int MAX_RADIUS = 96;
    static final double BODY_MARGIN = 1500.0;
    static final double STAR_MARGIN = 1000.0;
    static final double ARRIVAL_KEEP_OUT = 1024.0;

    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.f_256938_, BonsSpaceProgram.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.f_256786_, BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<StructureType<MeteorFieldStructure>> FIELD =
            TYPES.register("meteor_field", () -> () -> MeteorFieldStructure.CODEC);
    public static final RegistryObject<StructurePieceType> ROCK =
            PIECES.register("meteor_rock", () -> (StructurePieceType.ContextlessType) MeteorRockPiece::new);

    /** A keep-out sphere; {@code what} names it for the operator command and the rig. */
    record Sphere(double x, double y, double z, double r, String what) {
    }

    /** One field as planned from the world seed and its start chunk; MeteorFieldStructure places exactly this. */
    record Plan(int x, int y, int z, int radius, MeteorRocks.Kind kind, List<MeteorRocks.Rock> rocks, int reach, int reachY) {
    }

    /** The cosmic_data documents as the data packs have them (2.13.0). */
    private static volatile Map<ResourceLocation, JsonObject> cosmicData = Map.of();
    private static volatile Zones keepOut;

    /** 2.13.0: the keep-out spheres of one reading of the data packs at one space size. */
    private record Zones(Map<ResourceLocation, JsonObject> from, double size, Map<ResourceLocation, List<Sphere>> spheres) {
    }
    private static volatile Map<ChunkGenerator, ResourceKey<Level>> dimensions = new IdentityHashMap<>();
    private static final Object LOCK = new Object();
    private static final Map<ServerLevel, Optional<Source>> SOURCES = new ConcurrentHashMap<>();
    private static final Map<ServerPlayer, Hint> HINTS = new WeakHashMap<>();
    private static final AtomicLong STARTS = new AtomicLong();
    private static final AtomicLong REFUSED = new AtomicLong();
    private static final AtomicLong PASSES = new AtomicLong();
    private static final AtomicLong BLOCKS = new AtomicLong();
    private static final AtomicLong NANOS = new AtomicLong();

    private MeteorFields() {
    }

    public static void init(IEventBus mod) {
        TYPES.register(mod);
        PIECES.register(mod);
        MinecraftForge.EVENT_BUS.addListener(MeteorFields::addReloadListener);
        MinecraftForge.EVENT_BUS.addListener(MeteorFields::levelLoaded);
        MinecraftForge.EVENT_BUS.addListener(MeteorFields::serverTick);
        MinecraftForge.EVENT_BUS.addListener(MeteorFields::serverStopped);
    }

    // ---------------------------------------------------------------- the plan (deterministic, no world access)

    static Plan plan(long seed, int chunkX, int chunkZ, MeteorFieldStructure.Params p) {
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.m_190068_(seed, chunkX, chunkZ);   // = Structure.GenerationContext's own random for this start chunk
        int x = (chunkX << 4) + r.m_188503_(16);
        int z = (chunkZ << 4) + r.m_188503_(16);
        int y = p.yMin() + r.m_188503_(p.yMax() - p.yMin() + 1);
        int radius = Math.min(MAX_RADIUS, p.radiusMin() + r.m_188503_(p.radiusMax() - p.radiusMin() + 1));
        MeteorRocks.Kind kind = MeteorRocks.Kind.MAIN[r.m_188503_(MeteorRocks.Kind.MAIN.length)];
        int count = p.rocksMin() + r.m_188503_(p.rocksMax() - p.rocksMin() + 1);
        int vertical = Math.max(8, radius / 3);
        List<MeteorRocks.Rock> rocks = new ArrayList<>(count);
        rocks.add(new MeteorRocks.Rock(x, y, z, 6.0F + r.m_188501_() * 3.0F, kind, r.m_188505_()));   // the heart
        for (int attempt = 0; rocks.size() < count && attempt < count * 8; attempt++) {
            double angle = r.m_188500_() * Math.PI * 2.0;
            double dist = radius * Math.sqrt(0.04 + 0.96 * r.m_188500_());
            double dy = Math.max(-1.0, Math.min(1.0, r.m_188583_() * 0.45)) * vertical;
            float size = rockSize(r);
            MeteorRocks.Kind k = r.m_188501_() < 0.65F ? kind : MeteorRocks.Kind.IRON;
            long rockSeed = r.m_188505_();   // every value drawn before the overlap test: the sequence never depends on it
            int rx = x + (int) Math.round(Math.cos(angle) * dist);
            int rz = z + (int) Math.round(Math.sin(angle) * dist);
            int ry = y + (int) Math.round(dy);
            if (clear(rocks, rx, ry, rz, size)) {
                rocks.add(new MeteorRocks.Rock(rx, ry, rz, size, k, rockSeed));
            }
        }
        return new Plan(x, y, z, radius, kind, Collections.unmodifiableList(rocks), radius + 16, vertical + 16);
    }

    private static float rockSize(RandomSource r) {
        float u = r.m_188501_();
        float v = r.m_188501_();
        if (u < 0.55F) {
            return 2.0F + v * 1.5F;
        }
        return u < 0.88F ? 3.5F + v * 2.0F : 5.5F + v * 2.0F;
    }

    private static boolean clear(List<MeteorRocks.Rock> rocks, int x, int y, int z, float size) {
        for (MeteorRocks.Rock o : rocks) {
            double dx = x - o.x(), dy = y - o.y(), dz = z - o.z();
            double min = (size + o.radius()) * 1.1 + 1.0;
            if (dx * dx + dy * dy + dz * dz < min * min) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- keep-out zones (cosmic_data, every data reload)

    /** True where no field may be: inside a keep-out zone, or in a world Cosmic Horizons' data does not describe. */
    public static boolean blocked(ResourceLocation dimension, double x, double y, double z, double reach) {
        return blockedBy(dimension, x, y, z, reach) != null;
    }

    /** The keep-out zone a field there would touch ("no cosmic_data" for an unknown world), or null when it is clear. */
    static String blockedBy(ResourceLocation dimension, double x, double y, double z, double reach) {
        List<Sphere> zones = zones().get(dimension);
        if (zones == null) {
            return "no cosmic_data for " + dimension;
        }
        for (Sphere s : zones) {
            double dx = x - s.x(), dy = y - s.y(), dz = z - s.z();
            double r = s.r() + reach;
            if (dx * dx + dy * dy + dz * dz < r * r) {
                return s.what();
            }
        }
        return null;
    }

    /** Every cosmic_data document as the data packs have it: its positions are those of space size 1. */
    static List<JsonObject> cosmicData() {
        return List.copyOf(cosmicData.values());
    }

    /** The keep-out spheres at this world's space size ({@link SpaceSize}): worked out again when either changes. */
    private static Map<ResourceLocation, List<Sphere>> zones() {
        Map<ResourceLocation, JsonObject> data = cosmicData;
        double size = SpaceSize.now();
        Zones zones = keepOut;
        if (zones == null || zones.from() != data || zones.size() != size) {
            List<ResourceLocation> files = new ArrayList<>(data.keySet());
            List<JsonObject> docs = new ArrayList<>();
            files.forEach(f -> docs.add(data.get(f)));
            List<JsonObject> spread = SpaceSize.spread(docs, size);
            Map<ResourceLocation, List<Sphere>> out = new HashMap<>();
            for (int i = 0; i < files.size(); i++) {
                try {
                    KeepOutLoader.read(spread.get(i), out, files.get(i));
                } catch (RuntimeException ex) {
                    BonsSpaceProgram.LOG.warn("Bons Space Program [worlds]: could not read {} for the meteor field keep-out zones: {}", files.get(i), ex.toString());
                }
            }
            Map<ResourceLocation, List<Sphere>> frozen = new HashMap<>();
            out.forEach((k, v) -> frozen.put(k, List.copyOf(v)));
            zones = new Zones(data, size, Map.copyOf(frozen));
            keepOut = zones;
        }
        return zones.spheres();
    }

    static void addReloadListener(AddReloadListenerEvent event) {
        event.addListener(new KeepOutLoader());
    }

    /** Reads every cosmos/cosmic_data file (the top data pack's version); {@link #zones()} makes the keep-out spheres of them. */
    static final class KeepOutLoader extends SimplePreparableReloadListener<Map<ResourceLocation, JsonObject>> {
        @Override
        protected Map<ResourceLocation, JsonObject> m_5944_(ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, JsonObject> out = new java.util.TreeMap<>();
            for (Map.Entry<ResourceLocation, Resource> e : manager.m_214159_("cosmic_data", id -> id.m_135815_().endsWith(".json")).entrySet()) {
                if (!"cosmos".equals(e.getKey().m_135827_())) {
                    continue;
                }
                try (Reader reader = e.getValue().m_215508_()) {
                    out.put(e.getKey(), JsonParser.parseReader(reader).getAsJsonObject());
                } catch (Exception ex) {
                    BonsSpaceProgram.LOG.warn("Bons Space Program [worlds]: could not read {} for the meteor field keep-out zones: {}", e.getKey(), ex.toString());
                }
            }
            return Collections.unmodifiableMap(out);
        }

        @Override
        protected void m_5787_(Map<ResourceLocation, JsonObject> data, ResourceManager manager, ProfilerFiller profiler) {
            cosmicData = data;
            SOURCES.clear();
            Map<ResourceLocation, List<Sphere>> zones = zones();
            int spheres = zones.values().stream().mapToInt(List::size).sum();
            BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: meteor field keep-out zones: {} in {} worlds", spheres, zones.size());
        }

        private static void read(JsonObject root, Map<ResourceLocation, List<Sphere>> out, ResourceLocation file) {
            if (root.has("attached_dimention_id") && root.has("planet_data")) {
                ResourceLocation dim = ResourceLocation.m_135820_(root.get("attached_dimention_id").getAsString());
                if (dim != null) {
                    List<Sphere> list = out.computeIfAbsent(dim, k -> new ArrayList<>());
                    for (Map.Entry<String, JsonElement> o : root.getAsJsonObject("planet_data").entrySet()) {
                        if (!o.getValue().isJsonObject()) {
                            continue;
                        }
                        JsonObject b = o.getValue().getAsJsonObject();
                        if (!b.has("x") || !b.has("y") || !b.has("z")) {
                            continue;
                        }
                        double radius = b.has("scale") ? b.get("scale").getAsDouble() / 2.0 : 0.0;
                        if (b.has("ring_data") && b.get("ring_data").isJsonObject()) {
                            for (Map.Entry<String, JsonElement> ring : b.getAsJsonObject("ring_data").entrySet()) {
                                if (ring.getValue().isJsonObject() && ring.getValue().getAsJsonObject().has("radius")) {
                                    radius = Math.max(radius, ring.getValue().getAsJsonObject().get("radius").getAsDouble());
                                }
                            }
                        }
                        boolean collides = b.has("collision") && b.get("collision").getAsBoolean();
                        list.add(new Sphere(b.get("x").getAsDouble(), b.get("y").getAsDouble(), b.get("z").getAsDouble(),
                                radius + (collides ? BODY_MARGIN : STAR_MARGIN), o.getKey()));
                    }
                }
            }
            if (root.has("gui_data") && root.get("gui_data").isJsonObject()) {
                for (Map.Entry<String, JsonElement> g : root.getAsJsonObject("gui_data").entrySet()) {
                    if (!g.getValue().isJsonObject()) {
                        continue;
                    }
                    JsonObject sys = g.getValue().getAsJsonObject();
                    if (!sys.has("travel_dimension") || !sys.has("origin_x") || !sys.has("origin_y") || !sys.has("origin_z")) {
                        continue;
                    }
                    ResourceLocation dim = ResourceLocation.m_135820_(sys.get("travel_dimension").getAsString());
                    if (dim != null) {
                        out.computeIfAbsent(dim, k -> new ArrayList<>()).add(new Sphere(sys.get("origin_x").getAsDouble(),
                                sys.get("origin_y").getAsDouble(), sys.get("origin_z").getAsDouble(), ARRIVAL_KEEP_OUT,
                                "arrival point (" + file.m_135815_() + ")"));
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- which world a structure start is in

    /** The dimension whose chunk generator this is (recorded when its level loads), or null. */
    public static ResourceKey<Level> dimensionOf(ChunkGenerator generator) {
        return dimensions.get(generator);
    }

    static void levelLoaded(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            SpaceSize.of(level.m_7654_());                      // 2.13.0: known before anything is generated in space
            synchronized (LOCK) {
                IdentityHashMap<ChunkGenerator, ResourceKey<Level>> map = new IdentityHashMap<>(dimensions);
                map.put(level.m_7726_().m_8481_(), level.m_46472_());
                dimensions = map;
            }
        }
    }

    // ---------------------------------------------------------------- finding planned fields without generating them

    /** The meteor field placement of a level (null where fields cannot generate: not a star system). */
    record Source(RandomSpreadStructurePlacement placement, ChunkGeneratorStructureState state, MeteorFieldStructure structure, long seed) {
    }

    static Source source(ServerLevel level) {
        return SOURCES.computeIfAbsent(level, l -> {
            Optional<Holder.Reference<Structure>> holder = l.m_9598_().m_175515_(Registries.f_256944_).m_203636_(FIELD_KEY);
            if (holder.isEmpty() || !(holder.get().m_203334_() instanceof MeteorFieldStructure structure)) {
                return Optional.empty();
            }
            ChunkGeneratorStructureState state = l.m_7726_().m_255415_();
            for (StructurePlacement p : state.m_255260_(holder.get())) {
                if (p instanceof RandomSpreadStructurePlacement spread) {
                    return Optional.of(new Source(spread, state, structure, state.m_254887_()));
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    /** A planned field and whether a keep-out zone refuses it (null = it generates). */
    record Found(Plan plan, String refusedBy, double distance) {
    }

    /** Every planned field whose centre lies within {@code range} blocks (horizontally) of x/z, nearest first. */
    static List<Found> around(ServerLevel level, double x, double y, double z, double range) {
        Source src = source(level);
        if (src == null) {
            return List.of();
        }
        int spacing = Math.max(1, src.placement().m_205003_());
        int pcx = (int) Math.floor(x) >> 4;
        int pcz = (int) Math.floor(z) >> 4;
        int k = (int) Math.ceil(range / (16.0 * spacing)) + 1;
        int rx0 = Math.floorDiv(pcx, spacing);
        int rz0 = Math.floorDiv(pcz, spacing);
        ResourceLocation dim = level.m_46472_().m_135782_();
        List<Found> out = new ArrayList<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int dx = -k; dx <= k; dx++) {
            for (int dz = -k; dz <= k; dz++) {
                ChunkPos start = src.placement().m_227008_(src.seed(), (rx0 + dx) * spacing, (rz0 + dz) * spacing);
                if (!seen.add(start.m_45588_()) || !src.placement().m_255071_(src.state(), start.f_45578_, start.f_45579_)) {
                    continue;
                }
                Plan plan = plan(src.seed(), start.f_45578_, start.f_45579_, src.structure().params());
                double hx = plan.x() - x, hz = plan.z() - z;
                if (hx * hx + hz * hz > range * range) {
                    continue;
                }
                double dy = plan.y() - y;
                String refused = !WorldsConfig.meteorFields() ? "[worlds] meteor_fields = false"
                        : blockedBy(dim, plan.x(), plan.y(), plan.z(), plan.reach());
                out.add(new Found(plan, refused, Math.sqrt(hx * hx + dy * dy + hz * hz)));
            }
        }
        out.sort((a, b) -> Double.compare(a.distance(), b.distance()));
        return out;
    }

    /** The fields that generate within {@code range} blocks (horizontally), as {x, y, z, radius over all}: what a ship flies round. */
    public static List<double[]> rocks(ServerLevel level, double x, double y, double z, double range) {
        List<double[]> out = new ArrayList<>();
        for (Found f : around(level, x, y, z, range)) {
            if (f.refusedBy() == null) {
                out.add(new double[] {f.plan().x(), f.plan().y(), f.plan().z(), f.plan().reach()});
            }
        }
        return out;
    }

    /**
     * 2.11.0: the height nearest to {@code y} at which something of this half width and half height is clear of every
     * planned field at x/z (a wonder keeps its place and moves up or down; the fields never move).
     */
    public static int clearHeight(ServerLevel level, int x, int y, int z, int half, int halfHeight) {
        int best = y;
        for (int pass = 0; pass < 3; pass++) {
            boolean moved = false;
            for (Found f : around(level, x, best, z, MAX_RADIUS + 16 + half * 1.5)) {
                if (f.refusedBy() != null) {
                    continue;
                }
                int need = f.plan().reachY() + halfHeight + 8;
                if (Math.abs(best - f.plan().y()) < need) {
                    int down = f.plan().y() - need;
                    int up = f.plan().y() + need;
                    best = down >= 130 && (best <= f.plan().y() || up > 620) ? down : up;
                    moved = true;
                }
            }
            if (!moved) {
                break;
            }
        }
        return best;
    }

    /**
     * enable_empty_space_chunk (off in this pack): may a field's rock reach this chunk? Any planned start within 8 chunks
     * (the structure reference reach) counts, refused or not, so such chunks stay real chunks and keep their rocks.
     */
    public static boolean mayTouch(Level level, int chunkX, int chunkZ) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        Source src = source(server);
        if (src == null) {
            return false;
        }
        int spacing = Math.max(1, src.placement().m_205003_());
        for (int rx = Math.floorDiv(chunkX - 8, spacing); rx <= Math.floorDiv(chunkX + 8, spacing); rx++) {
            for (int rz = Math.floorDiv(chunkZ - 8, spacing); rz <= Math.floorDiv(chunkZ + 8, spacing); rz++) {
                ChunkPos start = src.placement().m_227008_(src.seed(), rx * spacing, rz * spacing);
                if (Math.abs(start.f_45578_ - chunkX) <= 8 && Math.abs(start.f_45579_ - chunkZ) <= 8) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- the action bar hint

    static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().m_129921_() % 20 != 7) {
            return;
        }
        int range = WorldsConfig.meteorFields() ? WorldsConfig.meteorHintRange() : 0;
        if (range <= 0) {
            HINTS.clear();
        }
        for (ServerLevel level : event.getServer().m_129785_()) {
            if (level.m_6907_().isEmpty() || source(level) == null) {
                continue;
            }
            for (ServerPlayer player : level.m_6907_()) {
                if (player.m_5833_()) {
                    continue;
                }
                Found near = null;
                for (Found f : range <= 0 ? List.<Found>of()
                        : around(level, player.m_20185_(), player.m_20186_(), player.m_20189_(), range)) {
                    if (f.refusedBy() == null) {
                        near = f;
                        break;
                    }
                }
                // 2.11.0: one voice on the action bar; a wonder adrift speaks when it is the nearer of the two
                if (bons.spaceprogram.wonders.WonderEcho.speaks(player, level, near == null ? Double.MAX_VALUE : near.distance(),
                        event.getServer().m_129921_())) {
                    HINTS.remove(player);
                    continue;
                }
                hint(player, near, range, event.getServer().m_129921_());
            }
        }
    }

    /**
     * Like the planet approach hint (ShipTravel.sendHints): a new text at once, the same text again only every
     * HINT_REFRESH ticks so it does not fade, and inside the field once only, so other action bar readouts (a wrench, the
     * boots) are not overwritten every second.
     */
    private static void hint(ServerPlayer player, Found near, int range, long now) {
        if (near == null || near.distance() > range) {
            HINTS.remove(player);
            return;
        }
        Component kind = Component.m_237115_("text.bons_space_program.worlds.meteor_kind." + near.plan().kind().id);
        String field = near.plan().x() + "|" + near.plan().z();
        Hint last = HINTS.get(player);
        double edge = near.distance() - near.plan().radius();
        if (edge <= 0.0) {
            if (last == null || !last.text().equals("inside|" + field)) {   // once on arrival, then quiet while the player mines
                HINTS.put(player, new Hint("inside|" + field, now));
                player.m_5661_(Component.m_237110_("text.bons_space_program.worlds.meteor_field_inside", new Object[] {kind})
                        .m_130940_(ChatFormatting.GRAY), true);
            }
            return;
        }
        String metres = String.valueOf(Math.max(10, Math.round(edge / 10.0) * 10));
        String text = "near|" + field + "|" + metres;
        if (last != null && last.text().equals(text) && now - last.tick() < HINT_REFRESH) {
            return;
        }
        if (last == null || !last.text().startsWith("near|" + field + "|")) {   // debug.log only, once per field approached
            BonsSpaceProgram.LOG.debug("Bons Space Program [worlds]: meteor field hint to {}: {} field at {} {} {}, {} m",
                    player.m_7755_().getString(), near.plan().kind().id, near.plan().x(), near.plan().y(), near.plan().z(), metres);
        }
        HINTS.put(player, new Hint(text, now));
        player.m_5661_(Component.m_237110_("text.bons_space_program.worlds.meteor_field", new Object[] {kind, metres})
                .m_130940_(ChatFormatting.GRAY), true);
    }

    private record Hint(String text, long tick) {
    }

    /** An unchanged hint is sent again after this many ticks (the action bar shows a text for 60 ticks). */
    private static final int HINT_REFRESH = 50;

    // ---------------------------------------------------------------- what generation cost (rig evidence, operator command)

    static void started() {
        STARTS.incrementAndGet();
    }

    static void refused() {
        REFUSED.incrementAndGet();
    }

    static void counted(int blocks, long nanos) {
        PASSES.incrementAndGet();
        BLOCKS.addAndGet(blocks);
        NANOS.addAndGet(nanos);
    }

    static String stats() {
        long passes = PASSES.get();
        return "meteor fields this run: " + STARTS.get() + " field starts, " + REFUSED.get() + " refused (keep-out or off), " + passes
                + " rock passes, " + BLOCKS.get() + " blocks placed, " + NANOS.get() / 1_000_000L + " ms placing ("
                + (passes == 0 ? 0 : NANOS.get() / passes / 1000L) + " us per rock pass)";
    }

    static void serverStopped(ServerStoppedEvent event) {
        if (STARTS.get() + REFUSED.get() + PASSES.get() > 0) {
            BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: {}", stats());
        }
        STARTS.set(0);
        REFUSED.set(0);
        PASSES.set(0);
        BLOCKS.set(0);
        NANOS.set(0);
        SOURCES.clear();
        HINTS.clear();
        SpaceSize.forget();
        synchronized (LOCK) {
            dimensions = new IdentityHashMap<>();
        }
    }
}
