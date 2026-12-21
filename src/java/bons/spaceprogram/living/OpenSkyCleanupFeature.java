package bons.spaceprogram.living;

import bons.spaceprogram.BonsSpaceProgram;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/**
 * bons_space_program:open_sky_cleanup (2.6.18, space sweep 7, lane mars_a3, owner call mars-rim-plants = yes): no
 * living block of the Hollows' flora stands under Mars' open sky outside the designed shaft floors.
 *
 * <p>Placed once per chunk, LAST of the last generation step (top_layer_modification: the biome modifier's path sorts
 * after every other one, and the feature is the final entry of each Mars biome's list, so no other feature's index,
 * seed or random draw changes). It writes nothing but air, only where its rule says so: every other block of the world
 * stays as the features made it. A placement filter on the plants could not do that: a rejected position skips its
 * place() and shifts the random numbers of every later position of that feature in the chunk.
 *
 * <p>The rule, per column of the 3 x 3 chunks the decorated chunk's features may write (their region): the column's top
 * (the WORLD_SURFACE height map: the one features update; WORLD_SURFACE_WG stops at the carvers' terrain, a chunk's
 * status during its own decoration being CARVERS, whose height maps after it are the POST_FEATURES set) is a block of
 * {@code living} at or under {@code max_y}; the open run is that block and everything under it down to the first block
 * that is neither air nor living, in segments (touching living blocks: a stalk with its bud, a mat, a lichen; parted by
 * air). From the top down, a segment is a designed opening's floor, and it stays with everything under it, when the
 * stored biome of its top's cell is one of {@code underground_biomes} (if given) AND (that biome is one of
 * {@code opening_biomes} or one of the {@code openings} functions exceeds {@code opening_threshold} at the column) AND
 * the {@code ground} function lies {@code depth} or more above its top. Every segment above that floor (all of them
 * without one) becomes air, after a check that nothing but air stands over the run up to the world's top (an ore
 * feature writes past the height maps). So the column's top is afterwards that floor or the ground: as the census
 * classes a column by its top, nothing open stays outside the designed floors, a floor under a rim lichen keeps its
 * life, and no plant is cut in two. The functions are read at y 0, wired as the game wires its noise router (see Wire:
 * LandformCondition's lighter wiring would leave Ad Astra's craters, which Mars' height and pit indicator read, at their
 * codec's seed 0). A chunk of the region whose sections at or under {@code max_y} hold no living block in their
 * palettes is skipped whole (a palette can only over-report); the others are read straight from the chunk.
 *
 * <p>Mars' data (configured_feature/s7_mars_open_sky_cleanup.json) gives the rule the lane's census uses to count life
 * under the open sky (work/census_sky.py: "pit shaft" and "rift chasm" are the designed openings, and only a top in a
 * Hollows cell is ever one): ground = mars/height, openings = mars/hol_pit_ind, mars/s7_deep_pit_ind, mars/s7_rift above
 * 0.01, opening biomes = the skylight pits and the rift chasms, underground biomes = the six Hollows biomes, depth 15.
 * Log every removal: -Dbsp.openSkyCleanup.log=true or BSP_OPEN_SKY_CLEANUP_LOG=1.
 */
public class OpenSkyCleanupFeature extends Feature<OpenSkyCleanupFeature.Config> {
    public static final OpenSkyCleanupFeature INSTANCE = new OpenSkyCleanupFeature(Config.CODEC);
    static final boolean LOG = Boolean.getBoolean("bsp.openSkyCleanup.log") || "1".equals(System.getenv("BSP_OPEN_SKY_CLEANUP_LOG"));
    private static final Map<String, LongAdder> REMOVED = new ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicLong CALLS = new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong TOPS = new java.util.concurrent.atomic.AtomicLong();

    public OpenSkyCleanupFeature(Codec<Config> codec) {
        super(codec);
    }

    /** Registers the feature type like LivingFeatures registers its own, without touching other classes. */
    @Mod.EventBusSubscriber(modid = "bons_space_program", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent
        public static void register(RegisterEvent event) {
            event.register(ForgeRegistries.Keys.FEATURES, helper -> {
                helper.register(new ResourceLocation("bons_space_program", "open_sky_cleanup"), INSTANCE);
                if (LOG) {
                    MinecraftForge.EVENT_BUS.addListener(OpenSkyCleanupFeature::stopping);
                }
            });
        }

        private Registration() {
        }
    }

