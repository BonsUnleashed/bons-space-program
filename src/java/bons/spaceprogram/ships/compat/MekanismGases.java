package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.BonsSpaceShips;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.gas.Gas;
import mekanism.api.chemical.gas.GasBuilder;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 2.15.0 (the closed cycle): spent steam, what a nuclear thruster breathes out of its cooling side when a tube draws on it.
 * Neither engines nor Mekanism's turbine run on it; the Steam Regulator puts it back into the reactor. Only with Mekanism.
 */
public final class MekanismGases {
    private static final DeferredRegister<Gas> GASES = DeferredRegister.create(MekanismAPI.GAS_REGISTRY_NAME, BonsSpaceShips.MOD_ID);
    static final RegistryObject<Gas> SPENT_STEAM = GASES.register("spent_steam", () -> new Gas(GasBuilder.builder().tint(0x9FB9C4)));

    private MekanismGases() {
    }

    public static void register(IEventBus mod) {
        GASES.register(mod);
    }
}