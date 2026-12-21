package bons.spaceprogram.giants;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * bons_space_program:site_guard (2.6.18, space sweep 7, lane sites2; the lead's task of 2026-11-23 17:24: "no deck
 * block, bank or plant inside a site's box or its approach").
 *
 * <p>The gas giants' sites (cloud balloons and skimmers, fuel decks, storm temples) stand at fixed heights in the open
 * air between the decks. GiantClouds keeps its banks out of them; the decks (where a fuel deck's legs cross them),
 * Jupiter's thunderhead towers and the 2.6.18 flora (reefs, spore colonies and the tassels and strands hanging from them
 * and from the decks, balloon groves) did not look at them and grew through them. This feature is placed once per chunk
 * (an empty placement list: the origin is the chunk's corner) as the LAST feature of top_layer_modification, after every
 * structure piece and every other feature of the chunk has been placed, so no other feature sees a different world and
 * every block outside the zones is the one the game generated.
 *
 * <p>Zone: every piece box of the listed structures (their references in the 5 x 5 chunks round this one: during the
 * feature step the chunks two away are at BIOMES or later, so their references are written), grown by {@code margin}
 * blocks (3D distance to the box: rounded edges and corners).
 * <ul>
 * <li>Terrain, in this chunk only (another chunk's terrain is that chunk's guard's): every block of {@code terrain}
 *     (the giant's gases, its cloud and storm-cloud blocks) inside the zone from {@code terrain_min_y} up becomes air,
 *     except where a site's own template holds that block ({@code protect}: the balloons' envelopes, the fuel decks'
 *     tanks; the template's positions come from StructureTemplate#filterBlocks with the piece's position and rotation,
 *     exactly as the piece placed them). The deep and its y -64 markers lie below {@code terrain_min_y}.</li>
 * <li>Plants, in this chunk and every one of the eight round it that is already decorated (a block any chunk's feature
 *     writes lies within one chunk of it: written into a chunk decorated before, the writer's guard takes it; written
 *     into one decorated later, that chunk's own guard does; a chunk not yet decorated is never touched, so its own
 *     features see what they would have seen without the guard): every plant block inside the zone goes, and with it
 *     a hanging column ({@code hanging}: tassel strand, tip, drift tassel) up to its support and down to its end, a
 *     standing column ({@code standing}: bladder stalk, bladder) down to its ground and up to its top, and every hanging
 *     or standing plant whose support was taken (a strand under a removed reef or deck block, a stalk on a removed
 *     deck). A blob ({@code blobs}: spore colony, reef) keeps its part outside the zone (cut along the zone's rounded
 *     surface), or with {@code whole_blobs} goes whole (every block 26-connected to it).</li>
 * </ul>
 * Nothing is placed and no random number is drawn. The structures, their places and their rarity are untouched.
 * SRG names, no refmap (the pack's toolchain). One instance serves every worker thread: all state is local to a call.
 */
public class SiteGuard extends Feature<SiteGuard.Config> {
    private static final byte TERRAIN = 1;
    private static final byte BLOB = 2;
    private static final byte HANGING = 3;
    private static final byte STANDING = 4;

    public SiteGuard(Codec<Config> codec) {
        super(codec);
    }

    /**
     * 2.8.7 (bug sweep C2): standing blocks of optional mods, taken where the mod is installed (blocks() skips an id that
     * is not registered). In the configs' "standing" lists they made the build put a mod_loaded condition on every site
     * guard (configured feature, placed feature, biome modifier), so without Happy Ghast no gas giant had one.
     */
    private static final List<ResourceLocation> OPTIONAL_STANDING = List.of(new ResourceLocation("happyghastmod", "ghastling_incubator"));

    /** A site whose template holds some of the terrain blocks: those template blocks stay. */
    public record Protect(ResourceLocation structure, ResourceLocation template) {
        public static final Codec<Protect> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.f_135803_.fieldOf("structure").forGetter(Protect::structure),
                ResourceLocation.f_135803_.fieldOf("template").forGetter(Protect::template)
        ).apply(i, Protect::new));
    }

    /** terrainZone / plantZone: "box" = the start's whole box (the union of its pieces); anything else = the piece boxes
     *  (the generator writes "pieces"). */
    public record Config(List<ResourceLocation> structures, int margin, int terrainMinY, String terrainZone, String plantZone,
                         boolean wholeBlobs, List<ResourceLocation> terrain, List<ResourceLocation> blobs,
                         List<ResourceLocation> hanging, List<ResourceLocation> standing, List<Protect> protect)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.f_135803_.listOf().fieldOf("structures").forGetter(Config::structures),
                Codec.intRange(0, 12).optionalFieldOf("margin", 4).forGetter(Config::margin),
                Codec.intRange(-2048, 2048).optionalFieldOf("terrain_min_y", 8).forGetter(Config::terrainMinY),
                Codec.STRING.optionalFieldOf("terrain_zone", "pieces").forGetter(Config::terrainZone),
                Codec.STRING.optionalFieldOf("plant_zone", "box").forGetter(Config::plantZone),
                Codec.BOOL.optionalFieldOf("whole_blobs", false).forGetter(Config::wholeBlobs),
                ResourceLocation.f_135803_.listOf().optionalFieldOf("terrain", List.of()).forGetter(Config::terrain),
                ResourceLocation.f_135803_.listOf().optionalFieldOf("blobs", List.of()).forGetter(Config::blobs),
                ResourceLocation.f_135803_.listOf().optionalFieldOf("hanging", List.of()).forGetter(Config::hanging),
                ResourceLocation.f_135803_.listOf().optionalFieldOf("standing", List.of()).forGetter(Config::standing),
                Protect.CODEC.listOf().optionalFieldOf("protect", List.of()).forGetter(Config::protect)
        ).apply(i, Config::new));
    }

    /** A box of a listed structure near this chunk: a piece's (whole = false; template = the protected template of its
     *  structure, or null) or the start's whole box (whole = true, piece = null). */
    private record Site(BoundingBox box, StructurePiece piece, ResourceLocation template, boolean whole) {
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.m_159774_();
        Config c = context.m_159778_();
        BlockPos origin = context.m_159777_();
        int cx = origin.m_123341_() >> 4;
        int cz = origin.m_123343_() >> 4;
        int x0 = cx << 4;
        int z0 = cz << 4;
        Sweep w = new Sweep(level, cx, cz);
        List<Site> sites = sites(level, c, cx, cz, w);
        if (sites.isEmpty()) {
            return false;
        }
        int m = c.margin();
        boolean terrainWhole = "box".equals(c.terrainZone());
        boolean plantWhole = "box".equals(c.plantZone());
        Set<Block> terrain = blocks(c.terrain());
        w.blobs = blocks(c.blobs());
        w.hanging = blocks(c.hanging());
        w.standing = blocks(c.standing());
        w.standing.addAll(blocks(OPTIONAL_STANDING));
        BlockState air = Blocks.f_50016_.m_49966_();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // 1. terrain: the zones' part of this chunk (a site's own template blocks of those kinds stay)
        LongOpenHashSet keep = keep(level, sites, terrain, x0, z0);
        ChunkAccess own = w.near[4];
        int removed = 0;
        for (Site s : sites) {
            if (s.whole() != terrainWhole) {
                continue;
            }
            BoundingBox b = s.box();
            int xa = Math.max(x0, b.m_162395_() - m);
            int xb = Math.min(x0 + 15, b.m_162399_() + m);
            int za = Math.max(z0, b.m_162398_() - m);
            int zb = Math.min(z0 + 15, b.m_162401_() + m);
            int ya = Math.max(Math.max(w.minY, c.terrainMinY()), b.m_162396_() - m);
            int yb = Math.min(w.maxY, b.m_162400_() + m);
            for (int x = xa; x <= xb; x++) {
                for (int z = za; z <= zb; z++) {
                    for (int y = ya; y <= yb; y++) {
                        if (!inZone(b, x, y, z, m)) {
                            continue;
                        }
                        long p = BlockPos.m_121882_(x, y, z);
                        if (w.gone.containsKey(p) || keep.contains(p)) {
                            continue;
                        }
                        pos.m_122178_(x, y, z);
                        BlockState st = own.m_8055_(pos);
                        if (st.m_60795_() || !terrain.contains(st.m_60734_())) {
                            continue;
                        }
                        own.m_6978_(pos, air, false);
                        w.gone.put(p, TERRAIN);
                        w.queue.enqueue(p);
                        removed++;
                    }
                }
            }
        }
        // 2. every plant block inside the zones, in the 3 x 3 chunks
        for (Site s : sites) {
            if (s.whole() != plantWhole) {
                continue;
            }
            BoundingBox b = s.box();
            int xa = Math.max(w.ax0, b.m_162395_() - m);
            int xb = Math.min(w.ax1, b.m_162399_() + m);
            int za = Math.max(w.az0, b.m_162398_() - m);
            int zb = Math.min(w.az1, b.m_162401_() + m);
            int ya = Math.max(w.minY, b.m_162396_() - m);
            int yb = Math.min(w.maxY, b.m_162400_() + m);
            for (int x = xa; x <= xb; x++) {
                for (int z = za; z <= zb; z++) {
                    if (!w.openAt(x, z)) {
                        continue;
                    }
                    for (int y = ya; y <= yb; y++) {
                        if (inZone(b, x, y, z, m)) {
                            byte k = w.kindAt(x, y, z);
                            if (k != 0) {
                                w.take(x, y, z, k);
                            }
                        }
                    }
                }
            }
        }
        // 3. the whole plants: columns to their ends, whatever hangs from or stands on a removed block, and (whole_blobs)
        //    a blob with every block 26-connected to it; without whole_blobs a blob keeps its part outside the zone
        while (!w.queue.isEmpty()) {
            long p = w.queue.dequeueLong();
            byte k = w.gone.get(p);
            int x = BlockPos.m_121983_(p);
            int y = BlockPos.m_122008_(p);
            int z = BlockPos.m_122015_(p);
            if (k == BLOB && c.wholeBlobs()) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx != 0 || dy != 0 || dz != 0) {
                                w.takeIf(x + dx, y + dy, z + dz, BLOB);
                            }
                        }
                    }
                }
            }
            w.takeIf(x, y - 1, z, HANGING);         // hangs from p (or the rest of p's hanging column)
            w.takeIf(x, y + 1, z, STANDING);        // stands on p (or the rest of p's standing column)
            if (k == HANGING) {
                w.takeIf(x, y + 1, z, HANGING);     // up p's column to its support
            } else if (k == STANDING) {
                w.takeIf(x, y - 1, z, STANDING);    // down p's column to its ground
            }
        }
        // 4. the plants' blocks become air (the region's setBlock: neighbour chunks included)
        for (int i = 0; i < w.plants.size(); i++) {
            long p = w.plants.getLong(i);
            pos.m_122178_(BlockPos.m_121983_(p), BlockPos.m_122008_(p), BlockPos.m_122015_(p));
            level.m_7731_(pos, air, 2);
            removed++;
        }
        return removed > 0;
    }

    /** The 3 x 3 chunks this guard looks after, their blocks, and what it has taken so far. */
    private static final class Sweep {
        final ChunkAccess[] near = new ChunkAccess[9];
        final int cx;
        final int cz;
        final int ax0;
        final int az0;
        final int ax1;
        final int az1;
        final int minY;
        final int maxY;
        final Long2ByteOpenHashMap gone = new Long2ByteOpenHashMap();
        final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        final LongArrayList plants = new LongArrayList();
        final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        /** The chunks whose plants this guard may take: its own and every neighbour already decorated (status FEATURES
         *  or later). A neighbour not yet decorated keeps everything until its own guard runs after its own features,
         *  so no chunk's features ever see a block a guard took out of that chunk before they ran. */
        final boolean[] open = new boolean[9];
        Set<Block> blobs = Set.of();
        Set<Block> hanging = Set.of();
        Set<Block> standing = Set.of();

        Sweep(WorldGenLevel level, int cx, int cz) {
            this.cx = cx;
            this.cz = cz;
            this.ax0 = (cx - 1) << 4;
            this.az0 = (cz - 1) << 4;
            this.ax1 = ((cx + 1) << 4) + 15;
            this.az1 = ((cz + 1) << 4) + 15;
            this.minY = level.m_141937_();
            this.maxY = level.m_151558_() - 1;
            for (int i = 0; i < 9; i++) {
                near[i] = level.m_6325_(cx - 1 + i % 3, cz - 1 + i / 3);
                open[i] = i == 4 || near[i].m_6415_().m_62427_(ChunkStatus.f_62322_);
            }
        }

        boolean openAt(int x, int z) {
            return open[((z >> 4) - cz + 1) * 3 + ((x >> 4) - cx + 1)];
        }

        byte kindAt(int x, int y, int z) {
            at.m_122178_(x, y, z);
            BlockState st = near[((z >> 4) - cz + 1) * 3 + ((x >> 4) - cx + 1)].m_8055_(at);
            if (st.m_60795_()) {
                return 0;
            }
            Block b = st.m_60734_();
            if (blobs.contains(b)) {
                return BLOB;
            }
            if (hanging.contains(b)) {
                return HANGING;
            }
            return standing.contains(b) ? STANDING : (byte) 0;
        }

        void take(int x, int y, int z, byte k) {
            long p = BlockPos.m_121882_(x, y, z);
            if (gone.containsKey(p)) {
                return;
            }
            gone.put(p, k);
            queue.enqueue(p);
            plants.add(p);
        }

        /** Take the plant at (x, y, z) if it is of kind {@code want} and inside the 3 x 3 chunks. */
        void takeIf(int x, int y, int z, byte want) {
            if (x < ax0 || x > ax1 || z < az0 || z > az1 || y < minY || y > maxY || !openAt(x, z)
                    || gone.containsKey(BlockPos.m_121882_(x, y, z))) {
                return;
            }
            if (kindAt(x, y, z) == want) {
                take(x, y, z, want);
            }
        }
    }

    /** Every piece box of a listed structure whose zone reaches the 3 x 3 chunks: references of the 5 x 5 chunks. */
    private static List<Site> sites(WorldGenLevel level, Config c, int cx, int cz, Sweep w) {
        List<Site> out = new ArrayList<>();
        Map<StructureStart, Boolean> seen = new IdentityHashMap<>();
        Registry<Structure> registry = level.m_9598_().m_175515_(Registries.f_256944_);
        Map<ResourceLocation, ResourceLocation> templates = new HashMap<>();
        for (Protect p : c.protect()) {
            templates.put(p.structure(), p.template());
        }
        int m = c.margin();
        for (int ox = -2; ox <= 2; ox++) {
            for (int oz = -2; oz <= 2; oz++) {
                ChunkAccess chunk = level.m_6522_(cx + ox, cz + oz, ChunkStatus.f_62316_, false);
                if (chunk == null) {
                    continue;
                }
                for (Map.Entry<Structure, LongSet> e : chunk.m_62769_().entrySet()) {
                    ResourceLocation id = registry.m_7981_(e.getKey());
                    if (id == null || !c.structures().contains(id)) {
                        continue;
                    }
                    for (LongIterator it = e.getValue().iterator(); it.hasNext(); ) {
                        long at = it.nextLong();
                        int sx = ChunkPos.m_45592_(at);
                        int sz = ChunkPos.m_45602_(at);
                        if (Math.abs(sx - cx) > 8 || Math.abs(sz - cz) > 8) {
                            continue;
                        }
                        ChunkAccess startChunk = level.m_6522_(sx, sz, ChunkStatus.f_62315_, false);
                        StructureStart start = startChunk == null ? null : startChunk.m_213652_(e.getKey());
                        if (start == null || !start.m_73603_() || seen.put(start, Boolean.TRUE) != null) {
                            continue;
                        }
                        int[] u = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE,
                                   Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
                        for (StructurePiece piece : start.m_73602_()) {
                            BoundingBox b = piece.m_73547_();
                            u[0] = Math.min(u[0], b.m_162395_());
                            u[1] = Math.min(u[1], b.m_162396_());
                            u[2] = Math.min(u[2], b.m_162398_());
                            u[3] = Math.max(u[3], b.m_162399_());
                            u[4] = Math.max(u[4], b.m_162400_());
                            u[5] = Math.max(u[5], b.m_162401_());
                            if (near(b, m, w)) {
                                out.add(new Site(b, piece, templates.get(id), false));
                            }
                        }
                        if (u[0] <= u[3]) {
                            BoundingBox whole = new BoundingBox(u[0], u[1], u[2], u[3], u[4], u[5]);
                            if (near(whole, m, w)) {
                                out.add(new Site(whole, null, null, true));
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    /** The box grown by m reaches the 3 x 3 chunks. */
    private static boolean near(BoundingBox b, int m, Sweep w) {
        return b.m_162399_() + m >= w.ax0 && b.m_162395_() - m <= w.ax1 && b.m_162401_() + m >= w.az0 && b.m_162398_() - m <= w.az1;
    }

    /** The positions in or near this chunk where a protected site's template holds one of the terrain blocks. */
    private static LongOpenHashSet keep(WorldGenLevel level, List<Site> sites, Set<Block> terrain, int x0, int z0) {
        LongOpenHashSet keep = new LongOpenHashSet();
        for (Site s : sites) {
            BoundingBox b = s.box();
            if (s.template() == null || !(s.piece() instanceof PoolElementStructurePiece)
                    || b.m_162399_() < x0 || b.m_162395_() > x0 + 15 || b.m_162401_() < z0 || b.m_162398_() > z0 + 15) {
                continue;
            }
            PoolElementStructurePiece piece = (PoolElementStructurePiece) s.piece();
            StructureTemplate template = level.m_6018_().m_215082_().m_230359_(s.template());
            StructurePlaceSettings settings = new StructurePlaceSettings().m_74379_(piece.m_6830_());
            for (Block block : terrain) {
                for (StructureTemplate.StructureBlockInfo info : template.m_74603_(piece.m_72646_(), settings, block)) {
                    keep.add(info.f_74675_().m_121878_());
                }
            }
        }
        return keep;
    }

    private static Set<Block> blocks(List<ResourceLocation> ids) {
        Set<Block> out = new HashSet<>();
        for (ResourceLocation id : ids) {
            if (ForgeRegistries.BLOCKS.containsKey(id)) {
                Block b = ForgeRegistries.BLOCKS.getValue(id);
                if (b != null && b != Blocks.f_50016_) {
                    out.add(b);
                }
            }
        }
        return out;
    }

    /** Within {@code m} blocks of the box (3D distance; 0 inside it). */
    private static boolean inZone(BoundingBox b, int x, int y, int z, int m) {
        int ex = Math.max(0, Math.max(b.m_162395_() - x, x - b.m_162399_()));
        int ey = Math.max(0, Math.max(b.m_162396_() - y, y - b.m_162400_()));
        int ez = Math.max(0, Math.max(b.m_162398_() - z, z - b.m_162401_()));
        return ex * ex + ey * ey + ez * ez <= m * m;
    }
}
