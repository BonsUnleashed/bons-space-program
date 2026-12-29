package bons.spaceprogram.wonders;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/** The wonders' own building block (2.11.0): it looks like gold and is worth none. Craftable. */
@Mod.EventBusSubscriber(modid = "bons_space_program", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WonderBlocks {
    private static final Map<String, Block> BLOCKS = new LinkedHashMap<>();
    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    private static final ResourceLocation TAB = new ResourceLocation("bons_space_program", "main");

    private WonderBlocks() {
    }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            BLOCKS.put("gilded_plating", new Block(BlockBehaviour.Properties.m_284310_().m_284180_(MapColor.f_283757_)
                    .m_60913_(3.0F, 6.0F).m_60918_(SoundType.f_154663_).m_60999_()));
            BLOCKS.forEach((id, block) -> helper.register(new ResourceLocation("bons_space_program", id), block));
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> BLOCKS.forEach((id, block) -> {
            Item item = new BlockItem(block, new Item.Properties());
            ITEMS.put(id, item);
            helper.register(new ResourceLocation("bons_space_program", id), item);
        }));
    }

    @SubscribeEvent
    public static void tab(BuildCreativeModeTabContentsEvent event) {
        if (TAB.equals(event.getTabKey().m_135782_())) {
            for (Item item : ITEMS.values()) {
                event.accept(() -> item);
            }
        }
    }
}
