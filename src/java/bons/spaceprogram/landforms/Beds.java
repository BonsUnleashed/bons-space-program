package bons.spaceprogram.landforms;

import bons.spaceprogram.BonsSpaceProgram;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppingEvent;

/**
 * Surface rule {@code bons_space_program:beds} (2.6.18, the Mars surface cost pass of 2026-11-23): horizontal layers
 * of rock (or anything else) in ONE rule call per block, where a data pack needs a tree of y tests.
 *
 * <pre>
 * {"type": "bons_space_program:beds",
 *  "anchors":     [a0, a1, ..., a(n-2)],      top down, absolute y
 *  "multipliers": [m0, m1, ..., m(n-2)],      each boundary's surface-depth multiplier
 *  "leaves":      [rule0, rule1, ..., rule(n-1)],
 *  "tree":        rule (optional)}
 * </pre>
 *
 * Boundary i is vanilla's {@code y_above(anchor_i, multiplier_i)}: a block is at or above it when
 * {@code blockY >= anchor_i + surfaceDepth * multiplier_i} (SurfaceRules$YConditionSource without stone depth; the
 * surface depth is the column's, Context.surfaceDepth). Leaf i takes the blocks at or above boundary i and below
 * boundary i - 1 (leaf 0: everything at or above boundary 0; the last leaf: everything below boundary n - 2), and its
 * rule decides the block (a leaf may give nothing: the beds rule then gives nothing, as a band gap does).
 *
 * <p>Why it is the same as the tree of y tests it replaces. A tree that asks "y >= boundary k?" and goes up (leaves
 * 0..k) or down (leaves k+1..) is a search for the first leaf whose boundary the block reaches. When the column's
 * boundaries are in order (each at or below the one above, for this column's surface depth) that predicate is monotone
 * down the list, every search order finds the same leaf, and this rule finds it by bisection (and keeps the last leaf
 * and its y range: the surface pass walks a column top down). Where a column's boundaries are not in order (a surface
 * depth outside what the layers were made for) the rule asks "tree", the original tree itself, so the answer is the
 * tree's for every block by construction; without a tree it takes the first leaf from the top whose boundary the
 * block reaches. Every leaf gets the same context as in the tree.
 *
 * <p>Self-check for rigs, off by default: system property {@code bsp.beds.selfCheck=true} or environment variable
 * {@code BSP_BEDS_SELFCHECK=1}: every answer is also asked of the tree and the two are compared (the first 20
 * disagreements logged with their block); counts every 2^24 blocks and when the server stops.
 */
