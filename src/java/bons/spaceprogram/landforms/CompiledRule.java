package bons.spaceprogram.landforms;

import bons.spaceprogram.BonsSpaceProgram;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppingEvent;

/**
 * Surface rule {@code bons_space_program:compiled} {@code {"rule": <rule>}} (2.6.18, the Mars cost pass of 2026-11-23):
 * gives every block exactly what its rule gives, asked the cheap way.
 *
 * <p>The game asks a surface rule for every default block of a chunk (on Mars about 50,000 a chunk), and every node of
 * the rule is an object: a sequence calls its rules one by one, a test rule calls its condition, a condition is a lazy
 * object that checks its cache stamp and computes. On Mars those calls, not the tests themselves, were most of the
 * surface stage (a stone depth or a y test is one integer comparison). This rule compiles the tree once into ONE list of
 * instructions with forward jumps, the classic compilation of short-circuit evaluation (work/linear_proto.py of lane
 * mars_a3 is the same compiler in Python, checked against the tree on random contexts):
 * <pre>
 *   rule(block)           RET state
 *   rule(other rule)      CALL the game's own object (beds, ...): its block, or on to the fail target
 *   rule(test rule c, r)  cond(c, true: fall through, false: the fail target), then rule(r)
 *   rule(sequence r1..n)  rule(r1, fail: start of r2) ... rule(rn, the sequence's fail target)
 *   cond(not c)           cond(c) with the two targets swapped
 *   cond(any_of c1..n)    c1..c(n-1): true -> the true target, false -> on; cn: both targets
 *   cond(test)            one instruction, jump if false or jump if true, falling through to what follows
 * </pre>
 * Every jump goes forward, so each instruction runs at most once per block, and the tests run in exactly the tree's
 * order (the game's order). A test that the block's y alone decides (y_above without a surface-depth term or stone
 * depth, the vertical gradient outside its band) is not even dispatched: a skip table built once per world (Skip) gives,
 * for each y and instruction, the first instruction y does not decide (the giants task, 2026-11-23: a giant's block
 * dispatches about 2 of its 7 tests). With it, a per-column segment cache: a block whose path asked only tests that y
 * alone or the column decides gives the answer of every block of its column between the same two y thresholds (a
 * giant's column runs the program for about one block in seven). Both only for short programs
 * (SKIP_MAX_INSTRUCTIONS; Mars' 405 instructions run the plain loop). The tests:
 * <ul>
 *   <li>stone_depth without a secondary range, y_above (any anchor: vanilla resolves it with the context's
 *       WorldGenerationContext for every test; here once per chunk) and the engine's top_run and interior natively with
 *       vanilla's / the engine's formulas (SurfaceRules$StoneDepthCheck: {@code depth <= 1 + offset (+ surface depth)};
 *       $YCondition: {@code blockY (+ stone depth above) >= anchor + surface depth x multiplier}), from the same
 *       context fields;</li>
 *   <li>noise_threshold natively (the giants task, 2026-11-23): vanilla's NoiseThresholdCondition is a LazyXZCondition
 *       that reads {@code noise.getValue(blockX, 0, blockZ)} of the world's noise once per column and tests
 *       {@code min <= v <= max}; here the value is read once per column per NOISE (the same call on the same
 *       RandomState noise, so the same double) and every threshold on that noise tests it (a giant's deck asks three
 *       bands of one noise: one read instead of three);</li>
 *   <li>the engine's landform natively the same way: one read per column per (function, y) shared by every landform
 *       condition on that function (LandformCondition#sameRead: the function is pure, a SinglePointContext read);</li>
 *   <li>vertical_gradient natively outside its band ({@code y <= true_at_and_below}: true, {@code y >= false_at_and_above}:
 *       false, as vanilla's VerticalGradientCondition decides before its random; the anchors resolved once per chunk);
 *       inside the band the game's own object is asked;</li>
 *   <li>conditions whose class answers per column (vanilla's steep and hole are LazyXZConditions; the engine's slope
 *       caches by column) are asked once per column, when a block of the column first reaches them;</li>
 *   <li>every other condition (biome, column_biome, water, temperature, ...) and every other rule (beds, ...) is
 *       vanilla's / the engine's own object, made once per chunk from the same source as the game does, and asked
 *       exactly where the game would ask it (three call sites, one per class family, so each sees one class).</li>
 * </ul>
 * In the surface pass (not for a carver's top material: a CarvingContext) an answer that IS the default block is given
 * as no answer: SurfaceSystem.buildSurface asks the rule only for the default block and writes a non-null answer back,
 * so writing the default block over itself changes nothing, and leaving it costs nothing (the giants' decks: a third of
 * their gas keeps its block).
 *
 * <p>The program is compiled once per rule instance (the settings' own object). Self-check for rigs, off by default:
 * system property {@code bsp.compiled.selfCheck=true} or environment variable {@code BSP_COMPILED_SELFCHECK=1}: every
 * block is also asked of the wrapped rule as the game builds it, and the two blocks compared (the first 20
 * disagreements logged); counts every 2^24 blocks and when the server stops.
 *
 * <p><b>The deep fill</b> (optional {@code "deep_fill": {"at_y", "from_y", "to_y", "state"}}; lane giants_deep, the
 * levers task of 2026-11-23): the gas giants' deep is one block in every position from y -63 to -9 (the unbreakable
 * core block, under the sea band). SurfaceSystem.buildSurface visits every y of every column from the column's top down
 * to the bottom of the world, and a solid block costs it more than air: a stone-depth scan down the whole run (once per
 * run, 56 blocks deeper here), a fluid test and a context update per block, and a rule call plus a locked write for
 * every default block (the old floor y -63..-55). So the giants' noise leaves that box as AIR (their noise settings: the
 * floor term solid at y -64 only, sea level -64 and air as the fluid, as before the 2.6.18 deep), and this rule fills it
 * when the surface pass has visited every column: at its call for the chunk's last column (local x 15, z 15; vanilla's
 * loop runs x outer, z inner) at {@code at_y} (the world's bottom layer, always the default block there, painted by the
 * rule as before: markers or core), every AIR block from {@code from_y} to {@code to_y} of the chunk becomes
 * {@code state}, section by section (each section the box reaches rebuilt with the state as its base block and the
 * old blocks copied over it where they are not the state and not air of the box: see fillDeep; one thread owns a
 * chunk in this stage). Nothing else is written, no answer of the rule changes, and the box is the
 * block it was before in every position (the core). What the surface pass asks there stays as before: the giants' rule
 * reads no stone depth below a block and none above at the bottom layer, so air in the box changes no answer. The
 * heightmaps are not touched: the sea band above the box is solid in every column, so no heightmap ever stands in the
 * box (the noise stage's and the rule's writes keep them as they were), and light is computed from the blocks after
 * this stage (INITIALIZE_LIGHT). In another loop order the fill still writes only air; columns visited after it just
 * see the core, as before. Never in a carver's context.
 */
