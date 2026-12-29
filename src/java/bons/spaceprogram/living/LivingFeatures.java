package bons.spaceprogram.living;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/** The Living Worlds feature types (2.6.18, space sweep 7), registered from this subscriber like LivingBlocks, without
 *  touching the mod's other classes: bons_space_program:colony (ColonyFeature: colonies and reefs with their tassels),
 *  bons_space_program:shelf_stair (ShelfStairFeature: bracket fungi up the cathedral pillars),
 *  bons_space_program:spire (SpireFeature: J-1900's leaning ferro spires) and bons_space_program:waterline_rings
 *  (WaterlineRingsFeature: HO9's floating brine mats round the Brine Sea's islands and shores), and since 2.14.0
 *  bons_space_program:boulder (BoulderFeature: boulders the height maps know about). Everything else is a vanilla
 *  feature type. */
@Mod.EventBusSubscriber(modid = "bons_space_program", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class LivingFeatures {
    public static final ColonyFeature COLONY = new ColonyFeature(ColonyFeature.Config.CODEC);
    public static final ShelfStairFeature SHELF_STAIR = new ShelfStairFeature(ShelfStairFeature.Config.CODEC);
    public static final SpireFeature SPIRE = new SpireFeature(SpireFeature.Config.CODEC);
    public static final WaterlineRingsFeature WATERLINE_RINGS = new WaterlineRingsFeature(WaterlineRingsFeature.Config.CODEC);
    public static final BoulderFeature BOULDER = new BoulderFeature();

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.FEATURES, helper -> {
            helper.register(new ResourceLocation("bons_space_program", "colony"), COLONY);
            helper.register(new ResourceLocation("bons_space_program", "shelf_stair"), SHELF_STAIR);
            helper.register(new ResourceLocation("bons_space_program", "spire"), SPIRE);
            helper.register(new ResourceLocation("bons_space_program", "waterline_rings"), WATERLINE_RINGS);
            helper.register(new ResourceLocation("bons_space_program", "boulder"), BOULDER);
        });
    }

    private LivingFeatures() {
    }
}
