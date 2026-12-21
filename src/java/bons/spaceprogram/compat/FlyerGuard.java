package bons.spaceprogram.compat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

/**
 * G1 (Ad Astra sweep batch 2 prerequisite, found by an earlier pass on 2026-10-13): Cosmic Horizons' LivingEntityProcedure
 * runs every tick for every living entity in its dimensions. Where gravity is not zero it clears NoGravity and, for
 * anything but players, adds the low-gravity correction (vy / 0.98 + 0.08 - g * 0.08), which assumes vanilla gravity
 * pulled the mob down that tick. Flying mobs get no vanilla gravity, so on every low-gravity planet they rise without
 * end (ghasts, phantoms, modded FlyingMobs), and bees, parrots and FlyingMoveControl users lose the NoGravity their
 * own flight sets. Those entities, NoGravity armor stands (decorations) and the configured entity ids are spared: the
 * procedure is skipped for them, everything else keeps Cosmic Horizons' gravity.
 */
public final class FlyerGuard {
    private FlyerGuard() {
    }

    public static boolean spare(Entity entity) {
        if (entity == null || entity instanceof Player || !CompatConfig.planetGravitySparesFlyers()) {
            return false;
        }
        if (entity instanceof bons.spaceprogram.wildlife.NativeAnimal a && a.freeMoving()) return true;
        if (entity instanceof FlyingMob || entity instanceof FlyingAnimal) {
            return true;
        }
        if (entity instanceof Mob mob && mob.m_21566_() instanceof FlyingMoveControl) {
            return true;
        }
        if (entity instanceof ArmorStand stand && stand.m_20068_()) {
            return true;
        }
        java.util.Set<String> extra = CompatConfig.planetGravitySparedEntities();
        return !extra.isEmpty() && extra.contains(EntityType.m_20613_(entity.m_6095_()).toString());
    }
}