public final class CompiledRule implements SurfaceRules.RuleSource {
    public static final KeyDispatchDataCodec<CompiledRule> CODEC = KeyDispatchDataCodec.m_216238_(
            RecordCodecBuilder.<CompiledRule>mapCodec(i -> i.group(
                    SurfaceRules.RuleSource.f_189682_.fieldOf("rule").forGetter((CompiledRule c) -> c.rule),
                    DeepFill.CODEC.optionalFieldOf("deep_fill").forGetter((CompiledRule c) -> Optional.ofNullable(c.fill))
            ).apply(i, (r, f) -> new CompiledRule(r, f.orElse(null)))));

    /** The deep fill (see the class comment): at the chunk's last column's call at {@code atY}, every air block of the
     *  chunk from {@code fromY} to {@code toY} becomes {@code state}. */
    public record DeepFill(int atY, int fromY, int toY, BlockState state) {
        public static final Codec<DeepFill> CODEC = RecordCodecBuilder.<DeepFill>create(i -> i.group(
                Codec.INT.fieldOf("at_y").forGetter(DeepFill::atY),
                Codec.INT.fieldOf("from_y").forGetter(DeepFill::fromY),
                Codec.INT.fieldOf("to_y").forGetter(DeepFill::toY),
                BlockState.f_61039_.fieldOf("state").forGetter(DeepFill::state)
        ).apply(i, DeepFill::new)).comapFlatMap(DeepFill::valid, f -> f);

        private static DataResult<DeepFill> valid(DeepFill f) {
            return f.fromY() <= f.toY() && (f.atY() < f.fromY() || f.atY() > f.toY()) ? DataResult.success(f)
                    : DataResult.error(() -> "deep_fill: from_y must be <= to_y and at_y outside them");
        }
    }

    static final boolean SELF_CHECK = Boolean.getBoolean("bsp.compiled.selfCheck") || "1".equals(System.getenv("BSP_COMPILED_SELFCHECK"));
    private static final LongAdder ASKED = new LongAdder(), DISAGREE = new LongAdder(), KEPT = new LongAdder();
    /** The deep fill's counts (reported with the self-check): surface passes of a rule with a fill, chunks filled,
     *  blocks written, blocks of the box that were not air (left as they were). */
    private static final LongAdder FILL_PASSES = new LongAdder(), FILLED = new LongAdder(), FILL_WRITTEN = new LongAdder(),
            FILL_NOT_AIR = new LongAdder();
    private static final AtomicInteger LOGGED = new AtomicInteger();
    /** Vanilla conditions that are LazyXZConditions (answered per column), by class. */
    private static final Set<String> XZ_CLASSES = Set.of(
            "net.minecraft.world.level.levelgen.SurfaceRules$Steep",
            "net.minecraft.world.level.levelgen.SurfaceRules$Hole");
    private static final String VANILLA_BIOME = "net.minecraft.world.level.levelgen.SurfaceRules$BiomeConditionSource";

