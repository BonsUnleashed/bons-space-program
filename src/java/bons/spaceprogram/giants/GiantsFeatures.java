package bons.spaceprogram.giants;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/** The gas giants' feature type (2.6.18, space sweep 7 JU4 / NE2, lane giants_deep): bons_space_program:giant_clouds
 *  (GiantClouds: the cloud banks and Neptune's jet streaks), registered from this subscriber like LivingFeatures, without
 *  touching the mod's other classes. */
@Mod.EventBusSubscriber(modid = "bons_space_program", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GiantsFeatures {
    public static final GiantClouds GIANT_CLOUDS = new GiantClouds(GiantClouds.Config.CODEC);

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.FEATURES, helper ->
                helper.register(new ResourceLocation("bons_space_program", "giant_clouds"), GIANT_CLOUDS));
    }

    private GiantsFeatures() {
    }
}