public record Beds(List<Integer> anchors, List<Integer> multipliers, List<SurfaceRules.RuleSource> leaves,
                   Optional<SurfaceRules.RuleSource> tree) implements SurfaceRules.RuleSource {
    public static final KeyDispatchDataCodec<Beds> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.<Beds>mapCodec(i -> i.group(
            Codec.INT.listOf().fieldOf("anchors").forGetter(Beds::anchors),
            Codec.INT.listOf().fieldOf("multipliers").forGetter(Beds::multipliers),
            SurfaceRules.RuleSource.f_189682_.listOf().fieldOf("leaves").forGetter(Beds::leaves),
            SurfaceRules.RuleSource.f_189682_.optionalFieldOf("tree").forGetter(Beds::tree)
    ).apply(i, Beds::new)).flatXmap(Beds::validate, Beds::validate));

    static final boolean SELF_CHECK = Boolean.getBoolean("bsp.beds.selfCheck") || "1".equals(System.getenv("BSP_BEDS_SELFCHECK"));
    private static final LongAdder ASKED = new LongAdder(), BY_SEARCH = new LongAdder(), BY_TREE = new LongAdder(),
            CHECKED = new LongAdder(), DISAGREE = new LongAdder();
    private static final AtomicInteger LOGGED = new AtomicInteger();

    public Beds {
        anchors = List.copyOf(anchors);
        multipliers = List.copyOf(multipliers);
        leaves = List.copyOf(leaves);
    }

    private static DataResult<Beds> validate(Beds b) {
        if (b.leaves.isEmpty() || b.anchors.size() != b.leaves.size() - 1 || b.multipliers.size() != b.anchors.size()) {
            return DataResult.error(() -> "beds: " + b.leaves.size() + " leaves need " + Math.max(0, b.leaves.size() - 1)
                    + " anchors and as many multipliers (got " + b.anchors.size() + " and " + b.multipliers.size() + ")");
        }
        return DataResult.success(b);
    }

    /** Landforms.init: the self-check's summary when the server stops. */
    static void init() {
        if (SELF_CHECK) {
            BonsSpaceProgram.LOG.info("Bons Space Program: beds self-check ON (every answer also asked of the rule's tree)");
            MinecraftForge.EVENT_BUS.addListener(Beds::stopping);
        }
    }

    private static void stopping(ServerStoppingEvent event) {
        report("server stopping");
    }

    private static void report(String when) {
        BonsSpaceProgram.LOG.info("Bons Space Program: beds self-check ({}): {} blocks asked, {} by bisection, {} by the tree "
                        + "(boundaries out of order), {} compared with the tree, {} DISAGREEMENTS",
                when, ASKED.sum(), BY_SEARCH.sum(), BY_TREE.sum(), CHECKED.sum(), DISAGREE.sum());
    }

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.RuleSource> m_213795_() {
        return CODEC;
    }

    @Override
    public SurfaceRules.SurfaceRule apply(SurfaceRules.Context context) {
        int n = leaves.size();
        int[] a = new int[n - 1], m = new int[n - 1];
        for (int k = 0; k < n - 1; k++) {
            a[k] = anchors.get(k);
            m[k] = multipliers.get(k);
        }
        SurfaceRules.SurfaceRule[] rules = new SurfaceRules.SurfaceRule[n];
        for (int k = 0; k < n; k++) {
            rules[k] = leaves.get(k).apply(context);
        }
        return new Rule(context, a, m, rules, tree.isPresent() ? tree.get().apply(context) : null);
    }

    /** One chunk's rule: the boundaries of the current surface depth, the last leaf found and its y range. */
    private static final class Rule implements SurfaceRules.SurfaceRule {
        final SurfaceRules.Context context;
        final int[] anchor, mult, bound;
        final SurfaceRules.SurfaceRule[] leaves;
        final SurfaceRules.SurfaceRule tree;
        int depth = Integer.MIN_VALUE, last = -1, lo, hi;
        boolean ordered;

        Rule(SurfaceRules.Context context, int[] anchor, int[] mult, SurfaceRules.SurfaceRule[] leaves, SurfaceRules.SurfaceRule tree) {
            this.context = context;
            this.anchor = anchor;
            this.mult = mult;
            this.bound = new int[anchor.length];
            this.leaves = leaves;
            this.tree = tree;
        }

        @Override
        public BlockState m_183550_(int x, int y, int z) {
            int d = context.f_189548_;
            if (d != depth) {
                depth = d;
                last = -1;
                ordered = true;
                for (int k = 0; k < bound.length; k++) {
                    bound[k] = anchor[k] + d * mult[k];
                    if (k > 0 && bound[k] > bound[k - 1]) {
                        ordered = false;
                    }
                }
            }
            BlockState out;
            if (ordered || tree == null) {
                int leaf;
                if (last >= 0 && y >= lo && y < hi) {
                    leaf = last;
                } else if (ordered) {
                    int l = 0, h = leaves.length - 1;             // the first leaf whose boundary the block reaches
                    while (l < h) {
                        int mid = (l + h) >>> 1;
                        if (y >= bound[mid]) {
                            h = mid;
                        } else {
                            l = mid + 1;
                        }
                    }
                    leaf = l;
                    last = l;
                    lo = l < bound.length ? bound[l] : Integer.MIN_VALUE;
                    hi = l > 0 ? bound[l - 1] : Integer.MAX_VALUE;
                } else {
                    leaf = 0;
                    while (leaf < bound.length && y < bound[leaf]) {
                        leaf++;
                    }
                }
                out = leaves[leaf].m_183550_(x, y, z);
                if (SELF_CHECK) {
                    ASKED.increment();
                    BY_SEARCH.increment();
                    if (tree != null) {
                        check(out, tree.m_183550_(x, y, z), x, y, z);
                    }
                }
            } else {
                out = tree.m_183550_(x, y, z);
                if (SELF_CHECK) {
                    ASKED.increment();
                    BY_TREE.increment();
                }
            }
            return out;
        }

        private void check(BlockState mine, BlockState theirs, int x, int y, int z) {
            CHECKED.increment();
            if (mine != theirs) {
                DISAGREE.increment();
                if (LOGGED.incrementAndGet() <= 20) {
                    BonsSpaceProgram.LOG.warn("Bons Space Program: beds DISAGREES with its tree at {} {} {} (surface depth {}): {} vs {}",
                            x, y, z, depth, mine, theirs);
                }
            }
            if ((CHECKED.sum() & 0xFFFFFF) == 0) {
                report(CHECKED.sum() + " blocks");
            }
        }
    }
}
