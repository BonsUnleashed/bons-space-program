package bons.spaceprogram.thirdkind;

import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 2.6.10: a mount's inventory (Bellback, Veilwing), Ice and Fire's hippogryph layout: saddle, chest and armour down the
 *  left (the vanilla horse screen's art, MountScreen), 15 storage slots (5 x 3) that exist only while a chest is fitted,
 *  then the player's inventory. Always 18 mount slots, so slot numbers never shift when a chest comes or goes. */
public final class MountMenu extends AbstractContainerMenu {
    @Nullable
    final XenoMount mount;
    private final Container container;

    public MountMenu(int id, Inventory player, XenoMount mount) {
        this(id, player, mount, mount.inventory);
    }

    private MountMenu(int id, Inventory player, @Nullable XenoMount mount, Container container) {
        super(MountContent.MENU.get(), id);
        this.mount = mount;
        this.container = container;
        container.m_5856_(player.f_35978_);
        m_38897_(new Slot(container, XenoMount.SLOT_SADDLE, 8, 18) {
            @Override
            public boolean m_5857_(ItemStack stack) {
                return stack.m_150930_(Items.f_42450_) && !m_6657_();
            }
        });
        m_38897_(new Slot(container, XenoMount.SLOT_CHEST, 8, 36) {
            @Override
            public boolean m_5857_(ItemStack stack) {
                return stack.m_150930_(Items.f_42009_) && !m_6657_();
            }

            @Override
            public int m_6641_() {
                return 1;
            }
        });
        m_38897_(new Slot(container, XenoMount.SLOT_ARMOR, 8, 54) {
            @Override
            public boolean m_5857_(ItemStack stack) {
                return MountContent.armorTier(stack) > 0;
            }

            @Override
            public int m_6641_() {
                return 1;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 5; col++) {
                m_38897_(new Slot(container, XenoMount.FIRST_STORAGE + col + row * 5, 80 + col * 18, 18 + row * 18) {
                    @Override
                    public boolean m_6659_() {
                        return chested();
                    }

                    @Override
                    public boolean m_5857_(ItemStack stack) {
                        return chested();
                    }
                });
            }
        }
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) m_38897_(new Slot(player, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
        for (int col = 0; col < 9; col++) m_38897_(new Slot(player, col, 8 + col * 18, 142));
    }

    /** Client side: the mount whose id the server wrote (MountContent.MENU); an empty stand-in if it is not loaded. */
    static MountMenu client(int id, Inventory player, FriendlyByteBuf buf) {
        Entity e = player.f_35978_.m_9236_().m_6815_(buf.m_130242_());
        if (e instanceof XenoMount m) return new MountMenu(id, player, m, m.inventory);
        return new MountMenu(id, player, null, new SimpleContainer(XenoMount.SLOTS));
    }

    boolean chested() {
        return mount != null && mount.isChested();
    }

    @Override
    public boolean m_6875_(Player player) {
        return mount != null && mount.m_6084_() && mount.m_20270_(player) < 8F && container.m_6542_(player);
    }

    @Override
    public void m_6877_(Player player) {
        super.m_6877_(player);
        container.m_5785_(player);
    }

    /** Shift-click: mount slots -> player; player -> chest, armour, saddle (whichever takes it), then storage; else
     *  between inventory and hotbar. */
    @Override
    public ItemStack m_7648_(Player player, int index) {
        Slot slot = f_38839_.get(index);
        if (slot == null || !slot.m_6657_()) return ItemStack.f_41583_;
        ItemStack stack = slot.m_7993_();
        ItemStack result = stack.m_41777_();
        int size = XenoMount.SLOTS, inventoryEnd = size + 27, hotbarEnd = inventoryEnd + 9;
        if (index < size) {
            if (!m_38903_(stack, size, f_38839_.size(), true)) return ItemStack.f_41583_;
        } else if (m_38853_(XenoMount.SLOT_CHEST).m_5857_(stack) && !m_38853_(XenoMount.SLOT_CHEST).m_6657_()) {
            if (!m_38903_(stack, XenoMount.SLOT_CHEST, XenoMount.SLOT_CHEST + 1, false)) return ItemStack.f_41583_;
        } else if (m_38853_(XenoMount.SLOT_ARMOR).m_5857_(stack) && !m_38853_(XenoMount.SLOT_ARMOR).m_6657_()) {
            if (!m_38903_(stack, XenoMount.SLOT_ARMOR, XenoMount.SLOT_ARMOR + 1, false)) return ItemStack.f_41583_;
        } else if (m_38853_(XenoMount.SLOT_SADDLE).m_5857_(stack)) {
            if (!m_38903_(stack, XenoMount.SLOT_SADDLE, XenoMount.SLOT_SADDLE + 1, false)) return ItemStack.f_41583_;
        } else if (!chested() || !m_38903_(stack, XenoMount.FIRST_STORAGE, size, false)) {
            if (index >= inventoryEnd && index < hotbarEnd) {
                if (!m_38903_(stack, size, inventoryEnd, false)) return ItemStack.f_41583_;
            } else if (index >= size && index < inventoryEnd) {
                if (!m_38903_(stack, inventoryEnd, hotbarEnd, false)) return ItemStack.f_41583_;
            } else {
                return ItemStack.f_41583_;
            }
        }
        if (stack.m_41619_()) slot.m_5852_(ItemStack.f_41583_);
        else slot.m_6654_();
        return result;
    }
}
