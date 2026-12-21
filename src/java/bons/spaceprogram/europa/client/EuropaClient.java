package bons.spaceprogram.europa.client;

import bons.spaceprogram.europa.EuropaLife;
import bons.spaceprogram.europa.Glimmerfin;
import bons.spaceprogram.europa.RimeDrifter;
import bons.spaceprogram.europa.Tidewing;
import bons.spaceprogram.europa.Ventcrawler;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * Renderers. Model scales: glimmerfin authored at 2x (rendered 0.5), tidewing and hollow lurker authored at 0.5x
 * (rendered 2.0). Glow pulse periods in ticks; the glimmerfin pulse runs on world time so a school pulses together.
 * 2.6.18 (space sweep 7, lane models, A11 e / A13 e): each model switches to its half-detail and far files past 24 or
 * 48 / 64 blocks and wears one of five patterns per individual (species7.client.FarGeoModel).
 */
@Mod.EventBusSubscriber(modid = EuropaLife.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EuropaClient {
    private EuropaClient() {
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EuropaLife.GLIMMERFIN.get(), ctx -> new EuropaRenderer<Glimmerfin>(ctx,
                new bons.spaceprogram.species7.client.FarGeoModel<>(EuropaLife.id("glimmerfin"), 24, 64), 0.5F, 0.15F).flopOnLand().glow(40.0F, true, 0.35F));
        event.registerEntityRenderer(EuropaLife.RIME_DRIFTER.get(), ctx -> new EuropaRenderer<RimeDrifter>(ctx,
                new bons.spaceprogram.species7.client.FarGeoModel<>(EuropaLife.id("rime_drifter"), 48, 64), 1.0F, 0.0F).translucent().glow(60.0F, false, 0.3F));
        event.registerEntityRenderer(EuropaLife.VENTCRAWLER.get(), ctx -> new EuropaRenderer<Ventcrawler>(ctx,
                new bons.spaceprogram.species7.client.FarGeoModel<>(EuropaLife.id("ventcrawler"), 48, 64), 1.0F, 0.6F).glow(90.0F, false, 0.55F));
        event.registerEntityRenderer(EuropaLife.TIDEWING.get(), ctx -> new EuropaRenderer<Tidewing>(ctx,
                new bons.spaceprogram.species7.client.FarGeoModel<>(EuropaLife.id("tidewing"), 48, 64), 2.0F, 0.0F).pitched().banked().glow(80.0F, false, 0.4F));
        event.registerEntityRenderer(EuropaLife.HOLLOW_LURKER.get(), ctx -> new EuropaRenderer<>(ctx,
                new LurkerModel(), 2.0F, 0.0F).pitched().glow(70.0F, false, 0.45F));
    }
}
