package bons.spaceprogram.darkearth.client;

import bons.spaceprogram.darkearth.DarkEarth;
import bons.spaceprogram.darkearth.DarkEarthLife;
import bons.spaceprogram.darkearth.Gloamstalker;
import bons.spaceprogram.darkearth.Grovewalker;
import bons.spaceprogram.darkearth.Lumehorn;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Dark Earth's client side (A19): the dimension effects (DarkEarthEffects: light, fog, dusk, vanilla clouds and rain),
 * the Disc in the sky (DarkEarthSky, AFTER_SKY at priority LOW: Cosmic Horizons draws its skybox and sky objects in its
 * NORMAL-priority AFTER_SKY listener first) and the plants' answer to the rain (DarkEarthWeather). Mod bus, client only;
 * the Forge-bus listeners are added once the client is set up.
 */
@Mod.EventBusSubscriber(modid = DarkEarth.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DarkEarthClient {
    private DarkEarthClient() {
    }

    /** The dimension type's "effects": bons_space_program:dark_earth. */
    @SubscribeEvent
    public static void effects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(DarkEarth.WORLD_ID, new DarkEarthEffects());
    }

    /** The kit species: Lumehorn and Gloamstalker drawn at their authored size, the Grovewalker at 3x. */
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(DarkEarthLife.LUMEHORN, ctx -> new DarkEarthCreatureRenderer<Lumehorn>(ctx,
                new DarkEarthCreatureModel<>("lumehorn", DarkEarthCreatureModel.LUMEHORN), 1.0F, 0.5F));
        event.registerEntityRenderer(DarkEarthLife.GLOAMSTALKER, ctx -> new DarkEarthCreatureRenderer<Gloamstalker>(ctx,
                new DarkEarthCreatureModel<>("gloamstalker", DarkEarthCreatureModel.GLOAMSTALKER), 1.0F, 0.45F));
        event.registerEntityRenderer(DarkEarthLife.GROVEWALKER, ctx -> new DarkEarthCreatureRenderer<Grovewalker>(ctx,
                new DarkEarthCreatureModel<>("grovewalker", DarkEarthCreatureModel.GROVEWALKER), 3.0F, 3.5F));
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, DarkEarthSky::stage);
        MinecraftForge.EVENT_BUS.addListener(DarkEarthWeather::tick);
        DarkEarth.LOG.info("Bons Space Program [dark earth]: the Disc, the dusk light and the plants' answer to the rain registered");
    }
}
