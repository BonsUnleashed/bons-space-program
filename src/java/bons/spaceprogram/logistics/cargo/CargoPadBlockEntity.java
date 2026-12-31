package bons.spaceprogram.logistics.cargo;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Nameable;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.InvWrapper;

/**
 * Cargo pad storage: 27 slots, hopper/pipe extraction from any side, pushes into neighbours (config cargo.pad_push).
 * 2.6.0 (space sweep 4 C4): a pad can carry a name (an anvil-named pad item, or /spaceprogram cargo name while looking at
 * it); flight cards, notices and the shipment list then say "Borehole station (Europa)" instead of coordinates.
 */
public class CargoPadBlockEntity extends BlockEntity implements Nameable {
    private static final Direction[] PUSH = {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private final PadContainer items = new PadContainer();
    private final LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> new ExtractOnly(new InvWrapper(items)));
    private int timer;
    private Component name;

    public CargoPadBlockEntity(BlockPos pos, BlockState state) {
        super(Logistics.CARGO_PAD_BE.get(), pos, state);
    }

    /** The pad at pos if its chunk is loaded and it is a cargo pad. */
    public static CargoPadBlockEntity at(Level level, BlockPos pos) {
        return pos != null && level.m_46749_(pos) && level.m_7702_(pos) instanceof CargoPadBlockEntity pad && !pad.m_58901_() ? pad : null;
    }

    public SimpleContainer items() {
        return items;
    }

    /** Moves every stack it can take out of a lander; true when the lander is empty afterwards. */
    public boolean receive(Container from) {
        boolean empty = true;
        boolean moved = false;
        for (int i = 0; i < from.m_6643_(); i++) {
            ItemStack s = from.m_8020_(i);
            if (s.m_41619_()) {
                continue;
            }
            ItemStack rest = items.m_19173_(s.m_41777_());
            if (rest.m_41613_() != s.m_41613_()) {
                moved = true;
            }
            from.m_6836_(i, rest);
            if (!rest.m_41619_()) {
                empty = false;
            }
        }
        if (moved) {
            m_6596_();
        }
        return empty;
    }

    void serverTick() {
        Level level = this.f_58857_;
        if (level != null && timer % 200 == 0) {
            bons.spaceprogram.frontier.bearing.Radio.padIsHere(level, this.f_58858_);   // 2.19.0 (DS6)
        }
        if (level == null || ++timer % 10 != 0 || !SpaceConfig.cargoPadPush() || items.m_7983_()) {
            return;
        }
        for (Direction d : PUSH) {
            BlockEntity be = level.m_7702_(this.f_58858_.m_121945_(d));
            if (be == null || be instanceof CargoPadBlockEntity) {
                continue;
            }
            IItemHandler target = be.getCapability(ForgeCapabilities.ITEM_HANDLER, d.m_122424_()).orElse(null);
            if (target == null) {
                continue;
            }
            for (int i = 0; i < items.m_6643_(); i++) {
                ItemStack s = items.m_8020_(i);
                if (s.m_41619_()) {
                    continue;
                }
                ItemStack rest = ItemHandlerHelper.insertItemStacked(target, s.m_41777_(), false);
                if (rest.m_41613_() != s.m_41613_()) {
                    items.m_6836_(i, rest);
                }
            }
        }
    }

    MenuProvider menu() {
        return new SimpleMenuProvider((id, inventory, player) -> ChestMenu.m_39237_(id, inventory, items), m_7755_());
    }

    /** 2.6.0: the pad's own name, or null. */
    public Component padName() {
        return name;
    }

    /** 2.6.0: names the pad (null or blank text clears it). */
    public void setPadName(Component name) {
        this.name = name == null || name.getString().isBlank() ? null : name;
        m_6596_();
    }

    @Override
    public Component m_7755_() {
        return name != null ? name : Component.m_237115_("container.bons_space_program.cargo_pad");
    }

    @Override
    public Component m_7770_() {
        return name;
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        items.m_7797_(tag.m_128437_("Items", 10));
        name = tag.m_128425_("CustomName", 8) ? Component.Serializer.m_130701_(tag.m_128461_("CustomName")) : null;
    }

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128365_("Items", items.m_7927_());
        if (name != null) {
            tag.m_128359_("CustomName", Component.Serializer.m_130703_(name));
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCap.invalidate();
    }

    private final class PadContainer extends SimpleContainer {
        PadContainer() {
            super(27);
        }

        @Override
        public void m_6596_() {
            super.m_6596_();
            CargoPadBlockEntity.this.m_6596_();
        }

        @Override
        public boolean m_6542_(Player player) {
            Level level = CargoPadBlockEntity.this.f_58857_;
            BlockPos pos = CargoPadBlockEntity.this.f_58858_;
            return level != null && !CargoPadBlockEntity.this.m_58901_() && level.m_7702_(pos) == CargoPadBlockEntity.this
                    && player.m_20275_(pos.m_123341_() + 0.5, pos.m_123342_() + 0.5, pos.m_123343_() + 0.5) <= 64.0;
        }
    }

    /** Pipes and hoppers may take from the pad, never put into it (that would block deliveries). */
    private record ExtractOnly(IItemHandler inner) implements IItemHandler {
        @Override
        public int getSlots() {
            return inner.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return inner.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return inner.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return inner.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    }
}
