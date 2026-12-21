package bons.spaceprogram.landforms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.SurfaceRules;

/**
 * Surface condition {@code bons_space_program:interior} {@code {"floor": 12, "ceiling": 12}} (2.6.18, the Mars cost
 * pass of 2026-11-23): true for a block deep inside rock both ways, in ONE test where a rule needs four calls
 * ({@code not stone_depth(floor, floor)} and {@code not stone_depth(ceiling, ceiling)}, each a "not" around a lazy
 * condition). Vanilla's stone_depth without surface depth or secondary range is {@code depth <= 1 + offset}
 * (SurfaceRules$StoneDepthCheck), so its negation is {@code depth > 1 + offset}: this is
 * {@code stoneDepthAbove > 1 + floor && stoneDepthBelow > 1 + ceiling}, the same answer for every block.
 */
public record InteriorCondition(int floor, int ceiling) implements SurfaceRules.ConditionSource {
    public static final KeyDispatchDataCodec<InteriorCondition> CODEC = KeyDispatchDataCodec.m_216238_(RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("floor").forGetter(InteriorCondition::floor),
            Codec.INT.fieldOf("ceiling").forGetter(InteriorCondition::ceiling)
    ).apply(i, InteriorCondition::new)));

    @Override
    public SurfaceRules.Condition apply(SurfaceRules.Context context) {
        int f = 1 + floor, c = 1 + ceiling;
        return () -> context.f_189560_ > f && context.f_189559_ > c;
    }

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> m_213794_() {
        return CODEC;
    }
}
