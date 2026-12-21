package bons.spaceprogram.companions.client;

import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A14 d M2 (2.6.18, lane companions; ported from the companion expansion's CompanionScreenKeys): the key that opens the
 *  order panel while looking at one's own pet. Unbound by default (the pack's keys are taken; Controls, Bons Space
 *  Program). */
@Mod.EventBusSubscriber(modid=bons.spaceprogram.BonsSpaceProgram.MOD_ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class CompanionKeys {
    public static final KeyMapping OPEN=new KeyMapping("key.bons_space_program.companions",-1,"key.categories.bons_space_program");
    private CompanionKeys(){}

    @SubscribeEvent public static void register(RegisterKeyMappingsEvent event){event.register(OPEN);}
}
