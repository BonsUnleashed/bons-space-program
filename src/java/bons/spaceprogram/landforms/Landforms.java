package bons.spaceprogram.landforms;

import bons.spaceprogram.BonsSpaceProgram;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;

/**
 * The landform engine (space sweep 7, A1; the owner 2026-11-22 "DO IT ALL!"): terrain functions that noise cannot make.
 * Six density function types and two surface conditions, all in the bons_space_program namespace:
 *
 * <ul>
 *   <li>{@code crater_field}: craters of any size, with outputs for the height, the distance from the rim, the radius,
 *       the interior, the rays and the age, so each world shapes its own bowls, floors, peaks and rays in data;</li>
 *   <li>{@code landmark}: a shield, dome, basin, massif, storm or polygon at fixed coordinates;</li>
 *   <li>{@code cells}: polygons (troughs between them, or rafts each with its own height and tilt);</li>
 *   <li>{@code lineaments}: long ridges, troughs and one-sided cliffs, straight or bent;</li>
 *   <li>{@code dunes}: dune fields; {@code bands}: a wave across the world along one bearing (belts by latitude);</li>
 *   <li>{@code shared}: evaluates as its argument, mapped once per chunk however often a recipe mentions it (the
 *       mapping walk; see {@link Shared});</li>
 *   <li>surface conditions {@code landform} (a density function inside a range, so the top block follows a shape) and
 *       {@code slope} (steep ground, read from the chunk's height map);</li>
 *   <li>surface condition {@code column_biome}: vanilla's {@code minecraft:biome} with the same answer for every block,
 *       read once per column from the chunk's noise biomes where that is exact (ColumnBiomeCondition; the one part of
 *       the engine with a hook: logistics/mixin/SurfaceBiomesMixin hands it the surface pass's biome manager).</li>
 *   <li>surface rule {@code beds}: horizontal layers (each boundary a y_above with its own surface-depth multiplier, each
 *       layer any rule) in one rule call per block, the tree of y tests it replaces kept for odd columns (see
 *       {@link Beds}); surface condition {@code top_run}: the block is in its column's topmost run of solid blocks
 *       (see {@link TopRunCondition});</li>
 *   <li>surface conditions {@code interior} (deep inside rock both ways, one test for four calls; see
 *       {@link InteriorCondition}) and {@code any_of} (an "or"; see {@link AnyOfCondition}); surface rule
 *       {@code compiled}: its rule compiled once into one list of instructions with forward jumps, the same answer
 *       for every block (see {@link CompiledRule});</li>
 * </ul>
 *
 * Every function depends on x and z only, so a recipe wraps it in {@code minecraft:flat_cache}: it is computed at the
 * 25 column corners of a chunk, not per block. The placement of craters, cells, lines and dunes follows the world
 * seed through a noise the function names ({@code seed_noise}): the game hands every density function its seeded
 * noises, and the function reads three values of it as its seed. No mixin, and nothing the game's own functions do
 * not also need, so Distant Horizons' far generator and any density function optimiser run these like vanilla ones.
 * The maths lives in the *Math classes (no Minecraft types) and is mirrored in
 * projects/space_sweep7_20261122/build/tools/landforms.py for previews outside the game.
 */
public final class Landforms {
    private Landforms() {
    }

    public static final DeferredRegister<Codec<? extends DensityFunction>> FUNCTIONS =
            DeferredRegister.create(Registries.f_256746_, BonsSpaceProgram.MOD_ID);
    public static final DeferredRegister<Codec<? extends SurfaceRules.ConditionSource>> CONDITIONS =
            DeferredRegister.create(Registries.f_256793_, BonsSpaceProgram.MOD_ID);
    /** Surface rules (lane mars_a3, the surface cost pass): Registries.MATERIAL_RULE. */
    public static final DeferredRegister<Codec<? extends SurfaceRules.RuleSource>> RULES =
            DeferredRegister.create(Registries.f_256815_, BonsSpaceProgram.MOD_ID);

