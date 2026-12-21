package bons.spaceprogram.thirdkind;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.RegistryObject;

/** S5 (2.7.0, an earlier pass): the pastures the planets' food webs need. Frost moss grows on Glacio's permafrost (the
 *  Censerling's bell gardens, the Thick Fur Sheep's grazing); tholin crust on Pluto's tholin highlands and, thinner,
 *  its nitrogen plains (Tholin Kite and Cryocyte pasture). Thin ground covers like moss carpet, placed by the features
 *  in data/bons_space_program/worldgen, except that mobs may spawn on them: a carpet's top face is not sturdy, and a
 *  pasture that refuses spawns would empty itself of the animals it is for. */
final class Flora {
    static RegistryObject<Block> FROST_MOSS,THOLIN_CRUST;
    private Flora(){}

    /** Called from the XenoMod constructor before the registers go on the mod bus. */
    static void register(){
        FROST_MOSS=cover("frost_moss",MapColor.f_283828_);         // ICE
        THOLIN_CRUST=cover("tholin_crust",MapColor.f_283774_);     // TERRACOTTA_BROWN
    }
    private static RegistryObject<Block> cover(String id,MapColor color){
        RegistryObject<Block> block=XenoMod.BLOCKS.register(id,()->new CarpetBlock(BlockBehaviour.Properties.m_284310_().m_284180_(color)
            .m_60978_(.1F).m_60918_(SoundType.f_154668_).m_278166_(PushReaction.DESTROY).m_60922_((state,level,pos,type)->true)));
        XenoMod.CONTENT.put(id,XenoMod.ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties())));
        return block;
    }
    /** A spawn rule's floor check: our covers count as floor although their top face is not sturdy. */
    static boolean is(BlockState state){
        return FROST_MOSS!=null&&FROST_MOSS.isPresent()&&(state.m_60713_(FROST_MOSS.get())||state.m_60713_(THOLIN_CRUST.get()));
    }
}
