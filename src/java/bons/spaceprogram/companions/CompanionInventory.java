package bons.spaceprogram.companions;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

/** A14 d M3 (2.6.18, lane companions; ported unchanged from the companion expansion): one-stack courier transfers through
 *  the chosen face's Forge item handler. Nothing is created or destroyed: what a handler refuses stays where it was. */
public final class CompanionInventory {
    private CompanionInventory(){}

    /** Into an empty one-slot cargo: the first stack matching the filter that the handler gives up. */
    public static boolean collect(IItemHandler source,SimpleContainer cargo,ItemStack filter){
        if(cargo.m_6643_()!=1||!cargo.m_7983_()||filter.m_41619_())return false;
        for(int slot=0;slot<source.getSlots();slot++){
            ItemStack stack=source.getStackInSlot(slot);
            if(stack.m_41619_()||!ItemStack.m_150942_(filter,stack))continue;
            int limit=Math.min(cargo.m_6893_(),stack.m_41741_());
            ItemStack removed=source.extractItem(slot,limit,false);
            if(removed.m_41619_())continue;
            cargo.m_6836_(0,removed);return true;
        }
        return false;
    }
    /** Out of a one-slot cargo: what the handler accepts; the remainder stays in the cargo. */
    public static boolean deposit(IItemHandler target,SimpleContainer cargo){
        if(cargo.m_6643_()!=1||cargo.m_7983_())return false;
        ItemStack held=cargo.m_8020_(0);
        ItemStack remainder=ItemHandlerHelper.insertItemStacked(target,held.m_41777_(),false);
        boolean moved=remainder.m_41613_()<held.m_41613_();
        cargo.m_6836_(0,remainder);return moved;
    }
}
