package bons.spaceprogram.thirdkind;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** 2.6.10: the mount inventory screen (client): vanilla's horse screen art (textures/gui/container/horse.png, not copied,
 *  the game's own file), the saddle / chest / armour slot frames, the 5 x 3 chest grid while a chest is fitted, the
 *  mount itself following the mouse (scaled to the preview box: the Bellback is 2.2 and the Veilwing 2.8 blocks tall). */
public final class MountScreen extends AbstractContainerScreen<MountMenu> {
    private static final ResourceLocation HORSE = new ResourceLocation("minecraft", "textures/gui/container/horse.png");
    private float mouseX, mouseY;

    public MountScreen(MountMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void m_7286_(GuiGraphics g, float partial, int mx, int my) {
        int x = (f_96543_ - f_97726_) / 2, y = (f_96544_ - f_97727_) / 2;
        g.m_280218_(HORSE, x, y, 0, 0, f_97726_, f_97727_);
        if (f_97732_.chested()) g.m_280218_(HORSE, x + 79, y + 17, 0, f_97727_, 5 * 18, 54);
        g.m_280218_(HORSE, x + 7, y + 17, 18, f_97727_ + 54, 18, 18);   // saddle frame
        g.m_280218_(HORSE, x + 7, y + 35, 7, 83, 18, 18);               // chest: a plain slot frame (the inventory's first)
        g.m_280218_(HORSE, x + 7, y + 53, 0, f_97727_ + 54, 18, 18);    // armour frame
        XenoMount mount = f_97732_.mount;
        if (mount != null) {
            int scale = Math.max(8, (int) (17 * 1.6F / Math.max(1.6F, mount.m_20206_())));
            InventoryScreen.m_274545_(g, x + 51, y + 60, scale, (float) (x + 51) - mouseX, (float) (y + 75 - 50) - mouseY, mount);
        }
    }

    @Override
    public void m_88315_(GuiGraphics g, int mx, int my, float partial) {
        m_280273_(g);
        mouseX = mx;
        mouseY = my;
        super.m_88315_(g, mx, my, partial);
        m_280072_(g, mx, my);
    }
}