    public static final class Config implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("dimension").forGetter((Config c) -> c.dimension),
                ResourceLocation.f_135803_.listOf().fieldOf("living").forGetter((Config c) -> c.living),
                DensityFunction.f_208218_.fieldOf("ground").forGetter((Config c) -> c.ground),
                DensityFunction.f_208218_.listOf().fieldOf("openings").forGetter((Config c) -> c.openings),
                Codec.DOUBLE.optionalFieldOf("opening_threshold", 0.01).forGetter((Config c) -> c.openingThreshold),
                ResourceKey.m_195966_(Registries.f_256952_).listOf().fieldOf("opening_biomes").forGetter((Config c) -> c.openingBiomes),
                ResourceKey.m_195966_(Registries.f_256952_).listOf().optionalFieldOf("underground_biomes", List.of())
                        .forGetter((Config c) -> c.undergroundBiomes),
                Codec.intRange(0, 512).optionalFieldOf("depth", 15).forGetter((Config c) -> c.depth),
                Codec.intRange(-2032, 2031).optionalFieldOf("max_y", 72).forGetter((Config c) -> c.maxY)
        ).apply(i, Config::new));

        public final String dimension;
        public final List<ResourceLocation> living;
        public final DensityFunction ground;
        public final List<DensityFunction> openings;
        public final double openingThreshold;
        public final List<ResourceKey<Biome>> openingBiomes;
        public final List<ResourceKey<Biome>> undergroundBiomes;
        public final int depth;
        public final int maxY;
        private final Set<ResourceKey<Biome>> openingSet;
        private final Set<ResourceKey<Biome>> undergroundSet;
        private volatile Set<Block> livingBlocks;
        private final Map<RandomState, Wired> wired = Collections.synchronizedMap(new WeakHashMap<>());

        public Config(String dimension, List<ResourceLocation> living, DensityFunction ground, List<DensityFunction> openings,
                      double openingThreshold, List<ResourceKey<Biome>> openingBiomes, List<ResourceKey<Biome>> undergroundBiomes,
                      int depth, int maxY) {
            this.dimension = dimension;
            this.living = List.copyOf(living);
            this.ground = ground;
            this.openings = List.copyOf(openings);
            this.openingThreshold = openingThreshold;
            this.openingBiomes = List.copyOf(openingBiomes);
            this.undergroundBiomes = List.copyOf(undergroundBiomes);
            this.depth = depth;
            this.maxY = maxY;
            this.openingSet = Set.copyOf(openingBiomes);
            this.undergroundSet = Set.copyOf(undergroundBiomes);
        }

        /** The living blocks, resolved once the registries are frozen (an id without a block is skipped). */
        Set<Block> livingBlocks() {
            Set<Block> s = livingBlocks;
            if (s == null) {
                Set<Block> out = new HashSet<>();
                for (ResourceLocation id : living) {
                    Block b = ForgeRegistries.BLOCKS.getValue(id);
                    if (b != null && b != Blocks.f_50016_) {
                        out.add(b);
                    }
                }
                s = Set.copyOf(out);
                livingBlocks = s;
            }
            return s;
        }

        Wired wired(RandomState random, long seed) {
            return wired.computeIfAbsent(random, r -> {
                PositionalRandomFactory positional;
                try {
                    positional = (PositionalRandomFactory) STATE_RANDOM.get(r);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
                Wire w = new Wire(r, positional, seed);
                DensityFunction[] o = new DensityFunction[openings.size()];
                for (int k = 0; k < o.length; k++) {
                    o[k] = openings.get(k).m_207456_(w);
                }
                return new Wired(ground.m_207456_(w), o);
            });
        }
    }

    record Wired(DensityFunction ground, DensityFunction[] openings) {
    }

    /** RandomState's own positional random (package-private "random"); null when it cannot be read: the feature then
     *  does nothing (a function wired without it would read the wrong craters). */
    private static final Field STATE_RANDOM = stateRandomField();

    private static Field stateRandomField() {
        try {
            Field f = RandomState.class.getDeclaredField("f_224545_");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            BonsSpaceProgram.LOG.error("Bons Space Program: open_sky_cleanup off: RandomState's random is not readable ({})", e.toString());
            return null;
        }
    }

    /**
     * The game's own noise wiring (RandomState's NoiseWiringHelper, 1.20.1), for functions outside the noise router:
     * every noise from the world's noise table; every BlendedNoise (Ad Astra's {@code ad_astra:craters} is one, and Mars'
     * height and pit indicator read it) re-made with the world's "terrain" random (a 1.17 legacy world: the seed). A
     * BlendedNoise passed through keeps its codec's seed 0, so Mars' craters, pits and ground would be another world's.
     * Each distinct function is wired once, as the game does. Not done: the game's end islands (re-made with the seed;
     * the class is protected, and none of the configured functions reads them).
     */
    private static final class Wire implements DensityFunction.Visitor {
        private final RandomState random;
        private final PositionalRandomFactory positional;
        private final long seed;
        private final Map<DensityFunction, DensityFunction> wrapped = new HashMap<>();

        Wire(RandomState random, PositionalRandomFactory positional, long seed) {
            this.random = random;
            this.positional = positional;
            this.seed = seed;
        }

        @Override
        public DensityFunction m_214017_(DensityFunction function) {
            return wrapped.computeIfAbsent(function, this::wrapNew);
        }

        private DensityFunction wrapNew(DensityFunction function) {
            if (function instanceof BlendedNoise blended) {
                RandomSource r = positional instanceof LegacyRandomSource.LegacyPositionalRandomFactory
                        ? new LegacyRandomSource(seed) : positional.m_224540_(new ResourceLocation("terrain"));
                return blended.m_230483_(r);
            }
            return function;
        }

        @Override
        public DensityFunction.NoiseHolder m_213918_(DensityFunction.NoiseHolder holder) {
            Holder<NormalNoise.NoiseParameters> data = holder.f_223997_();
            return data.m_203543_().map(key -> new DensityFunction.NoiseHolder(data, random.m_224560_(key))).orElse(holder);
        }
    }

    @Override
    public boolean m_142674_(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.m_159774_();
        Config c = context.m_159778_();
        ServerLevel server = level.m_6018_();
        String dim = server.m_46472_().m_135782_().toString();
        Set<Block> living = c.livingBlocks();
        if (LOG && CALLS.getAndIncrement() == 0) {
            BonsSpaceProgram.LOG.info("Bons Space Program: open_sky_cleanup first call in {} (configured for {}), {} living blocks, origin {}",
                    dim, c.dimension, living.size(), context.m_159777_());
        }
        if (!c.dimension.equals(dim) || living.isEmpty() || STATE_RANDOM == null) {
            return false;
        }
        BlockPos origin = context.m_159777_();
        int cx0 = (origin.m_123341_() >> 4) - 1;
        int cz0 = (origin.m_123343_() >> 4) - 1;
        Scan scan = new Scan(level, server, c, living);
        Predicate<BlockState> isLiving = st -> living.contains(st.m_60734_());
        int lastSection = (Math.min(c.maxY, scan.maxY - 1) >> 4) - (scan.minY >> 4);
        boolean changed = false;
        for (int cz = cz0; cz <= cz0 + 2; cz++) {
            for (int cx = cx0; cx <= cx0 + 2; cx++) {
                // a chunk of the region without a living block at or under max_y in any section's palette (a superset
                // test: never a miss) has no living top to look at; the others are read straight from the chunk
                ChunkAccess ch = level.m_6325_(cx, cz);
                LevelChunkSection[] sections = ch.m_7103_();
                boolean any = false;
                for (int i = 0; i <= Math.min(lastSection, sections.length - 1) && !any; i++) {
                    any = sections[i].m_63002_(isLiving);
                }
                if (!any) {
                    continue;
                }
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        changed |= scan.column(ch, (cx << 4) + lx, (cz << 4) + lz, lx, lz);
                    }
                }
            }
        }
        return changed;
    }

    /** One call's column work: the region, the rule and the lazily wired functions. */
    private static final class Scan {
        final WorldGenLevel level;
        final ServerLevel server;
        final Config c;
        final Set<Block> living;
        final int minY;
        final int maxY;
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int[] run = new int[64];
        Wired w;

        Scan(WorldGenLevel level, ServerLevel server, Config c, Set<Block> living) {
            this.level = level;
            this.server = server;
            this.c = c;
            this.living = living;
            this.minY = level.m_141937_();
            this.maxY = level.m_151558_();
        }

        /** Column (x, z), local (lx, lz) of chunk ch: removes what the rule says; true when a block changed. */
        boolean column(ChunkAccess ch, int x, int z, int lx, int lz) {
            int top = ch.m_5885_(Heightmap.Types.WORLD_SURFACE, lx, lz);      // the top block (no + 1: the chunk's own)
            if (top > c.maxY || top < minY) {
                return false;
            }
            BlockState s = ch.m_8055_(p.m_122178_(x, top, z));
            if (!living.contains(s.m_60734_())) {
                return false;
            }
            // the open run: down from the top through air and living blocks
            int n = 0;
            for (int y = top; y >= minY; y--) {
                BlockState b = ch.m_8055_(p.m_122178_(x, y, z));
                if (b.m_60795_()) {
                    continue;
                }
                if (!living.contains(b.m_60734_())) {
                    break;
                }
                if (n == run.length) {
                    run = java.util.Arrays.copyOf(run, n * 2);
                }
                run[n++] = y;
            }
            // segment by segment from the top (a segment = touching living blocks: a stalk with its bud, a mat, a
            // lichen; segments are parted by air): a segment whose top is a designed opening's floor stays, with
            // everything under it; any segment above it goes, so the column's top is then that floor (as the census
            // classes a column by its top) and no plant is cut in two
            if (w == null) {
                w = c.wired(server.m_7726_().m_214994_(), level.m_7328_());
            }
            DensityFunction.SinglePointContext at = new DensityFunction.SinglePointContext(x, 0, z);
            int fn = -1;                           // the opening functions at the column: -1 not read, 0 off, 1 on
            double ground = Double.NaN;
            int covered = -1;                      // -1 not checked, 0 open to the sky, 1 covered
            boolean changed = false;
            for (int k = 0; k < n; ) {
                int segTop = run[k];
                int end = k + 1;
                while (end < n && run[end] == run[end - 1] - 1) {
                    end++;
                }
                Holder<Biome> cell = level.m_203495_(x >> 2, segTop >> 2, z >> 2);
                boolean underground = c.undergroundSet.isEmpty() || cell.m_203425_(c.undergroundSet::contains);
                boolean opening = underground && cell.m_203425_(c.openingSet::contains);
                if (underground && !opening) {
                    if (fn < 0) {
                        fn = 0;
                        for (DensityFunction f : w.openings()) {
                            if (f.m_207386_(at) > c.openingThreshold) {
                                fn = 1;
                                break;
                            }
                        }
                    }
                    opening = fn == 1;
                }
                if (opening && Double.isNaN(ground)) {
                    ground = w.ground().m_207386_(at);
                }
                boolean keep = opening && ground - segTop >= c.depth;
                if (covered < 0 && !keep) {
                    // nothing but air over the run (a block an ore feature wrote does not move the height maps)
                    covered = 0;
                    for (int y = top + 1; y < maxY; y++) {
                        if (!ch.m_8055_(p.m_122178_(x, y, z)).m_60795_()) {
                            covered = 1;
                            break;
                        }
                    }
                }
                if (LOG && TOPS.getAndIncrement() < 200) {
                    BonsSpaceProgram.LOG.info("Bons Space Program: open_sky_cleanup {} {} {} segment {}..{} under top {} ({}), cell {}, opening {}, ground {}",
                            keep ? "keeps" : covered == 1 ? "leaves (covered)" : "clears", x, z, segTop, run[end - 1], top,
                            ForgeRegistries.BLOCKS.getKey(s.m_60734_()), cell.m_203543_().map(r -> r.m_135782_().toString()).orElse("?"),
                            opening, ground);
                }
                if (keep || covered == 1) {
                    break;                         // a designed floor (its life and all under it stay), or nothing open
                }
                for (int j = k; j < end; j++) {
                    p.m_122178_(x, run[j], z);
                    if (LOG) {
                        BlockState b = level.m_8055_(p);
                        String key = String.valueOf(ForgeRegistries.BLOCKS.getKey(b.m_60734_()));
                        REMOVED.computeIfAbsent(key, k2 -> new LongAdder()).increment();
                        BonsSpaceProgram.LOG.info("Bons Space Program: open_sky_cleanup removed {} at {} {} {} (segment top {}, column top {}, opening {})",
                                key, x, run[j], z, segTop, top, opening);
                    }
                    level.m_7731_(p, Blocks.f_50016_.m_49966_(), 2);
                    changed = true;
                }
                k = end;
            }
            return changed;
        }
    }

    private static void stopping(ServerStoppingEvent event) {
        BonsSpaceProgram.LOG.info("Bons Space Program: open_sky_cleanup: {} calls, {} living tops looked at, removed in all: {}",
                CALLS.get(), TOPS.get(), REMOVED);
    }
}
