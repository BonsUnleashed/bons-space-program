package bons.spaceprogram.landforms;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * {@code bons_space_program:shared} {@code {"argument": <density function or id>}}: evaluates exactly as its argument
 * (2.6.18, the Mars cost pass of 2026-11-23).
 *
 * <p>It exists for the mapping walk. The game maps a planet's noise router for every chunk (NoiseChunk:
 * {@code router.mapAll(this::wrap)}, then the final density a second time for the beardifier), and a reference maps
 * its target again at every place it is mentioned: each mention builds fresh records, and NoiseChunk's wrap hashes
 * each of them, a record's hash recursing through its whole subtree. Mars mentioned its height sum 11 times in one walk
 * and walked about 12,500 nodes per chunk. A shared function:
 * <ul>
 *   <li>compares by value over its argument, with the hash computed once at construction, so the hash of anything
 *       above it stops here;</li>
 *   <li>in {@code mapAll(visitor)} hands every mention the SAME mapped result for one visitor, so its argument is walked
 *       once per visitor: a NoiseChunk's visitor is a fresh object for every chunk (two per chunk: the router and the
 *       beardifier pass), RandomState's wiring visitor and the climate sampler's are others.</li>
 * </ul>
 * The memo belongs to the thread: a mapping pass runs from start to end on the thread that started it, so the thread
 * keeps the visitor of its current pass and what each shared function mapped to in it, all held weakly (an entry dies
 * with its visitor or its result; nothing is kept for a chunk after its pass) and without a lock, while other chunks
 * map at the same time on other threads. A different visitor on the thread starts a new memo; a pass interrupted by a
 * nested one only walks again, it never gets another visitor's result.
 *
 * <p>A recipe wraps the ROOT of a registered function that is mentioned more than once (every mention of the id then
 * resolves to the same registered instance and shares its memo); an inline shared node shares only within itself.
 * No mixin. Evaluation passes straight through (compute, fillArray, bounds).
 */
public final class Shared implements DensityFunction {
    public static final KeyDispatchDataCodec<Shared> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.f_208218_.fieldOf("argument").forGetter(f -> f.argument)
    ).apply(i, Shared::new)));

    private final DensityFunction argument;
    private final int hash;

    Shared(DensityFunction argument) {
        this.argument = argument;
        this.hash = 0x53484152 ^ argument.hashCode();
    }

    /** The current mapping pass of a thread: its visitor and each shared function's result in it, all weak. */
    private static final class Pass {
        WeakReference<DensityFunction.Visitor> visitor = new WeakReference<>(null);
        final Map<Shared, WeakReference<DensityFunction>> mapped = new WeakHashMap<>();
    }

    private static final ThreadLocal<Pass> PASS = ThreadLocal.withInitial(Pass::new);

    /**
     * 2.14.0 (bug sweep O2-7): a walk with another visitor inside the running one (a masked crater field's exact walk). The running
     * pass is set aside and put back: it used to lose what it had mapped, and Mars walked 43 % more nodes for every chunk.
     */
    static <T> T apart(java.util.function.Supplier<T> walk) {
        Pass running = PASS.get();
        PASS.set(new Pass());
        try {
            return walk.get();
        } finally {
            PASS.set(running);
        }
    }

    @Override
    public DensityFunction m_207456_(DensityFunction.Visitor visitor) {
        Pass pass = PASS.get();
        if (pass.visitor.get() == visitor) {
            WeakReference<DensityFunction> ref = pass.mapped.get(this);
            DensityFunction hit = ref == null ? null : ref.get();
            if (hit != null) {
                return hit;
            }
        } else {
            pass.visitor = new WeakReference<>(visitor);
            pass.mapped.clear();
        }
        DensityFunction arg = argument.m_207456_(visitor);
        DensityFunction result = visitor.m_214017_(arg == argument ? this : new Shared(arg));
        if (pass.visitor.get() == visitor) {             // a nested pass on this thread may have taken the memo over
            pass.mapped.put(this, new WeakReference<>(result));
        }
        return result;
    }

    @Override
    public double m_207386_(DensityFunction.FunctionContext context) {
        return argument.m_207386_(context);
    }

    @Override
    public void m_207362_(double[] out, DensityFunction.ContextProvider provider) {
        argument.m_207362_(out, provider);
    }

    @Override
    public double m_207402_() {
        return argument.m_207402_();
    }

    @Override
    public double m_207401_() {
        return argument.m_207401_();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || o instanceof Shared other && other.hash == hash && other.argument.equals(argument);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> m_214023_() {
        return CODEC;
    }
}
