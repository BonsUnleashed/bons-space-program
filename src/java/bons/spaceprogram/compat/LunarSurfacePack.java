package bons.spaceprogram.compat;

import bons.spaceprogram.BonsSpaceProgram;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.resource.PathPackResources;

/**
 * 2.6.3 (the owner 2026-10-29: "Move this into Bons Space Program instead"): the Moon's ground textures, until then the
 * separate resource pack Bons Lunar Surface, as a built-in client resource pack inside this jar
 * (resourcepacks/lunar_surface): grey regolith for Cosmic Horizons' moon claydust, fine sand and breccia boulders for Ad
 * an assistant's moon sand and moon stone, each with random rotations. Required and above Mod Resources, because Forge's Mod
 * Resources answers a blockstate or texture from the FIRST mod that has it, and Cosmic Horizons and Ad Astra load before us.
 *
 * <p>2.6.14 (the owner 2026-11-19, "Make it round!"): the pack also carries assets/cosmos/shaders/program/black_hole.fsh,
 * Cosmic Horizons' black hole post effect with true distances instead of its largest-axis metric, so Gaia BH-1's shadow,
 * glow and accretion disc are round (with and without a shader pack: the effect runs after Oculus' final pass). The id
 * stays lunar_surface (options.txt and the pack pins name it).
 */
@Mod.EventBusSubscriber(modid = BonsSpaceProgram.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LunarSurfacePack {
    static final String ID = BonsSpaceProgram.MOD_ID + "/lunar_surface";

    private LunarSurfacePack() {
    }

    @SubscribeEvent
    public static void packs(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) {
            return;
        }
        var path = ModList.get().getModFileById(BonsSpaceProgram.MOD_ID).getFile().findResource("resourcepacks", "lunar_surface");
        event.addRepositorySource(consumer -> {
            Pack pack = Pack.m_245429_(ID, Component.m_237113_("Bons Space Program: Lunar Surface"), true,
                    name -> new PathPackResources(name, true, path), PackType.CLIENT_RESOURCES, Pack.Position.TOP,
                    PackSource.f_10528_);
            if (pack != null) {
                consumer.accept(pack);
            }
        });
    }
}