    /**
     * Instruction kinds. A test's opcode is kind x 2 + polarity: polarity 0 jumps when the test is false (and falls
     * through when true), 1 jumps when it is true.
     */
    static final int K_FLOOR = 0, K_CEIL = 1, K_Y = 2, K_YA = 3, K_TOPRUN = 4, K_INTERIOR = 5, K_XZ = 6, K_COLBIOME = 7,
            K_VBIOME = 8, K_COND = 9, K_JMP = 10, K_RET = 11, K_CALL = 12, K_NULL = 13, K_NOISE = 14, K_LAND = 15, K_VG = 16;
    static final int NEXT = -1;

    final SurfaceRules.RuleSource rule;
    /** The deep fill, or null (the rule as before). */
    final DeepFill fill;
    private volatile Program program;

    CompiledRule(SurfaceRules.RuleSource rule, DeepFill fill) {
        this.rule = rule;
        this.fill = fill;
    }

    /** Landforms.init: the self-check's summary when the server stops. */
    static void init() {
        if (SELF_CHECK) {
            BonsSpaceProgram.LOG.info("Bons Space Program: compiled surface rule self-check ON (every block also asked of the wrapped rule)");
            MinecraftForge.EVENT_BUS.addListener(CompiledRule::stopping);
        }
    }

    private static void stopping(ServerStoppingEvent event) {
        report("server stopping");
    }

    private static void report(String when) {
        BonsSpaceProgram.LOG.info("Bons Space Program: compiled surface rule self-check ({}): {} blocks compared, {} DISAGREEMENTS; {} answered with the default block (left in place)",
                when, ASKED.sum(), DISAGREE.sum(), KEPT.sum());
        BonsSpaceProgram.LOG.info("Bons Space Program: deep fill ({}): {} surface passes with a fill, {} chunks filled, {} blocks written, {} blocks of the box not air (left)",
                when, FILL_PASSES.sum(), FILLED.sum(), FILL_WRITTEN.sum(), FILL_NOT_AIR.sum());
    }

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.RuleSource> m_213795_() {
        return CODEC;
    }

    private Program program() {
        Program p = program;
        if (p == null) {
            synchronized (this) {
                p = program;
                if (p == null) {
                    Builder b = new Builder();
                    int fail = b.newLabel();
                    b.rule(rule, fail);
                    b.place(fail);
                    b.emit(K_NULL << 1, 0, 0, 0);
                    p = b.build();
                    program = p;
                }
            }
        }
        return p;
    }

    @Override
    public SurfaceRules.SurfaceRule apply(SurfaceRules.Context context) {
        Program p = program();
        SurfaceRules.SurfaceRule[] rules = new SurfaceRules.SurfaceRule[p.opaqueRules.length];
        for (int k = 0; k < rules.length; k++) {
            rules[k] = p.opaqueRules[k].apply(context);
        }
        SurfaceRules.Condition[] conds = new SurfaceRules.Condition[p.opaqueConds.length];
        for (int k = 0; k < conds.length; k++) {
            conds[k] = p.opaqueConds[k].apply(context);
        }
        // the deep fill: in the surface pass only (a carver's context never fills)
        DeepFill f = fill != null && !(context.f_189544_ instanceof CarvingContext) ? fill : null;
        if (f != null) {
            FILL_PASSES.increment();
        }
        return new Run(p, context, rules, conds, SELF_CHECK ? rule.apply(context) : null, f);
    }

    /** The compiled program: one instruction per index (opcode, three operands, two double operands, jump target). */
    static final class Program {
        int[] op, a, b, c, jmp;
        double[] lo, hi;
        BlockState[] states;
        SurfaceRules.RuleSource[] opaqueRules;
        SurfaceRules.ConditionSource[] opaqueConds;
        VerticalAnchor[] anchors;
        List<ResourceKey<NormalNoise.NoiseParameters>> noises;
        LandformCondition[] lands;
        /** The skip table of the world this rule runs in (one world per settings object; built once, then shared). */
        volatile Skip skip;
    }

    /**
     * The skip table (the giants task, 2026-11-23): for each y of the chunk's build height and each instruction, the
     * first instruction reached from it that y alone does not decide. A test decided by y alone: y_above with no
     * surface-depth term and no stone depth ({@code blockY >= anchor}), the vertical gradient outside its band. The
     * table follows those tests (and jumps) at build time, so the loop dispatches only the tests whose answer depends on
     * more than y (a giant's block: about 2 of 7). Jumps go forward, so it is built backwards in one pass per y.
     */
    static final class Skip {
        final int minY, height, segments;
        final int[] anchors, table, segOf;

        Skip(int minY, int height, int[] anchors, int[] table, int[] segOf, int segments) {
            this.minY = minY;
            this.height = height;
            this.anchors = anchors;
            this.table = table;
            this.segOf = segOf;
            this.segments = segments;
        }
    }

