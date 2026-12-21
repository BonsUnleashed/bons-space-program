package bons.spaceprogram.companions.client;

import bons.spaceprogram.companions.Trust;
import bons.spaceprogram.thirdkind.CreatureEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A14 c / Q13 b (2.6.18, lane companions), client: the trust count over a wild animal's head, a row of hearts, filled
 *  red for each culture it has had, grey for the rest, the one that will complete it gold. Drawn in the name-tag pass
 *  (Forge's RenderNameTagEvent, which GeckoLib's renderer reaches after drawing the model), within 24 blocks, only for a
 *  wild creature with at least one heart: no work in any frame for any other entity beyond an instanceof check. */
@Mod.EventBusSubscriber(modid=bons.spaceprogram.BonsSpaceProgram.MOD_ID,value=Dist.CLIENT)
public final class TrustHearts {
    private static final String HEART="❤";
    private TrustHearts(){}

    @SubscribeEvent public static void nameTag(RenderNameTagEvent e){
        if(!(e.getEntity() instanceof CreatureEntity c)||!c.isWild())return;
        int n=Trust.feeds(c);if(n<=0)return;
        var mc=Minecraft.m_91087_();
        if(mc.f_91074_==null||mc.f_91074_.m_20280_(c)>576)return;
        int need=Trust.needed(c.species);
        MutableComponent text=Component.m_237113_(HEART.repeat(Math.min(n,need))).m_130940_(ChatFormatting.RED);
        int left=need-n;
        if(left==1)text.m_7220_(Component.m_237113_(HEART).m_130940_(ChatFormatting.GOLD));
        else if(left>1)text.m_7220_(Component.m_237113_(HEART.repeat(left)).m_130940_(ChatFormatting.DARK_GRAY));
        PoseStack pose=e.getPoseStack();
        pose.m_85836_();
        try{
            pose.m_252880_(0,c.m_20206_()+.5f+(c.m_8077_()?.3f:0),0);
            pose.m_252781_(mc.m_91290_().m_253208_());
            pose.m_85841_(-.025f,-.025f,.025f);
            Font font=mc.f_91062_;
            font.m_272077_(text,-font.m_92852_(text)/2f,0,0xFFFFFFFF,false,pose.m_85850_().m_252922_(),e.getMultiBufferSource(),
                Font.DisplayMode.NORMAL,0,e.getPackedLight());
        }finally{pose.m_85849_();}
    }
}