    static {
        FUNCTIONS.register("crater_field", () -> CraterField.CODEC.f_216232_());
        FUNCTIONS.register("landmark", () -> Landmark.CODEC.f_216232_());
        FUNCTIONS.register("cells", () -> Cells.CODEC.f_216232_());
        FUNCTIONS.register("lineaments", () -> Lineaments.CODEC.f_216232_());
        FUNCTIONS.register("dunes", () -> Dunes.CODEC.f_216232_());
        FUNCTIONS.register("bands", () -> Bands.CODEC.f_216232_());
        FUNCTIONS.register("shared", () -> Shared.CODEC.f_216232_());   // lane mars_a3, cost pass: see Shared
        CONDITIONS.register("landform", () -> LandformCondition.CODEC.f_216232_());
        CONDITIONS.register("slope", () -> SlopeCondition.CODEC.f_216232_());
        // space sweep 7, lane outer_engine (second pass): vanilla's biome test answered per column where that is exact
        CONDITIONS.register("column_biome", () -> ColumnBiomeCondition.CODEC.f_216232_());
        RULES.register("beds", () -> Beds.CODEC.f_216232_());            // lane mars_a3, surface cost pass: see Beds
        CONDITIONS.register("top_run", () -> TopRunCondition.CODEC.f_216232_());   // lane mars_a3: MA6's ice guard
        // lane mars_a3, third cost pass: the interior test in one call, an "or" gate, and the compiled rule walk
        CONDITIONS.register("interior", () -> InteriorCondition.CODEC.f_216232_());
        CONDITIONS.register("any_of", () -> AnyOfCondition.CODEC.f_216232_());
        RULES.register("compiled", () -> CompiledRule.CODEC.f_216232_());
    }

    public static void init(IEventBus mod) {
        FUNCTIONS.register(mod);
        CONDITIONS.register(mod);
        RULES.register(mod);
        ColumnBiomeCondition.init();
        Beds.init();
        CompiledRule.init();
    }

    /**
     * A function of x and z only. The game asks a density function for every height level of a column (49 levels of
     * an 8-block cell stack; minecraft:cache_2d caches only in the single-point path, and range_choice / splines call
     * compute per level), so every instance keeps the last values it computed in a per-thread memo keyed on the
     * instance and the column: an instance of the noise router is shared by every worker thread (the biome sampler
     * reads it), so nothing mutable lives in the instance itself.
     */
    abstract static class Flat implements DensityFunction {
        abstract double at(double x, double z);

        /**
         * Value identity (2.6.18, found by the Mars A3 rigs): the game copies a density function for every place a
         * recipe mentions it (RandomState wires the router, then every chunk maps it again) and merges the copies
         * through a HashMap, so a function without equals / hashCode stays one object per mention: every mention
         * then gets its own flat cache, filled per chunk. Two instances of one class built from the same values (the
         * same wired seed noise, numbers and mask) are the same function and compare equal, as vanilla's records do.
         */
        private final Object[] identity;
        private final int identityHash;
        /** The seed, fixed at construction (a lazily filled pair of fields would be a race between worker threads). */
        final long seed;

        Flat(java.util.Optional<DensityFunction.NoiseHolder> seedNoise, java.util.Optional<Long> fixedSeed, long salt, Object... rest) {
            Object[] id = new Object[rest.length + 3];
            id[0] = seedNoise;
            id[1] = fixedSeed;
            id[2] = salt;
            System.arraycopy(rest, 0, id, 3, rest.length);
            this.identity = id;
            this.identityHash = 31 * getClass().hashCode() + java.util.Arrays.hashCode(id);
            this.seed = LfMath.seed(fixedSeed.orElseGet(() -> Landforms.base(seedNoise.orElse(null))), salt);
        }

        @Override
        public final boolean equals(Object o) {
            return o == this || (o != null && o.getClass() == getClass() && identityHash == ((Flat) o).identityHash
                    && java.util.Arrays.equals(identity, ((Flat) o).identity));
        }

        @Override
        public final int hashCode() {
            return identityHash;
        }

        private static final int SLOTS = 512;

        /**
         * 2.8.7 (bug sweep C3): the memo names an instance by a number, never by a reference. It held the instances
         * themselves, so every long-lived worldgen thread (C2ME's, Distant Horizons') kept its last chunks' function
         * copies, and through a masked crater field's flat cache their NoiseChunks, of a world closed long ago.
         */
        private static final java.util.concurrent.atomic.AtomicLong IDS = new java.util.concurrent.atomic.AtomicLong();
        private final long memoId = IDS.incrementAndGet();

        private static final class Memo {
            final long[] who = new long[SLOTS];
            final long[] where = new long[SLOTS];
            final double[] value = new double[SLOTS];
        }

        private static final ThreadLocal<Memo> MEMO = ThreadLocal.withInitial(Memo::new);

