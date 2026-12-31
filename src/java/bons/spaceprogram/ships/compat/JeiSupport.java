package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.BonsSpaceShips;
import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.block.LiquidFuel;
import bons.spaceprogram.ships.block.ThrusterKind;
import bons.spaceprogram.ships.engine.EngineContent;
import bons.spaceprogram.ships.engine.SolidBoosterSegmentBlock;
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
        // 2.17.0 (EN1, EN2, EN4, EN5, EN6)
        for (ThrusterKind k : new ThrusterKind[] {ThrusterKind.LAUNCH, ThrusterKind.JET}) {
            registration.addIngredientInfo((k == ThrusterKind.LAUNCH ? ModContent.LAUNCH_ENGINE : ModContent.JET_ENGINE).get(),
                    Component.m_237110_("bons_space_program.jei." + k.id, new Object[] {(long) k.strength() / 1000, k.fuelRate(), k.oxygenRate()}),
                    fuels(k));
        }
        registration.addIngredientInfo(ModContent.HEAVY_ROCKET_ENGINE.get(), Component.m_237110_("bons_space_program.jei.heavy_rocket_engine",
                new Object[] {(long) ThrusterKind.HEAVY_ROCKET.strength() / 1000, ThrusterKind.HEAVY_ROCKET.oxygenRate(), ThrusterKind.HEAVY_ROCKET.fuelRate()}));
        int seconds = SolidBoosterSegmentBlock.FULL * ShipsConfig.get(ShipsConfig.SOLID_BOOSTER_GRAIN_TICKS) / 20;
        Component booster = Component.m_237110_("bons_space_program.jei.solid_booster", new Object[] {(long) ThrusterKind.SOLID.strength() / 1000,
                SolidBoosterSegmentBlock.MOST, SolidBoosterSegmentBlock.FULL, seconds});
        registration.addIngredientInfo(ModContent.SOLID_BOOSTER.get(), booster);
        registration.addIngredientInfo(EngineContent.SOLID_BOOSTER_SEGMENT.get(), booster);
        registration.addIngredientInfo(EngineContent.SOLID_PROPELLANT.get(), booster);
        registration.addIngredientInfo(EngineContent.MANEUVERING_THRUSTER.get(), Component.m_237110_("bons_space_program.jei.maneuvering_thruster",
                new Object[] {(long) ThrusterKind.MANEUVERING.strength() / 1000, ThrusterKind.MANEUVERING.energyRate(),
                        ShipsConfig.get(ShipsConfig.MANEUVERING_THRUSTER_WATER)}));
        // 2.6.1 (C8)
        registration.addIngredientInfo(ModContent.HEAVY_NUCLEAR_THRUSTER.get(), Component.m_237110_("bons_space_program.jei.heavy_nuclear_thruster",
                new Object[] {(long) ThrusterKind.HEAVY_NUCLEAR.strength() / 1000, ThrusterKind.HEAVY_NUCLEAR.steamRate()}),
                closed(ThrusterKind.HEAVY_NUCLEAR));
        registration.addIngredientInfo(bons.spaceprogram.ships.reactor.ReactorContent.STEAM_REGULATOR.get(),
                Component.m_237115_("bons_space_program.jei.steam_regulator"));
        bons.spaceprogram.frontier.client.FrontierJei.info(registration);   // 2.19.0
    }

    /** 2.17.0: the liquids of this pack it burns, with how much of each a second at full power. */
    private static Component fuels(ThrusterKind kind) {
        net.minecraft.network.chat.MutableComponent out = Component.m_237115_("bons_space_program.jei.engine_fuels");
        for (LiquidFuel.Fuel f : LiquidFuel.present()) {
            out.m_130946_("\n").m_7220_(f.name()).m_130946_(": " + Math.round(20.0 * kind.fuelRate() * f.factor()) + " mB/s");
        }
        return out;
    }

    /** 2.15.0: the way back into the reactor, the comparator, and Overdrive unless the server has it off. */
    private static Component closed(ThrusterKind kind) {
        return ShipsConfig.on(ShipsConfig.NUCLEAR_OVERDRIVE)
                ? Component.m_237110_("bons_space_program.jei.nuclear_loop_overdrive",
                        new Object[] {Math.round((ThrusterKind.overdrivePush() - 1.0) * 100.0), kind.overdriveRate()})
                : Component.m_237115_("bons_space_program.jei.nuclear_loop");
    }
}
