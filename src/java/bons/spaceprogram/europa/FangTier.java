package bons.spaceprogram.europa;

import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;

/** Lurker fang dagger: 5 attack damage at 2.2 attacks/s (about a diamond sword's damage per second), 420 uses. */
public enum FangTier implements Tier {
    INSTANCE;

    @Override
    public int m_6609_() {                  // getUses
        return 420;
    }

    @Override
    public float m_6624_() {                // getSpeed
        return 6.0F;
    }

    @Override
    public float m_6631_() {                // getAttackDamageBonus
        return 2.0F;
    }

    @Override
    public int m_6604_() {                  // getLevel
        return 2;
    }

    @Override
    public int m_6601_() {                  // getEnchantmentValue
        return 15;
    }

    @Override
    public Ingredient m_6282_() {           // getRepairIngredient
        return Ingredient.m_43929_(EuropaLife.LURKER_FANG.get());
    }
}
