package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.PiglinGold;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * L11: PiglinAi.isWearingGold (m_34808_, Forge 47: "any armor stack makesPiglinsNeutral", two returns) answers yes for
 * armor in #bons_space_program:piglin_neutral_armor. RETURN, and only when the answer was no: the HEAD/loop injections of
 * Curios, Additional Additions and Rats and Bygone Nether's redirect of makesPiglinsNeutral keep working as before.
 */
@Mixin(value = PiglinAi.class, remap = false)
public abstract class PiglinSuitGoldMixin {
    @Inject(method = "m_34808_(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("RETURN"), cancellable = true, remap = false)
    private static void bsp_compat$suitIsGold(LivingEntity wearer, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && PiglinGold.counts(wearer)) {
            cir.setReturnValue(true);
        }
    }
}
