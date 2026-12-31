package bons.spaceprogram.logistics.client;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.fluid.GasFluids;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.model.DynamicFluidContainerModel;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 2.14.1 (sweep T40): the colours of the liquid gases in their buckets. The bucket models ask for a tint, but nothing ever
 * named one, so all seven buckets looked alike: the grey texture they share, almost white.
 */
@Mod.EventBusSubscriber(modid = Logistics.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GasBucketColors {
    private GasBucketColors() {
    }

    @SubscribeEvent
    public static void buckets(RegisterColorHandlersEvent.Item event) {
        event.register(new DynamicFluidContainerModel.Colors(),
                GasFluids.ENTRIES.values().stream().map(e -> e.bucket.get()).toArray(Item[]::new));
    }
}
