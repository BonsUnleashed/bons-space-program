package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.BonsSpaceShips;
import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.block.ThrusterKind;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * JEI: an information page for each thruster saying what it needs to push (2.1.0, EXPLAIN), with the server's numbers
 * (server configs reach the client before JEI loads its recipes). JEI lists what the creative tab holds; since 2.1.0
 * the five rocket tier blocks are no longer added on top (they stay registered, nothing reads them).
 */
@JeiPlugin
public final class JeiSupport implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return new ResourceLocation(BonsSpaceShips.MOD_ID, "jei_plugin");
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        // 2.6.2: no thruster, large or heavy thruster any more (the owner 2026-10-28: the thrusters that ran on electricity alone)
        registration.addIngredientInfo(ModContent.AIR_THRUSTER.get(), Component.m_237110_("bons_space_program.jei.air_thruster",
                new Object[] {ThrusterKind.AIR.energyRate(), ShipsConfig.get(ShipsConfig.AIR_THRUSTER_WATER)}));
        int oxygen = ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL);
        registration.addIngredientInfo(ModContent.POWERFUL_THRUSTER.get(), Component.m_237110_("bons_space_program.jei.powerful_thruster",
                new Object[] {oxygen, 2 * oxygen}));
        // 2.6.1 (C8)
        registration.addIngredientInfo(ModContent.NUCLEAR_THRUSTER.get(), Component.m_237110_("bons_space_program.jei.nuclear_thruster",
                new Object[] {(long) ThrusterKind.NUCLEAR.strength() / 1000, ThrusterKind.NUCLEAR.steamRate()}));
        registration.addIngredientInfo(ModContent.HEAVY_NUCLEAR_THRUSTER.get(), Component.m_237110_("bons_space_program.jei.heavy_nuclear_thruster",
                new Object[] {(long) ThrusterKind.HEAVY_NUCLEAR.strength() / 1000, ThrusterKind.HEAVY_NUCLEAR.steamRate()}));
    }
}
