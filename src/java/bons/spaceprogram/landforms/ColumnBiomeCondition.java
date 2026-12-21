package bons.spaceprogram.landforms;

import bons.spaceprogram.BonsSpaceProgram;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppingEvent;

/**
 * Surface condition {@code bons_space_program:column_biome} ({@code {"biome_is": [...]}}, the fields of vanilla's
 * {@code minecraft:biome}): for every block the same answer as vanilla's test, without asking the biome manager where
 * the chunk's noise biomes already fix the answer (space sweep 7, lane outer_engine: Glacio's 2.6.17 rule asked it for
 * every block below the top, 10.3 ms a chunk).
 *
 * <p>Why the answer is the same (read in the 1.20.1 bytecode). Vanilla's test (SurfaceRules$BiomeConditionSource
 * $1BiomeCondition.compute) is {@code context.biome.get().is(Set.copyOf(biome_is)::contains)}, the supplier is
 * {@code biomeGetter.apply(pos.set(blockX, blockY, blockZ))} (Context.updateY, m_189576_) and the getter is
 * {@code biomeManager::getBiome} (SurfaceSystem.buildSurface, m_224648_). BiomeManager.getBiome (m_204214_) takes
 * i = x - 2, j = y - 2, k = z - 2, chooses one of the eight quart cells {i >> 2, (i >> 2) + 1} x {j >> 2, (j >> 2) + 1}
 * x {k >> 2, (k >> 2) + 1} by a seeded jitter and returns {@code noiseBiomeSource.getNoiseBiome(cell)};
 * BiomeManager.getNoiseBiomeAtQuart (m_204210_) is that same call for a cell we name, unclamped like getBiome's own.
 * So:
 * <ul>
 *   <li>when the test gives one answer for every cell of the 2 x 2 quart columns a block column can choose, at every
 *       quart height the chunk's blocks can choose, that answer is every block's of the column ("by column");</li>
 *   <li>otherwise, when it gives one answer for the eight cells one block can choose, that is the block's answer
 *       whatever the jitter picks ("by cell");</li>
 *   <li>otherwise the block asks vanilla's own condition ("by vanilla"), which shares the block's memoised biome with
 *       any other biome test of the rule.</li>
 * </ul>
 * Nothing is assumed about the biome source (a 3D one only moves columns from the first case to the others). The cells
 * are read through the biome manager of the chunk's own surface pass: SurfaceBiomesMixin (logistics) hands
 * SurfaceSystem.buildSurface's BiomeManager argument, the one the context's getter is made from, to this class for the
 * length of the call. In the surface pass that manager's source is the WorldGenRegion, whose noise biomes are the
 * generated chunks' palettes (the surface status reaches 8 chunks out, so the neighbours a border column can choose
 * are there). A rule applied anywhere else (a carver's top material) or a missing hook leaves every block to vanilla.
 *
 * <p>Self-check for rigs, off by default: system property {@code bsp.columnBiome.selfCheck=true} or environment
 * variable {@code BSP_COLUMN_BIOME_SELFCHECK=1}. Every answer given by column or by cell is also asked of vanilla's
 * test; disagreements are counted (the first 20 logged with their block) and the counts are logged every 256 chunks
 * and when the server stops. The source is a record (value equality); per-chunk state lives in the condition.
 */
public record ColumnBiomeCondition(List<ResourceKey<Biome>> biomes) implements SurfaceRules.ConditionSource {
    public static final KeyDispatchDataCodec<ColumnBiomeCondition> CODEC = KeyDispatchDataCodec.m_216238_(
            ResourceKey.m_195966_(Registries.f_256952_).listOf().fieldOf("biome_is")
                    .xmap(ColumnBiomeCondition::new, ColumnBiomeCondition::biomes));

    static final boolean SELF_CHECK = Boolean.getBoolean("bsp.columnBiome.selfCheck")
            || "1".equals(System.getenv("BSP_COLUMN_BIOME_SELFCHECK"));

    private static final ThreadLocal<Surface> SURFACE = new ThreadLocal<>();
    private static final Map<ColumnBiomeCondition, Stats> STATS = new ConcurrentHashMap<>();
    private static final AtomicLong CHUNKS = new AtomicLong();
    private static final AtomicInteger LOGGED = new AtomicInteger();

    public ColumnBiomeCondition {
        biomes = List.copyOf(biomes);
    }

    /** The list as ids for the log: "a:b,c:d". */
    String ids() {
        StringBuilder sb = new StringBuilder();
        for (ResourceKey<Biome> k : biomes) {
            sb.append(sb.length() == 0 ? "" : ",").append(k.m_135782_());
        }
        return sb.toString();
    }

