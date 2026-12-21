package bons.spaceprogram.species7.client;

import bons.spaceprogram.species7.Species7;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

/** The lane's client side: entity renderers, the far-life renderer, reload hooks. Called only on the physical client. */
public final class Species7Client {
    private Species7Client() {
    }

    public static void init(IEventBus mod) {
        mod.addListener(Species7Client::renderers);
        mod.addListener(Species7Client::reloads);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e)->
            bons.spaceprogram.species7.HorizonRoster.disconnect());
        MinecraftForge.EVENT_BUS.addListener(HorizonLife::render);
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Species7.RUST_KRILL.get(), RustKrillRenderer::new);
        event.registerEntityRenderer(Species7.SPORE_DRIFT.get(), SporeDriftRenderer::new);
        event.registerEntityRenderer(Species7.SKY_LEVIATHAN.get(), LeviathanRenderer::new);
        event.registerEntityRenderer(Species7.ACID_SKIMMER.get(), SkimmerRenderer::new);
    }

    private static void reloads(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            HorizonLife.forget();
            FarGeoModel.forget();
        });
    }
}