    /**
     * Programs longer than this run the plain loop: a skip table row per y is the program's length (Mars: 405
     * instructions, rows that do not stay in cache, and few of its dispatched tests are y-only: 20.9 -> 18.5 per block,
     * the surface stage +9 % in the giants job 2), so the table and the segment cache are for the short programs of the
     * giants (23-67 instructions), whose blocks meet the y tests first.
     */
    static final int SKIP_MAX_INSTRUCTIONS = 128;

    static Skip skip(Program p, int minY, int height, int[] anchorY) {
        Skip s = p.skip;
        if (s != null && s.minY == minY && s.height == height && Arrays.equals(s.anchors, anchorY)) {
            return s;
        }
        int n = p.op.length;
        // the segments: between two consecutive y where a test decided by y alone changes its answer, every such test
        // answers the same (y_above: at its anchor; the gradient: just above true_at_and_below and at false_at_and_above)
        java.util.TreeSet<Integer> bounds = new java.util.TreeSet<>();
        for (int pc = 0; pc < n; pc++) {
            int k = p.op[pc] >> 1;
            if (k == K_Y && p.b[pc] == 0 && p.c[pc] == 0) {
                bounds.add(p.a[pc]);
            } else if (k == K_YA && p.b[pc] == 0 && p.c[pc] == 0) {
                bounds.add(anchorY[p.a[pc]]);
            } else if (k == K_VG) {
                bounds.add(anchorY[p.a[pc]] + 1);
                bounds.add(anchorY[p.b[pc]]);
            }
        }
        int[] segOf = new int[height];
        for (int yi = 0; yi < height; yi++) {
            segOf[yi] = bounds.headSet(minY + yi, true).size();          // the number of bounds at or below y
        }
        int[] t = new int[n * height];
        for (int yi = 0; yi < height; yi++) {
            int y = minY + yi, base = yi * n;
            for (int pc = n - 1; pc >= 0; pc--) {
                int o = p.op[pc], k = o >> 1, decided = -1;
                if (k == K_JMP) {
                    t[base + pc] = t[base + p.jmp[pc]];
                    continue;
                }
                if (k == K_Y && p.b[pc] == 0 && p.c[pc] == 0) {
                    decided = y >= p.a[pc] ? 1 : 0;
                } else if (k == K_YA && p.b[pc] == 0 && p.c[pc] == 0) {
                    decided = y >= anchorY[p.a[pc]] ? 1 : 0;
                } else if (k == K_VG) {
                    decided = y <= anchorY[p.a[pc]] ? 1 : (y >= anchorY[p.b[pc]] ? 0 : -1);
                }
                if (decided < 0) {
                    t[base + pc] = pc;
                } else {
                    int next = (decided == 1) == ((o & 1) != 0) ? p.jmp[pc] : pc + 1;
                    t[base + pc] = t[base + next];
                }
            }
        }
        s = new Skip(minY, height, anchorY.clone(), t, segOf, bounds.size() + 1);
        p.skip = s;
        return s;
    }

    static final class Builder {
        final List<int[]> code = new ArrayList<>();
        final List<double[]> range = new ArrayList<>();
        final List<Integer> labels = new ArrayList<>();
        final List<int[]> fixups = new ArrayList<>();
        final List<BlockState> states = new ArrayList<>();
        final List<SurfaceRules.RuleSource> opaqueRules = new ArrayList<>();
        final List<SurfaceRules.ConditionSource> opaqueConds = new ArrayList<>();
        final List<VerticalAnchor> anchors = new ArrayList<>();
        final List<ResourceKey<NormalNoise.NoiseParameters>> noises = new ArrayList<>();
        final List<LandformCondition> lands = new ArrayList<>();
        double leafLo, leafHi;

        int newLabel() {
            labels.add(-1);
            return labels.size() - 1;
        }

        void place(int label) {
            labels.set(label, code.size());
        }

        int emit(int op, int a, int b, int c) {
            code.add(new int[]{op, a, b, c, 0});
            range.add(new double[]{leafLo, leafHi});
            leafLo = 0;
            leafHi = 0;
            return code.size() - 1;
        }

        void jumpTo(int instr, int label) {
            fixups.add(new int[]{instr, label});
        }

        /** Code that gives the rule's block, or continues at label fail when the rule gives nothing. */
        void rule(SurfaceRules.RuleSource r, int fail) {
            if (r instanceof SurfaceRules.SequenceRuleSource s) {
                List<SurfaceRules.RuleSource> kids = s.f_189697_();
                if (kids.isEmpty()) {
                    jumpTo(emit(K_JMP << 1, 0, 0, 0), fail);
                    return;
                }
                for (int k = 0; k < kids.size() - 1; k++) {
                    int next = newLabel();
                    rule(kids.get(k), next);
                    place(next);
                }
                rule(kids.get(kids.size() - 1), fail);
                return;
            }
            if (r instanceof SurfaceRules.TestRuleSource t) {
                cond(t.f_189808_(), NEXT, fail);
                rule(t.f_189809_(), fail);
                return;
            }
            if (r instanceof SurfaceRules.BlockRuleSource b) {
                states.add(b.f_189512_());
                emit(K_RET << 1, states.size() - 1, 0, 0);
                return;
            }
            opaqueRules.add(r);
            jumpTo(emit(K_CALL << 1, opaqueRules.size() - 1, 0, 0), fail);
        }