    /** Landforms.init: the self-check's summary when the server stops. */
    static void init() {
        if (SELF_CHECK) {
            BonsSpaceProgram.LOG.info("Bons Space Program: column_biome self-check ON (every answer also asked of vanilla's biome test)");
            MinecraftForge.EVENT_BUS.addListener(ColumnBiomeCondition::stopping);
        }
    }

    private static void stopping(ServerStoppingEvent event) {
        report("server stopping");
    }

    /** SurfaceBiomesMixin, at the head of SurfaceSystem.buildSurface: this chunk's biome manager, for the call. */
    public static void enter(BiomeManager manager, ChunkAccess chunk) {
        SURFACE.set(new Surface(manager, chunk));
    }

    /** SurfaceBiomesMixin, at its return. */
    public static void leave() {
        Surface s = SURFACE.get();
        SURFACE.remove();
        if (SELF_CHECK && s != null) {
            for (Test t : s.tests) {
                STATS.computeIfAbsent(t.source, k -> new Stats()).add(t);
            }
            if (CHUNKS.incrementAndGet() % 256 == 0) {
                report(CHUNKS.get() + " chunks");
            }
        }
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public SurfaceRules.Condition apply(SurfaceRules.Context context) {
        SurfaceRules.Condition vanilla = SurfaceRules.m_189416_((ResourceKey[]) biomes.toArray(new ResourceKey[0])).apply(context);
        Surface s = SURFACE.get();
        if (s != null && s.chunk != context.f_189540_) {
            s = null;                       // a rule applied outside this chunk's surface pass: vanilla for every block
        }
        Test t = new Test(this, context, vanilla, s);
        if (SELF_CHECK && s != null) {
            s.tests.add(t);
        }
        return t;
    }

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> m_213794_() {
        return CODEC;
    }

    /** The noise biomes one chunk's blocks can choose: 6 x 6 quart columns, every quart height, read on first use. */
    static final class Surface {
        final BiomeManager manager;
        final ChunkAccess chunk;
        final int qx0, qz0, qyMin, levels;
        final Holder<Biome>[] cells;
        final boolean[] read = new boolean[36];
        final List<Test> tests = SELF_CHECK ? new ArrayList<>() : null;

        @SuppressWarnings("unchecked")
        Surface(BiomeManager manager, ChunkAccess chunk) {
            this.manager = manager;
            this.chunk = chunk;
            qx0 = (chunk.m_7697_().m_45604_() - 2) >> 2;      // the lowest quart column a block of the chunk can choose
            qz0 = (chunk.m_7697_().m_45605_() - 2) >> 2;
            int minY = chunk.m_141937_(), maxY = chunk.m_151558_() - 1;
            qyMin = (minY - 2) >> 2;
            levels = ((maxY - 2) >> 2) + 1 - qyMin + 1;     // up to the upper cell of the top block
            cells = (Holder<Biome>[]) new Holder[36 * levels];
        }

        Holder<Biome> cell(int jx, int jz, int level) {
            int q = jx * 6 + jz;
            if (!read[q]) {
                for (int l = 0; l < levels; l++) {
                    cells[q * levels + l] = manager.m_204210_(qx0 + jx, qyMin + l, qz0 + jz);
                }
                read[q] = true;
            }
            return cells[q * levels + level];
        }
    }

    private static final byte UNKNOWN = 0, IN = 1, OUT = 2, MIXED = 3, VANILLA = 4;

    private static final class Test implements SurfaceRules.Condition {
        final ColumnBiomeCondition source;
        final SurfaceRules.Context context;
        final SurfaceRules.Condition vanilla;
        final Surface surface;
        final Predicate<ResourceKey<Biome>> test;
        final byte[] quart = new byte[36];
        final byte[] cell;
        int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE, ix, iz;
        byte column;
        long tests, byColumn, byCell, byVanilla, disagreements, columns, columnsByColumn, columnsByCell;

        Test(ColumnBiomeCondition source, SurfaceRules.Context context, SurfaceRules.Condition vanilla, Surface surface) {
            this.source = source;
            this.context = context;
            this.vanilla = vanilla;
            this.surface = surface;
            this.test = Set.copyOf(source.biomes)::contains;          // vanilla's predicate, built the same way
            this.cell = surface == null ? null : new byte[36 * surface.levels];
        }

        /** IN or OUT when the test gives that answer at every height of quart column (jx, jz), else MIXED. */
        private byte quartColumn(int jx, int jz) {
            int q = jx * 6 + jz;
            byte s = quart[q];
            if (s == UNKNOWN) {
                boolean any = false, all = true;
                int levels = surface.levels, base = q * levels;
                for (int l = 0; l < levels; l++) {
                    boolean in = surface.cell(jx, jz, l).m_203425_(test);
                    cell[base + l] = in ? IN : OUT;
                    any |= in;
                    all &= in;
                }
                s = all ? IN : any ? MIXED : OUT;
                quart[q] = s;
            }
            return s;
        }

        @Override
        public boolean m_183475_() {
            if (surface == null) {
                if (SELF_CHECK) {
                    tests++;
                    byVanilla++;
                }
                return vanilla.m_183475_();
            }
            int x = context.f_189546_, z = context.f_189547_;
            if (x != lastX || z != lastZ) {
                lastX = x;
                lastZ = z;
                ix = ((x - 2) >> 2) - surface.qx0;
                iz = ((z - 2) >> 2) - surface.qz0;
                if (ix < 0 || ix > 4 || iz < 0 || iz > 4) {
                    column = VANILLA;           // not a block of this chunk
                } else {
                    byte a = quartColumn(ix, iz), b = quartColumn(ix + 1, iz), c = quartColumn(ix, iz + 1), d = quartColumn(ix + 1, iz + 1);
                    column = a != MIXED && a == b && a == c && a == d ? a : MIXED;
                }
                if (SELF_CHECK) {
                    columns++;
                    if (column == IN || column == OUT) {
                        columnsByColumn++;
                    } else if (column == MIXED) {
                        columnsByCell++;
                    }
                }
            }
            if (column == IN || column == OUT) {
                boolean answer = column == IN;
                if (SELF_CHECK) {
                    tests++;
                    byColumn++;
                    check(answer);
                }
                return answer;
            }
            if (column == MIXED) {
                int levels = surface.levels;
                int level = ((context.f_189557_ - 2) >> 2) - surface.qyMin;
                if (level >= 0 && level + 1 < levels) {
                    int a = (ix * 6 + iz) * levels + level, b = ((ix + 1) * 6 + iz) * levels + level;
                    int c = (ix * 6 + iz + 1) * levels + level, d = ((ix + 1) * 6 + iz + 1) * levels + level;
                    byte v = cell[a];
                    if (cell[a + 1] == v && cell[b] == v && cell[b + 1] == v && cell[c] == v && cell[c + 1] == v
                            && cell[d] == v && cell[d + 1] == v) {
                        boolean answer = v == IN;
                        if (SELF_CHECK) {
                            tests++;
                            byCell++;
                            check(answer);
                        }
                        return answer;
                    }
                }
            }
            if (SELF_CHECK) {
                tests++;
                byVanilla++;
            }
            return vanilla.m_183475_();
        }

        private void check(boolean answer) {
            if (vanilla.m_183475_() != answer) {
                disagreements++;
                if (LOGGED.incrementAndGet() <= 20) {
                    BonsSpaceProgram.LOG.warn("Bons Space Program: column_biome DISAGREES with vanilla at {} {} {}: {} vs {} [{}]",
                            context.f_189546_, context.f_189557_, context.f_189547_, answer, !answer, source.ids());
                }
            }
        }
    }

    private static final class Stats {
        final LongAdder tests = new LongAdder(), byColumn = new LongAdder(), byCell = new LongAdder(),
                byVanilla = new LongAdder(), disagreements = new LongAdder(), columns = new LongAdder(),
                columnsByColumn = new LongAdder(), columnsByCell = new LongAdder(), chunks = new LongAdder();

        void add(Test t) {
            tests.add(t.tests);
            byColumn.add(t.byColumn);
            byCell.add(t.byCell);
            byVanilla.add(t.byVanilla);
            disagreements.add(t.disagreements);
            columns.add(t.columns);
            columnsByColumn.add(t.columnsByColumn);
            columnsByCell.add(t.columnsByCell);
            chunks.increment();
        }
    }

    private static void report(String when) {
        for (Map.Entry<ColumnBiomeCondition, Stats> e : STATS.entrySet()) {
            Stats s = e.getValue();
            long cols = Math.max(1, s.columns.sum());
            BonsSpaceProgram.LOG.info("Bons Space Program: column_biome self-check ({}) [{}]: {} tests, {} by column, {} by cell, {} by vanilla, "
                            + "{} DISAGREEMENTS; {} chunks, {} columns, {} answered by column ({} %), {} by cell or vanilla",
                    when, e.getKey().ids(), s.tests.sum(), s.byColumn.sum(), s.byCell.sum(), s.byVanilla.sum(),
                    s.disagreements.sum(), s.chunks.sum(), s.columns.sum(), s.columnsByColumn.sum(),
                    String.format("%.2f", 100.0 * s.columnsByColumn.sum() / cols), s.columnsByCell.sum());
        }
    }
}
