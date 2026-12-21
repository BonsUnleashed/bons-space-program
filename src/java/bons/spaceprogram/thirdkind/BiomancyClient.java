package bons.spaceprogram.thirdkind;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.Item;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.github.elenterius.biomancy.item.SerumItem;
import java.util.*;

/** The client half of BiomancyContent (2.5.0, out of XenoClient: Biomancy is optional): the lab experiments' renderer
 *  and the serum item colours. XenoMod.init adds these listeners on the client only, and only when Biomancy is loaded. */
final class BiomancyClient {
    private BiomancyClient(){}
    static void init(IEventBus bus){
        bus.addListener(BiomancyClient::renderers);
        bus.addListener(BiomancyClient::colors);
    }
    private static void renderers(EntityRenderersEvent.RegisterRenderers e){
        BiomancyContent.EXPERIMENTS.values().forEach(type->e.registerEntityRenderer(type.get(),bons.spaceprogram.wildlife.NativeRenderer::new));
    }
    private static void colors(RegisterColorHandlersEvent.Item e){
        e.register((stack,tint)->tint==0?((SerumItem)stack.m_41720_()).getSerumColor(stack):0xffffff,XenoMod.CONTENT.values().stream().map(v->v.get()).filter(i->i instanceof SerumItem).toArray(Item[]::new));
    }
}