        /** Code that continues at label t when the condition holds and at label f when not (NEXT: what follows). */
        void cond(SurfaceRules.ConditionSource c, int t, int f) {
            if (c instanceof SurfaceRules.NotConditionSource n) {
                cond(n.f_189667_(), f, t);
                return;
            }
            if (c instanceof AnyOfCondition any) {
                List<SurfaceRules.ConditionSource> kids = any.conditions();
                if (kids.isEmpty()) {                    // an empty "or" is false
                    if (f != NEXT) {
                        jumpTo(emit(K_JMP << 1, 0, 0, 0), f);
                    }
                    return;
                }
                boolean ownEnd = t == NEXT;
                int end = ownEnd ? newLabel() : t;
                for (int k = 0; k < kids.size() - 1; k++) {
                    cond(kids.get(k), end, NEXT);
                }
                cond(kids.get(kids.size() - 1), ownEnd ? NEXT : t, f);
                if (ownEnd) {
                    place(end);
                }
                return;
            }
            int[] leaf = leaf(c);
            double lo = leafLo, hi = leafHi;
            if (t == NEXT && f == NEXT) {                // asked, and on either way
                int after = newLabel();
                jumpTo(emitLeaf(leaf, 0, lo, hi), after);
                place(after);
            } else if (t == NEXT) {
                jumpTo(emitLeaf(leaf, 0, lo, hi), f);
            } else if (f == NEXT) {
                jumpTo(emitLeaf(leaf, 1, lo, hi), t);
            } else {
                jumpTo(emitLeaf(leaf, 1, lo, hi), t);
                jumpTo(emit(K_JMP << 1, 0, 0, 0), f);
            }
        }

        int emitLeaf(int[] leaf, int polarity, double lo, double hi) {
            leafLo = lo;
            leafHi = hi;
            return emit(leaf[0] << 1 | polarity, leaf[1], leaf[2], leaf[3]);
        }

        /** {kind, a, b, c} of a test; a range test also leaves its bounds in leafLo / leafHi. */
        int[] leaf(SurfaceRules.ConditionSource c) {
            leafLo = 0;
            leafHi = 0;
            if (c instanceof SurfaceRules.StoneDepthCheck s && s.f_202182_() == 0) {
                return new int[]{s.f_189743_() == CaveSurface.CEILING ? K_CEIL : K_FLOOR, 1 + s.f_189740_(), s.f_189741_() ? 1 : 0, 0};
            }
            if (c instanceof SurfaceRules.YConditionSource y) {
                if (y.f_189444_() instanceof VerticalAnchor.Absolute a) {
                    return new int[]{K_Y, a.f_209704_(), y.f_189445_(), y.f_189446_() ? 1 : 0};
                }
                anchors.add(y.f_189444_());
                return new int[]{K_YA, anchors.size() - 1, y.f_189445_(), y.f_189446_() ? 1 : 0};
            }
            if (c instanceof TopRunCondition) {
                return new int[]{K_TOPRUN, 0, 0, 0};
            }
            if (c instanceof InteriorCondition i) {
                return new int[]{K_INTERIOR, 1 + i.floor(), 1 + i.ceiling(), 0};
            }
            if (c instanceof SurfaceRules.NoiseThresholdConditionSource n) {
                int k = noises.indexOf(n.f_189627_());
                if (k < 0) {
                    noises.add(n.f_189627_());
                    k = noises.size() - 1;
                }
                leafLo = n.f_189628_();
                leafHi = n.f_189629_();
                return new int[]{K_NOISE, k, 0, 0};
            }
            if (c instanceof LandformCondition l) {
                int g = -1;
                for (int k = 0; k < lands.size() && g < 0; k++) {
                    if (lands.get(k).sameRead(l)) {
                        g = k;
                    }
                }
                if (g < 0) {
                    lands.add(l);
                    g = lands.size() - 1;
                }
                leafLo = l.min();
                leafHi = l.max();
                return new int[]{K_LAND, g, l.y(), 0};
            }
            if (c instanceof SurfaceRules.VerticalGradientConditionSource v) {
                anchors.add(v.f_189829_());
                int below = anchors.size() - 1;
                anchors.add(v.f_189830_());
                int above = anchors.size() - 1;
                opaqueConds.add(c);
                return new int[]{K_VG, below, above, opaqueConds.size() - 1};
            }
            opaqueConds.add(c);
            String cls = c.getClass().getName();
            int kind = c instanceof SlopeCondition || XZ_CLASSES.contains(cls) ? K_XZ
                    : c instanceof ColumnBiomeCondition ? K_COLBIOME : VANILLA_BIOME.equals(cls) ? K_VBIOME : K_COND;
            return new int[]{kind, opaqueConds.size() - 1, 0, 0};
        }

