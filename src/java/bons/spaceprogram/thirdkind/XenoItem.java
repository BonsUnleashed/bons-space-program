package bons.spaceprogram.thirdkind;
import java.util.List;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
public final class XenoItem extends Item {
    private final String id;
    public XenoItem(String id){super(new Item.Properties());this.id=id;}
    @Override public void m_7373_(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag){lines.add(Component.m_237115_("item."+XenoMod.ID+"."+id+".tooltip"));}
}
