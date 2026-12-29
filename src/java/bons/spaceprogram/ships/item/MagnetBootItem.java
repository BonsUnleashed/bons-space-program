package bons.spaceprogram.ships.item;

import bons.spaceprogram.ships.ShipsConfig;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fml.ModList;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.primitives.AABBd;
import org.valkyrienskies.core.api.ships.LoadedShip;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Magnetic boots (iron boots): within magnet_boot_distance blocks of anything solid below (world or ship), pull the
 * wearer down by min(D^2 / d x 0.01, magnet_boot_max_force) blocks/tick^2, d = height of the feet above that block's
 * centre; no pull for 30 ticks after a jump while within 1.5 blocks (Starlance's jump grace); world-down, like
 * Starlance. Toggled with the boots key (X); worn in the armour slot or a Curios "boots" slot; they count as Cosmic
 * Horizons suit boots in space. Only the "Disabled" flag is stored (Starlance rewrote four item tags every tick, which made
 * the game resend the boots as changed equipment every tick).
 */
public class MagnetBootItem extends ArmorItem {
    public static final String DISABLED = "Disabled";
    private static final Map<LivingEntity, Integer> LAST_JUMP_CLIENT = new WeakHashMap<>();
    private static final Map<LivingEntity, Integer> LAST_JUMP_SERVER = new WeakHashMap<>();

    public MagnetBootItem(Properties properties) {
        super(ArmorMaterials.IRON, ArmorItem.Type.BOOTS, properties);
    }

    public static boolean disabled(ItemStack stack) {
        CompoundTag tag = stack.m_41783_();
        return tag != null && tag.m_128471_(DISABLED);
    }

    /** Flip the boots on/off; the server tells the wearer. */
    public static void toggle(LivingEntity owner, ItemStack stack) {
        boolean nowDisabled = !disabled(stack);
        if (nowDisabled) {
            stack.m_41784_().m_128379_(DISABLED, true);
        } else if (stack.m_41783_() != null) {
            stack.m_41783_().m_128473_(DISABLED);
            if (stack.m_41783_().m_128456_()) {
                stack.m_41751_(null);
            }
        }
        if (!owner.m_9236_().f_46443_ && owner instanceof Player p) {
            p.m_5661_(Component.m_237115_(nowDisabled ? "bons_space_program.message.magnet_boot.disabled" : "bons_space_program.message.magnet_boot.enabled"), true);
        }
    }

    /** Remember a jump (Forge LivingJumpEvent), per side. */
    public static void jumped(LivingEntity entity) {
        (entity.m_9236_().f_46443_ ? LAST_JUMP_CLIENT : LAST_JUMP_SERVER).put(entity, entity.f_19797_);
    }

    static int ticksSinceJump(LivingEntity entity) {
        Integer at = (entity.m_9236_().f_46443_ ? LAST_JUMP_CLIENT : LAST_JUMP_SERVER).get(entity);
        return at == null ? Integer.MAX_VALUE : entity.f_19797_ - at;
    }

    @Override
    public void m_6883_(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof LivingEntity living && living.m_6844_(EquipmentSlot.FEET) == stack) {
            pull(stack, level, living);
        }
    }

    /** One tick of the boots' pull on {@code entity} (players: both sides, from inventoryTick; mobs and Curios: callers). */
    public static void pull(ItemStack stack, Level level, LivingEntity entity) {
        // 2.14.0 (bug sweep T3): the deck of a ship under way holds its crew without boots, and better on a slope
        if (!disabled(stack) && !DeckHold.has(entity)) {
            hold(level, entity);
        }
    }

    private static void hold(Level level, LivingEntity entity) {
        if (entity.f_19794_ || entity.m_20159_() || entity instanceof Player p && p.m_150110_().f_35935_) {
            return;
        }
        double reach = ShipsConfig.get(ShipsConfig.MAGNET_BOOT_DISTANCE);
        Vector3d support = supportBelow(level, entity, reach);
        if (support == null) {
            return;
        }
        double dist = Math.max(entity.m_20186_() - support.y, 0.0);
        if (ticksSinceJump(entity) <= 30 && dist <= 1.5) {
            return;
        }
        double f = dist <= 0.0 ? ShipsConfig.get(ShipsConfig.MAGNET_BOOT_MAX_FORCE)
                : Math.min(reach * reach / dist * 0.01, ShipsConfig.get(ShipsConfig.MAGNET_BOOT_MAX_FORCE));
        DeckHold.lands(entity);   // 2.14.0 (bug sweep T7): or the pull adds up on a tilted ship
        entity.m_5997_(0.0, -f, 0.0);
    }

    /**
     * Centre (world coordinates) of the colliding block nearest the entity inside its width, from {@code reach} below the
     * feet up to its head, in the world or on a ship whose box overlaps (Starlance's findSupportingBlockNoOrientation;
     * here only ships overlapping the box are searched, not every loaded ship).
     */
    private static Vector3d supportBelow(Level level, LivingEntity entity, double reach) {
        Vec3 pos = entity.m_20182_();
        double half = entity.m_20205_() / 2.0;
        AABB box = new AABB(pos.f_82479_ - half, pos.f_82480_ - reach, pos.f_82481_ - half, pos.f_82479_ + half, pos.f_82480_ + entity.m_20206_(),
                pos.f_82481_ + half);
        Vector3d best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        BlockPos hit = level.m_285750_(entity, box).orElse(null);
        if (hit != null) {
            bestDist = hit.m_203198_(pos.f_82479_, pos.f_82480_, pos.f_82481_);
            best = new Vector3d(hit.m_123341_() + 0.5, hit.m_123342_() + 0.5, hit.m_123343_() + 0.5);
        }
        AABBd query = new AABBd(box.f_82288_, box.f_82289_, box.f_82290_, box.f_82291_, box.f_82292_, box.f_82293_);
        for (Ship ship : VSGameUtilsKt.getShipsIntersecting(level, box)) {
            // 2.8.7.5: any ship. On the server this list holds no LoadedShip, so a mob's boots never held on a ship (a
            // player's pull is worked out on the client, where they do); a ship without loaded blocks gives no support
            Matrix4d toShip = new Matrix4d(ship.getWorldToShip());
            AABBd local = query.transform(toShip, new AABBd());
            Vector3d feet = toShip.transformPosition(new Vector3d(pos.f_82479_, pos.f_82480_, pos.f_82481_));
            BlockPos h = level.m_285750_(entity, new AABB(local.minX, local.minY, local.minZ, local.maxX, local.maxY, local.maxZ)).orElse(null);
            if (h == null) {
                continue;
            }
            double d = h.m_203198_(feet.x, feet.y, feet.z);
            if (d < bestDist) {
                bestDist = d;
                best = ship.getShipToWorld().transformPosition(new Vector3d(h.m_123341_() + 0.5, h.m_123342_() + 0.5, h.m_123343_() + 0.5));
            }
        }
        return best;
    }

    @Override
    public void m_7373_(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.m_7373_(stack, level, tooltip, flag);
        tooltip.add(Component.m_237115_(disabled(stack) ? "bons_space_program.tooltip.magnet_boot.off" : "bons_space_program.tooltip.magnet_boot.on"));
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag nbt) {
        if (ModList.get().isLoaded("curios")) {
            return bons.spaceprogram.ships.compat.CuriosBoots.provider(stack);
        }
        return super.initCapabilities(stack, nbt);
    }
}
