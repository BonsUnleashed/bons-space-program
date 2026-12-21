package bons.spaceprogram.living;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;

/** Common setup of the Living Worlds content (2.6.18, space sweep 7 X12): the composter chances of the plants
 *  (LivingBlocks.COMPOST, from catalog.py). 1.20.1 has no data file for them; the vanilla map is filled once, on the
 *  main thread (enqueueWork). An id that is not registered (an item of an absent part) is skipped. */
@Mod.EventBusSubscriber(modid = "bons_space_program", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class LivingSetup {
    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            for (Map.Entry<String, Float> e : LivingBlocks.COMPOST.entrySet()) {
                Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("bons_space_program", e.getKey()));
                if (item != null && item != Items.f_41852_) {
                    ComposterBlock.f_51914_.put(item, e.getValue().floatValue());
                }
            }
        });
    }

    private LivingSetup() {
    }
}
