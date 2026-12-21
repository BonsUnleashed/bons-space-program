package bons.spaceprogram.lifesupport;

import earth.terrarium.adastra.api.systems.OxygenApi;
import earth.terrarium.adastra.common.items.armor.SpaceSuitItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Oxygen tanks for Cosmic Horizons' suit chestplates. A plain Forge fluid capability (fluid kept in the stack's NBT),
 * which Botarium wraps for Ad Astra, so the Oxygen Loader fills these chestplates like its own suits. Ad Astra reads
 * the amount through SuitOxygenMixin; using it up happens here, at Ad Astra's own pace (1 mB every 12 ticks outside
 * breathable air, and while breathing under water).
 */
public final class SuitTanks {
    static final ResourceLocation CAP_ID = new ResourceLocation(BonsLifeSupport.MODID, "oxygen_tank");
    static final TagKey<Fluid> OXYGEN = TagKey.m_203882_(Registries.f_256808_, new ResourceLocation("ad_astra", "oxygen"));
    private static final ResourceLocation STEEL = new ResourceLocation("cosmos", "steel_suit_chestplate");
    private static final ResourceLocation TITANIUM = new ResourceLocation("cosmos", "titanium_suit_chestplate");
    private static final ResourceLocation NICKEL = new ResourceLocation("cosmos", "nickel_suit_chestplate");

    private SuitTanks() {
    }

    private static volatile Item steel;
    private static volatile Item titanium;
    private static volatile Item nickel;

    /** The three chestplates, looked up once they are registered (every ItemStack ever created passes capacity()). */
    private static boolean resolved() {
        if (steel != null) {
            return true;
        }
        Item s = ForgeRegistries.ITEMS.getValue(STEEL);
        if (s == null || s == Items.f_41852_) {
            return false;
        }
        titanium = ForgeRegistries.ITEMS.getValue(TITANIUM);
        nickel = ForgeRegistries.ITEMS.getValue(NICKEL);
        steel = s;
        return true;
    }

    /** Tank size of a Cosmic Horizons suit chestplate in mB, 0 for anything else (or with the feature off). */
    public static int capacity(ItemStack stack) {
        if (stack.m_41619_() || !resolved()) {
            return 0;
        }
        Item item = stack.m_41720_();
        if (item != steel && item != titanium && item != nickel) {
            return 0;
        }
        if (!LifeConfig.suitTanks()) {
            return 0;
        }
        return item == steel ? LifeConfig.steelTank() : item == titanium ? LifeConfig.titaniumTank() : LifeConfig.nickelTank();
    }

    public static long amount(ItemStack stack) {
        return stack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).map(h -> (long) h.getFluidInTank(0).getAmount()).orElse(0L);
    }

    private static void use(ItemStack stack, int mb) {
        stack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).ifPresent(h -> h.drain(mb, IFluidHandler.FluidAction.EXECUTE));
    }

    static void attach(AttachCapabilitiesEvent<ItemStack> event) {
        int capacity = capacity(event.getObject());
        if (capacity > 0) {
            event.addCapability(CAP_ID, new OxygenTank(event.getObject(), capacity));
        }
    }

    static void playerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || player.m_9236_().f_46443_ || player.f_19797_ % 12 != 0
                || player.m_7500_() || player.m_5833_()) {
            return;
        }
        ItemStack chest = player.m_6844_(EquipmentSlot.CHEST);
        if (capacity(chest) <= 0 || !SpaceSuitItem.hasFullSet(player) || amount(chest) <= 1) {
            return;
        }
        if (!OxygenApi.API.hasOxygen(player)) {
            use(chest, 1);
        }
        if (player.m_204029_(FluidTags.f_13131_)) {
            use(chest, 1);
            player.m_20301_(Math.min(player.m_6062_(), player.m_20146_() + 40));
        }
    }

    /** Oxygen only (Ad Astra's fluid tag ad_astra:oxygen, which includes forge:oxygen and c:oxygen). */
    static final class OxygenTank extends FluidHandlerItemStack {
        OxygenTank(ItemStack container, int capacity) {
            super(container, capacity);
        }

        @Override
        public boolean canFillFluidType(FluidStack fluid) {
            return fluid.getFluid().m_205067_(OXYGEN);
        }
    }
}
