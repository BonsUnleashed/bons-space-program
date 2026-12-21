package bons.spaceprogram.landforms;

import java.util.List;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.SurfaceRules;

/**
 * Surface condition {@code bons_space_program:any_of} {@code {"conditions": [...]}} (2.6.18, the Mars cost pass of
 * 2026-11-23): true when any of its conditions is (asked in order, the first true one ends it). Vanilla has "not" and
 * nesting (and) but no "or"; with it a recipe can put ONE gate in front of a sequence of rules whose first tests differ:
 * when none of those tests holds, none of the rules can give a block. Mars' polar body uses it (HO6's floor rules, MA6's
 * top run, MA2's run reaching y 40).
 */
public record AnyOfCondition(List<SurfaceRules.ConditionSource> conditions) implements SurfaceRules.ConditionSource {
    public static final KeyDispatchDataCodec<AnyOfCondition> CODEC = KeyDispatchDataCodec.m_216238_(
            SurfaceRules.ConditionSource.f_189532_.listOf().fieldOf("conditions").xmap(AnyOfCondition::new, AnyOfCondition::conditions));

    public AnyOfCondition {
        conditions = List.copyOf(conditions);
    }

    @Override
    public SurfaceRules.Condition apply(SurfaceRules.Context context) {
        SurfaceRules.Condition[] parts = new SurfaceRules.Condition[conditions.size()];
        for (int k = 0; k < parts.length; k++) {
            parts[k] = conditions.get(k).apply(context);
        }
        return () -> {
            for (SurfaceRules.Condition p : parts) {
                if (p.m_183475_()) {
                    return true;
                }
            }
            return false;
        };
    }

    @Override
    public KeyDispatchDataCodec<? extends SurfaceRules.ConditionSource> m_213794_() {
        return CODEC;
    }
}
