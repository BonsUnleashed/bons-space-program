package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * Surface condition {@code bons_space_program:landform}: true where a density function, read at the column (and at
 * the height "y", 0 unless given), lies in [min, max]. It lets the top block follow a landform: rays around a
 * crater, a salt stain along a ridge, a bright pit floor, a frost line on a massif.
 *
 * <p>A surface rule's own functions are not handed their seeded noises by the game (only the noise router's are), so
 * the condition wires its function once per world the same way the game does it: every noise holder gets the world's
 * noise of that id. Works for our landform types, noises, shifted noises and arithmetic; the legacy blended noise and
 * the End islands would stay unseeded here, so do not use them in a condition.
 *
 * <p>Needs the access transformer entries in META-INF/accesstransformer.cfg (the condition interface and the
 * context's position fields are not public in vanilla; Alex's Caves and Blueprint open the same ones).
 */
public final class LandformCondition implements SurfaceRules.ConditionSource {
    public static final KeyDispatchDataCodec<LandformCondition> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.f_208218_.fieldOf("function").forGetter(c -> c.function),
            Codec.DOUBLE.optionalFieldOf("min", -1.0e30).forGetter(c -> c.min),
            Codec.DOUBLE.optionalFieldOf("max", 1.0e30).forGetter(c -> c.max),
            Codec.INT.optionalFieldOf("y", 0).forGetter(c -> c.y)
    ).apply(i, LandformCondition::new)));

    private final DensityFunction function;
    private final double min, max;
    private final int y;
    private final Map<RandomState, DensityFunction> wired = Collections.synchronizedMap(new WeakHashMap<>());

    LandformCondition(DensityFunction function, double min, double max, int y) {
        this.function = function;
        this.min = min;
        this.max = max;
        this.y = y;
    }

    /** The game's own noise wiring, for a function outside the noise router. */
    private static final class Wire implements DensityFunction.Visitor {
        private final RandomState random;

        Wire(RandomState random) {
            this.random = random;
        }

        @Override
        public DensityFunction m_214017_(DensityFunction function) {
            return function;
        }

        @Override
        public DensityFunction.NoiseHolder m_213918_(DensityFunction.NoiseHolder holder) {
            Holder<NormalNoise.NoiseParameters> data = holder.f_223997_();
            return data.m_203543_().map(key -> new DensityFunction.NoiseHolder(data, random.m_224560_(key))).orElse(holder);
        }
    }

    @Override
    public SurfaceRules.Condition apply(SurfaceRules.Context context) {
        return new Test(context, wired(context.f_224614_), min, max, y);
    }

    /** This condition's function wired for a world (the same object Test reads). */
    DensityFunction wired(RandomState random) {
        return wired.computeIfAbsent(random, r -> function.m_207456_(new Wire(r)));
    }

    /**
     * CompiledRule: conditions on the same function at the same "y" read the same value at a column (the function is
     * pure: SinglePointContext, its noises the world's), so the compiled program reads it once per column for all of
     * them. Two sources share when this returns true (a function given by id is a holder: the same id, the same holder).
     */
    boolean sameRead(LandformCondition other) {
        return y == other.y && function.equals(other.function);
    }

    double min() {
        return min;
    }

    double max() {
        return max;
    }

    int y() {
        return y;
    }

    private static final class Test implements SurfaceRules.Condition {
        private final SurfaceRules.Context context;
        private final DensityFunction function;
        private final double min, max;
        private final int y;
        private int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        private boolean last;

        Test(SurfaceRules.Context context, DensityFunction function, double min, double max, int y) {
            this.context = context;
            this.function = function;
            this.min = min;
            this.max = max;
            this.y = y;
        }

        @Override
        public boolean m_183475_() {
            int x = context.f_189546_, z = context.f_189547_;
            if (x != lastX || z != lastZ) {
                double v = function.m_207386_(new DensityFunction.SinglePointContext(x, y, z));
                last = v >= min && v <= max;
                lastX = x;
                lastZ = z;
            }
            return last;
        }
    }

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> m_213794_() {
        return CODEC;
    }
}
