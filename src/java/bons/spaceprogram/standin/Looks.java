package bons.spaceprogram.standin;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.logistics.fluid.GasFluids;
import net.minecraft.client.particle.WaterDropParticle;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.model.DynamicFluidContainerModel;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 2.21.0, clients only: the colours of the liquid gases in their buckets, and the splashes of acid rain without Ad Astra. */
@Mod.EventBusSubscriber(modid = BonsSpaceProgram.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Looks {
    private Looks() {
    }

    /** The models only leave room for a colour; until 2.20 nobody named one, and every gas looked like milk. */
    @SubscribeEvent
    public static void buckets(RegisterColorHandlersEvent.Item event) {
        event.register(new DynamicFluidContainerModel.Colors(), GasFluids.ENTRIES.values().stream().map(e -> e.bucket.get()).toArray(Item[]::new));
    }

    @SubscribeEvent
    public static void particles(RegisterParticleProvidersEvent event) {
        if (StandIns.ACID_SPLASH != null) {
            event.registerSpriteSet(StandIns.ACID_SPLASH.get(), WaterDropParticle.Provider::new);
        }
    }
}
