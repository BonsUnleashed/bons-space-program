package bons.spaceprogram.ships;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.ships.space.LandingRecord;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.apache.logging.log4j.Logger;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;

/**
 * The ships part of Bons Space Program: Valkyrien Skies ships in Cosmic Horizons' space and the blocks to fly them.
 * Written as the pack's replacement for Starlance 2.0.1 and its library vtil 0.6.2, whose behaviour, art and
 * CC:Tweaked peripheral names it keeps (see projects/space_ships_20261013/DESIGN.md).
 */
public final class BonsSpaceShips {
    public static final String MOD_ID = BonsSpaceProgram.MOD_ID;
    public static final Logger LOG = BonsSpaceProgram.LOG;

    private BonsSpaceShips() {
    }

    public static void init(IEventBus mod) {
        ModContent.register(mod);
        bons.spaceprogram.ships.helm.HelmContent.register(mod);   // 2.10.0: the helm, the navigator, cockpit blocks
        bons.spaceprogram.ships.reactor.ReactorContent.register(mod);   // 2.15.0: the Steam Regulator
        bons.spaceprogram.ships.engine.EngineContent.register(mod);   // 2.17.0: boosters and maneuvering thrusters
        mod.addListener(BonsSpaceShips::commonSetup);
        MinecraftForge.EVENT_BUS.register(ServerEvents.class);
        MinecraftForge.EVENT_BUS.register(CommonEvents.class);
        RemovedThrusters.register();   // 2.6.2: worlds that held the removed thrusters load quietly
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ValkyrienSkiesMod.getApi().registerAttachment(LandingRecord.class, b -> {
                b.key(LandingRecord.KEY);
                return kotlin.Unit.INSTANCE;
            });
            ModContent.commonSetup();
            bons.spaceprogram.ships.mixin.Plugin.verifyLate();
            if (net.minecraftforge.fml.ModList.get().isLoaded("computercraft")) {
                bons.spaceprogram.ships.compat.ComputerPeripherals.register();
            }
            LOG.info("Bons Space Program [ships]: ship travel, ship blocks and Valkyrien Skies records ready");
        });
    }
}
