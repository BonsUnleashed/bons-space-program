package bons.spaceprogram.ships;

import bons.spaceprogram.ships.item.MagnetBootItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Forge-bus listeners on both sides: the jump grace of magnetic boots, and boots worn by mobs (players get their boots'
 * pull from the inventory tick). Starlance did both with mixins, the mob one running every armour item's inventory tick
 * for every mob, for all mods' armour.
 */
public final class CommonEvents {
    private CommonEvents() {
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        MagnetBootItem.jumped(event.getEntity());
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player) {
            return;
        }
        ItemStack feet = entity.m_6844_(EquipmentSlot.FEET);
        if (feet.m_41720_() instanceof MagnetBootItem) {
            MagnetBootItem.pull(feet, entity.m_9236_(), entity);
        }
    }
}