        Program build() {
            for (int[] fx : fixups) {
                int target = labels.get(fx[1]);
                if (target < 0 || target <= fx[0]) {
                    throw new IllegalStateException("compiled surface rule: a jump that does not go forward");
                }
                code.get(fx[0])[4] = target;
            }
            Program p = new Program();
            int n = code.size();
            p.op = new int[n];
            p.a = new int[n];
            p.b = new int[n];
            p.c = new int[n];
            p.jmp = new int[n];
            p.lo = new double[n];
            p.hi = new double[n];
            for (int k = 0; k < n; k++) {
                int[] ins = code.get(k);
                p.op[k] = ins[0];
                p.a[k] = ins[1];
                p.b[k] = ins[2];
                p.c[k] = ins[3];
                p.jmp[k] = ins[4];
                p.lo[k] = range.get(k)[0];
                p.hi[k] = range.get(k)[1];
            }
            p.states = states.toArray(new BlockState[0]);
            p.opaqueRules = opaqueRules.toArray(new SurfaceRules.RuleSource[0]);
            p.opaqueConds = opaqueConds.toArray(new SurfaceRules.ConditionSource[0]);
            p.anchors = anchors.toArray(new VerticalAnchor[0]);
            p.noises = List.copyOf(noises);
            p.lands = lands.toArray(new LandformCondition[0]);
            return p;
        }
    }

    /** One chunk's program run. */
    private static final class Run implements SurfaceRules.SurfaceRule {
        final Program p;
        final SurfaceRules.Context ctx;
        final SurfaceRules.SurfaceRule[] rules;
        final SurfaceRules.Condition[] conds;
        final SurfaceRules.SurfaceRule tree;
        /**
         * Per column caches, stamped with the column (a new stamp whenever the block's x or z differs from the previous
         * block's: vanilla's LazyXZCondition stamps the same way, by Context.updateXZ): an XZ condition's answer by
         * opaque index, a noise's value by noise, a landform function's value by group; a top_run's height by
         * instruction and column (as TopRunCondition caches it).
         */
        final boolean[] xzValue;
        final int[] xzStamp, topX, topZ, top, noiseStamp, landStamp;
        final double[] noiseValue, landValue;
        final NormalNoise[] noise;
        final DensityFunction[] land;
        /** The non-absolute y anchors resolved for this chunk's generation context, as vanilla resolves them per test. */
        final int[] anchorY;
        /** The default block in the surface pass (an answer that is it is left in place), null for a carver's context. */
        final BlockState keep;
        /** The world's skip table and the build height it covers (null for a long program: the plain loop). */
        final int[] skipTable, segOf;
        final int skipMinY, skipHeight;
        /**
         * The segment cache, per column (with the skip table only): the answer of a block whose path asked nothing but
         * tests decided by y alone (skipped by the table, the same in the whole segment) and per-column tests (noise,
         * landform, steep, hole, slope: the same in the whole column) is the answer of every block of that column and
         * segment. Stamped with the column like the other per-column caches.
         */
        final int[] segStamp;
        final BlockState[] segAnswer;
        int colX = Integer.MIN_VALUE, colZ = Integer.MIN_VALUE, stamp;
        /** The deep fill of this surface pass (null: none, or a carver's context) and whether it has run. */
        final DeepFill fill;
        boolean filled;

        Run(Program p, SurfaceRules.Context ctx, SurfaceRules.SurfaceRule[] rules, SurfaceRules.Condition[] conds, SurfaceRules.SurfaceRule tree,
            DeepFill fill) {
            this.p = p;
            this.ctx = ctx;
            this.rules = rules;
            this.conds = conds;
            this.tree = tree;
            this.fill = fill;
            this.xzValue = new boolean[conds.length];
            this.xzStamp = new int[conds.length];
            int n = p.op.length;
            this.topX = new int[n];
            this.topZ = new int[n];
            this.top = new int[n];
            Arrays.fill(topX, Integer.MIN_VALUE);
            this.anchorY = new int[p.anchors.length];
            for (int k = 0; k < anchorY.length; k++) {
                anchorY[k] = p.anchors[k].m_142322_(ctx.f_189544_);
            }
            this.noise = new NormalNoise[p.noises.size()];
            for (int k = 0; k < noise.length; k++) {
                noise[k] = ctx.f_224614_.m_224560_(p.noises.get(k));
            }
            this.noiseStamp = new int[noise.length];
            this.noiseValue = new double[noise.length];
            this.land = new DensityFunction[p.lands.length];
            for (int k = 0; k < land.length; k++) {
                land[k] = p.lands[k].wired(ctx.f_224614_);
            }
            this.landStamp = new int[land.length];
            this.landValue = new double[land.length];
            this.keep = ctx.f_189544_ instanceof CarvingContext ? null : ctx.f_189535_.f_189904_;
            this.skipMinY = ctx.f_189540_.m_141937_();
            this.skipHeight = ctx.f_189540_.m_141928_();
            if (p.op.length <= SKIP_MAX_INSTRUCTIONS) {
                Skip s = CompiledRule.skip(p, skipMinY, skipHeight, anchorY);
                this.skipTable = s.table;
                this.segOf = s.segOf;
                this.segStamp = new int[s.segments];
                this.segAnswer = new BlockState[s.segments];
            } else {
                this.skipTable = null;
                this.segOf = null;
                this.segStamp = null;
                this.segAnswer = null;
            }
        }

