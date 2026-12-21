package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.item.MagnetBootItem;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICurio;

/**
 * Magnetic boots in a Curios slot tagged curios:boots (only when Curios is installed). Like Starlance: they pull only if
 * the armour slot does not already hold magnetic boots. (Starlance's own "boots" slot definition sat in the wrong folder
 * and never loaded, and no other mod here defines that slot, so in this pack the boots go in the armour slot.)
 */
public final class CuriosBoots {
    private CuriosBoots() {
    }

    public static ICapabilityProvider provider(ItemStack stack) {
        ICurio curio = new ICurio() {
            @Override
            public ItemStack getStack() {
                return stack;
            }

            @Override
            public void curioTick(SlotContext slot) {
                LivingEntity wearer = slot.entity();
                if (!(wearer.m_6844_(EquipmentSlot.FEET).m_41720_() instanceof MagnetBootItem)) {
                    MagnetBootItem.pull(stack, wearer.m_9236_(), wearer);
                }
            }
        };
        LazyOptional<ICurio> opt = LazyOptional.of(() -> curio);
        return new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                return CuriosCapability.ITEM.orEmpty(cap, opt);
            }
        };
    }

    /** The first magnetic boots in any Curios slot of the wearer (server side of the boots key). */
    public static void toggleWorn(LivingEntity wearer) {
        Optional<SlotResult> found = CuriosApi.getCuriosInventory(wearer).resolve()
                .flatMap(inv -> inv.findFirstCurio(s -> s.m_41720_() instanceof MagnetBootItem));
        found.ifPresent(r -> MagnetBootItem.toggle(wearer, r.stack()));
    }

    /** Client side: whether the wearer has magnetic boots in a Curios slot. */
    public static boolean wears(LivingEntity wearer) {
        return CuriosApi.getCuriosInventory(wearer).resolve()
                .flatMap(inv -> inv.findFirstCurio(s -> s.m_41720_() instanceof MagnetBootItem)).isPresent();
    }
}
