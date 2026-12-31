package bons.spaceprogram;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** One creative tab for the whole mod: ships, the fuel injector, stations and cargo, gases, Europa's life, and (2.5.0)
 *  the creature module's samples, cultures, cuisine, serums and spawn eggs. */
public final class SpaceTab {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.f_279569_, BonsSpaceProgram.MOD_ID);
    // CreativeModeTab.builder().title(..).icon(..).displayItems(..).build(); 2.6.2: the powerful thruster is the icon
    // (the thruster, the icon until then, is gone with the other thrusters that ran on electricity alone)
    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .m_257941_(Component.m_237115_("itemGroup.bons_space_program.main"))
            .m_257737_(() -> new ItemStack(bons.spaceprogram.ships.ModContent.POWERFUL_THRUSTER.get()))
            .m_257501_((params, out) -> {
                bons.spaceprogram.ships.ModContent.tabItems(out);
                bons.spaceprogram.feed.BonsThrusterFeed.tabItems(out);
                bons.spaceprogram.logistics.Logistics.tabItems(out);
                bons.spaceprogram.outpost.Outpost.tabItems(out);   // 2.12.0
                bons.spaceprogram.standin.StandIns.machines(out);   // 2.21.0: nothing with Ad Astra
                bons.spaceprogram.frontier.Frontier.tabItems(out);   // 2.19.0
                out.m_246326_(bons.spaceprogram.ships.space.Bridge.ITEM.get());
                out.m_246326_(bons.spaceprogram.ships.space.bridge.StarMapTable.ITEM.get());   // 2.8.10 (B8)
                bons.spaceprogram.europa.EuropaLife.tabItems(out);
                bons.spaceprogram.thirdkind.XenoMod.tabItems(out);
                bons.spaceprogram.standin.StandIns.tabItems(out);   // 2.21.0: nothing with Ad Astra
            })
            .m_257652_());

    private SpaceTab() {
    }

    static void register(IEventBus mod) {
        TABS.register(mod);
    }
}
