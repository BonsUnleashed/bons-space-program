package bons.spaceprogram.giants;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/** The gas giants' site guard feature type (2.6.18, space sweep 7, lane sites2): bons_space_program:site_guard
 *  (SiteGuard: keeps the decks, towers, cloud blocks and flora out of the giants' sites), registered from this
 *  subscriber like GiantsFeatures, without touching the mod's other classes. */
@Mod.EventBusSubscriber(modid = "bons_space_program", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SiteGuardSetup {
    public static final SiteGuard SITE_GUARD = new SiteGuard(SiteGuard.Config.CODEC);

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.FEATURES, helper ->
                helper.register(new ResourceLocation("bons_space_program", "site_guard"), SITE_GUARD));
    }

    private SiteGuardSetup() {
    }
}