        @Override
        public BlockState m_183550_(int x, int y, int z) {
            if (x != colX || z != colZ) {
                colX = x;
                colZ = z;
                stamp++;
            }
            BlockState out = run(x, y, z);
            if (tree != null) {
                BlockState theirs = tree.m_183550_(x, y, z);
                ASKED.increment();
                if (theirs != out) {
                    DISAGREE.increment();
                    if (LOGGED.incrementAndGet() <= 20) {
                        BonsSpaceProgram.LOG.warn("Bons Space Program: compiled surface rule DISAGREES at {} {} {}: {} vs {}", x, y, z, out, theirs);
                    }
                }
                if (out != null && out == keep) {
                    KEPT.increment();
                }
                if ((ASKED.sum() & 0xFFFFFF) == 0) {
                    report(ASKED.sum() + " blocks");
                }
            }
            if (fill != null && y == fill.atY() && (x & 15) == 15 && (z & 15) == 15 && !filled) {
                fillDeep(fill);                              // the chunk's last column: every column has been visited
            }
            return out == keep ? null : out;
        }

        /**
         * The deep fill (see the class comment): every air block of the chunk from fromY to toY becomes the fill's
         * state. Section by section, without a write per block (the proof job's profile: block-by-block writes cost
         * 0.18-0.25 ms CPU a chunk, two palette resizes and 14,080 writes): each section the box reaches is rebuilt as
         * a new section whose block container starts as the fill's state alone (one palette entry, no data), the old
         * section's blocks copied into it where they are not that state (every block outside the box, and every block
         * of the box that is not air), then put in the chunk's section array in place of the old one, with the old
         * section's biomes; the section constructor counts its blocks. A section the box covers whole and that is all
         * air is not read at all. The blocks are exactly those of writing the state into every air block of the box:
         * only how the section holds them differs (a saved chunk packs its palette from the blocks, so the saved bytes
         * are the same). Nothing holds the old section in this stage: the surface pass reaches the chunk's sections
         * through the chunk (vanilla's BlockColumn) or through the chunk's section array (ModernFix's prefetching
         * column), both at the moment they read or write.
         */
        private void fillDeep(DeepFill f) {
            filled = true;
            ChunkAccess chunk = ctx.f_189540_;
            BlockState state = f.state();
            LevelChunkSection[] sections = chunk.m_7103_();
            int lo = Math.max(f.fromY(), chunk.m_141937_()), hi = Math.min(f.toY(), chunk.m_151558_() - 1);
            long written = 0, notAir = 0;
            for (int sy = lo >> 4; sy <= hi >> 4; sy++) {
                int idx = chunk.m_151566_(sy);
                LevelChunkSection old = sections[idx];
                int y0 = Math.max(lo, sy << 4) & 15, y1 = Math.min(hi, (sy << 4) + 15) & 15;   // the box in this section
                PalettedContainer<BlockState> states = new PalettedContainer<>(Block.f_49791_, state, PalettedContainer.Strategy.f_188137_);
                if (y0 == 0 && y1 == 15 && old.m_188008_()) {
                    written += 4096;                          // all air, all in the box: the state alone
                } else {
                    PalettedContainer<BlockState> from = old.m_63019_();
                    for (int ly = 0; ly < 16; ly++) {
                        boolean box = ly >= y0 && ly <= y1;
                        for (int dz = 0; dz < 16; dz++) {
                            for (int dx = 0; dx < 16; dx++) {
                                BlockState b = from.m_63087_(dx, ly, dz);
                                if (box) {
                                    if (b.m_60795_()) {
                                        written++;            // air in the box: the fill's state (already there)
                                        continue;
                                    }
                                    notAir++;                 // not air in the box: kept as it is
                                }
                                if (b != state) {
                                    states.m_63127_(dx, ly, dz, b);
                                }
                            }
                        }
                    }
                }
                sections[idx] = new LevelChunkSection(states, old.m_187996_());
            }
            FILLED.increment();
            FILL_WRITTEN.add(written);
            FILL_NOT_AIR.add(notAir);
        }

