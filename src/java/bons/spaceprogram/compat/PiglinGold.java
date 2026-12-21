package bons.spaceprogram.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * L11 (spec 4.2): armor in #bons_space_program:piglin_neutral_armor (Ad Astra's netherite space suit)
 * counts as gold for PiglinAi.isWearingGold (PiglinSuitGoldMixin, at its returns, only when the answer was no). Vanilla's
 * PiglinSpecificSensor asks it for every nearby player (javap: the NEAREST_TARGETABLE_PLAYER_NOT_WEARING_GOLD memory), so
 * piglins and Ad Astra's pygros (Pygro extends Piglin and keeps its brain) stay neutral; Sapience asks it too. Without
 * Planet Life the tag is empty and nothing changes.
 */
public final class PiglinGold {
    public static final TagKey<Item> TAG = TagKey.m_203882_(Registries.f_256913_, new ResourceLocation("bons_space_program", "piglin_neutral_armor"));

    private PiglinGold() {
    }

    public static boolean counts(LivingEntity wearer) {
        if (!CompatConfig.spaceSuitCountsAsGold()) {
            return false;
        }
        for (ItemStack stack : wearer.m_6168_()) {
            if (stack.m_204117_(TAG)) {
                return true;
            }
        }
        return false;
    }
}