        @Override
        public final double m_207386_(DensityFunction.FunctionContext context) {
            int x = context.m_207115_(), z = context.m_207113_();
            long where = ((long) x << 32) ^ (z & 0xFFFFFFFFL);
            Memo m = MEMO.get();
            int slot = (int) (LfMath.mix(where ^ (memoId * 0x9E3779B97F4A7C15L)) & (SLOTS - 1));
            if (m.who[slot] == memoId && m.where[slot] == where) {
                return m.value[slot];
            }
            double v = at(x, z);
            m.who[slot] = memoId;
            m.where[slot] = where;
            m.value[slot] = v;
            return v;
        }

        /**
         * The game fills terrain in columns: one call for all heights of one column corner. minecraft:cache_2d does not
         * cache in this path (NoiseChunk.Cache2D.fillArray hands the array straight on), so without this a function of
         * x and z would be computed once per height level, 49 times per column. Consecutive entries at the same x and z
         * reuse the value; any other order of entries is still computed entry by entry.
         */
        @Override
        public final void m_207362_(double[] out, DensityFunction.ContextProvider provider) {
            int lastX = 0, lastZ = 0;
            double last = 0.0;
            for (int i = 0; i < out.length; i++) {
                DensityFunction.FunctionContext context = provider.m_207263_(i);
                int x = context.m_207115_(), z = context.m_207113_();
                if (i == 0 || x != lastX || z != lastZ) {
                    last = at(x, z);
                    lastX = x;
                    lastZ = z;
                }
                out[i] = last;
            }
        }
    }

    /**
     * The world's base value for landform seeds: three values of a seeded noise. Before the game has handed the
     * function its noises (a file being validated, a function nobody wired) the noise is absent and the base is 0.
     */
    static long base(DensityFunction.NoiseHolder noise) {
        if (noise == null || noise.f_223998_() == null) {
            return 0L;
        }
        long a = Double.doubleToLongBits(noise.m_224006_(1234.5, 67.25, -9876.5));
        long b = Double.doubleToLongBits(noise.m_224006_(-4321.75, 12.5, 2468.25));
        long c = Double.doubleToLongBits(noise.m_224006_(97531.25, -31.75, 13579.5));
        long base = a ^ Long.rotateLeft(b, 21) ^ Long.rotateLeft(c, 42);
        if (LOGGED.add(base)) {
            // once per world seed: the number a preview outside the game needs to draw this world's landforms
            BonsSpaceProgram.LOG.info("Landforms: seed base {} for this world's craters, lines, cells and dunes",
                    Long.toHexString(base));
        }
        return base;
    }

    private static final java.util.Set<Long> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * True when a visitor handed back what it was given (the same object, or an equal seed noise): the function then
     * maps to itself, and one wired instance serves every chunk instead of a copy per chunk.
     */
    static <T> boolean same(java.util.Optional<T> before, java.util.Optional<T> after) {
        if (before.isPresent() != after.isPresent()) {
            return false;
        }
        return before.isEmpty() || before.get() == after.get()
                || (before.get() instanceof DensityFunction.NoiseHolder && before.get().equals(after.get()));
    }

    /**
     * 2.8.7 (bug sweep C1): {@code visitor} for a function read at points other chunks read too (a crater field's mask,
     * read at crater centres). Every cache marker hands on its wrapped function instead of becoming a cache: a chunk's
     * flat cache answers a point inside that chunk with its quart corner's value and any other point exactly, so the
     * chunk holding a crater's centre could judge the crater differently from its neighbours (16 x 16 plugs and holes).
     * Noise wiring and every other function go to {@code visitor} unchanged.
     */
    static DensityFunction.Visitor exact(DensityFunction.Visitor visitor) {
        return new DensityFunction.Visitor() {
            @Override
            public DensityFunction m_214017_(DensityFunction f) {
                return f instanceof net.minecraft.world.level.levelgen.DensityFunctions.MarkerOrMarked marker ? marker.m_207056_() : visitor.m_214017_(f);
            }

            @Override
            public DensityFunction.NoiseHolder m_213918_(DensityFunction.NoiseHolder noise) {
                return visitor.m_213918_(noise);
            }
        };
    }

    /** A mask or warp density function read at a point of the plane. */
    static LfMath.Field2 field(DensityFunction f) {
        return (x, z) -> f.m_207386_(new DensityFunction.SinglePointContext((int) Math.floor(x), 0, (int) Math.floor(z)));
    }

    /** "output": one of the names, stored as its index. */
    static Codec<Integer> names(String... names) {
        return Codec.STRING.comapFlatMap(s -> {
            for (int i = 0; i < names.length; i++) {
                if (names[i].equals(s)) {
                    return DataResult.success(i);
                }
            }
            return DataResult.error(() -> "unknown name '" + s + "', expected one of " + String.join(", ", names));
        }, i -> names[i]);
    }
}