        /**
         * The program for one block. The block's facts are read once (nothing a rule asks writes them). With the skip
         * table every next instruction is looked up for the block's y, so the tests y alone decides are not dispatched
         * (outside the table's height, which the game never asks, the plain walk).
         */
        private BlockState run(int x, int y, int z) {
            final SurfaceRules.Context cx = ctx;
            final int above = cx.f_189560_, below = cx.f_189559_, blockY = cx.f_189557_, depth = cx.f_189548_;
            final int[] op = p.op, a = p.a, b = p.b, c = p.c, jmp = p.jmp, sk = skipTable;
            final int yi = blockY - skipMinY;
            final int base = sk != null && yi >= 0 && yi < skipHeight ? yi * op.length : -1;
            final int seg = base >= 0 ? segOf[yi] : -1;
            if (seg >= 0 && segStamp[seg] == stamp) {
                return segAnswer[seg];                  // a block of this column and segment already answered
            }
            boolean pure = true;                         // only tests the column and segment decide, so far
            int pc = base >= 0 ? sk[base] : 0;
            for (;;) {
                int o = op[pc];
                boolean v;
                switch (o >> 1) {
                    case K_FLOOR:
                        pure = false;
                        v = above <= a[pc] + (b[pc] != 0 ? depth : 0);
                        break;
                    case K_CEIL:
                        pure = false;
                        v = below <= a[pc] + (b[pc] != 0 ? depth : 0);
                        break;
                    case K_Y:
                        pure = false;                    // reached with the table: a surface-depth term or stone depth
                        v = blockY + (c[pc] != 0 ? above : 0) >= a[pc] + depth * b[pc];
                        break;
                    case K_YA:
                        pure = false;
                        v = blockY + (c[pc] != 0 ? above : 0) >= anchorY[a[pc]] + depth * b[pc];
                        break;
                    case K_TOPRUN:
                        pure = false;
                        // TopRunCondition: the height map read once per column, at the first block that asks
                        if (x != topX[pc] || z != topZ[pc]) {
                            top[pc] = cx.f_189540_.m_5885_(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15);
                            topX[pc] = x;
                            topZ[pc] = z;
                        }
                        v = blockY + above - 1 >= top[pc];
                        break;
                    case K_INTERIOR:
                        pure = false;
                        v = above > a[pc] && below > b[pc];
                        break;
                    case K_NOISE: {
                        // vanilla's NoiseThresholdCondition: noise.getValue(blockX, 0, blockZ), min <= v <= max
                        int q = a[pc];
                        if (noiseStamp[q] != stamp) {
                            noiseValue[q] = noise[q].m_75380_(cx.f_189546_, 0.0, cx.f_189547_);
                            noiseStamp[q] = stamp;
                        }
                        double d = noiseValue[q];
                        v = d >= p.lo[pc] && d <= p.hi[pc];
                        break;
                    }
                    case K_LAND: {
                        // LandformCondition.Test: the function at (blockX, y, blockZ), min <= v <= max
                        int q = a[pc];
                        if (landStamp[q] != stamp) {
                            landValue[q] = land[q].m_207386_(new DensityFunction.SinglePointContext(cx.f_189546_, b[pc], cx.f_189547_));
                            landStamp[q] = stamp;
                        }
                        double d = landValue[q];
                        v = d >= p.lo[pc] && d <= p.hi[pc];
                        break;
                    }
                    case K_VG:
                        // VerticalGradientCondition: true at and below, false at and above, the game's random between
                        pure = false;                    // reached with the table: inside the band (a random per block)
                        v = blockY <= anchorY[a[pc]] || (blockY < anchorY[b[pc]] && conds[c[pc]].m_183475_());
                        break;
                    case K_XZ: {
                        int q = a[pc];
                        if (xzStamp[q] != stamp) {
                            xzValue[q] = conds[q].m_183475_();
                            xzStamp[q] = stamp;
                        }
                        v = xzValue[q];
                        break;
                    }
                    case K_COLBIOME:
                        pure = false;
                        v = conds[a[pc]].m_183475_();        // ColumnBiomeCondition only: one class at this call site
                        break;
                    case K_VBIOME:
                        pure = false;
                        v = conds[a[pc]].m_183475_();        // vanilla's biome test only
                        break;
                    case K_COND:
                        pure = false;
                        v = conds[a[pc]].m_183475_();
                        break;
                    case K_JMP:
                        pc = base >= 0 ? sk[base + jmp[pc]] : jmp[pc];
                        continue;
                    case K_RET: {
                        BlockState r = p.states[a[pc]];
                        if (pure && seg >= 0) {
                            segAnswer[seg] = r;
                            segStamp[seg] = stamp;
                        }
                        return r;
                    }
                    case K_CALL: {
                        pure = false;
                        BlockState s = rules[a[pc]].m_183550_(x, y, z);
                        if (s != null) {
                            return s;
                        }
                        pc = base >= 0 ? sk[base + jmp[pc]] : jmp[pc];
                        continue;
                    }
                    default:                                  // K_NULL: the rule gives nothing
                        if (pure && seg >= 0) {
                            segAnswer[seg] = null;
                            segStamp[seg] = stamp;
                        }
                        return null;
                }
                int next = v == ((o & 1) != 0) ? jmp[pc] : pc + 1;
                pc = base >= 0 ? sk[base + next] : next;
            }
        }
    }
}
