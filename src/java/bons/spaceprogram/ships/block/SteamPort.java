package bons.spaceprogram.ships.block;

import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;

/**
 * The guarded way from the nuclear thrusters to Mekanism's gas capability (2.6.1, C8): every call into
 * bons.spaceprogram.ships.compat.MekanismSteam sits behind {@link #ON}, so the thrusters load without Mekanism (they just
 * never get steam). A changed Mekanism API switches the steam input off with one warning instead of stopping the game
 * (as MekanismOxygen does since 2.1.0, COMPAT-03).
 */
final class SteamPort {
    static final boolean ON = init();

    private SteamPort() {
    }

    private static boolean init() {
        if (!ModList.get().isLoaded("mekanism")) {
            return false;
        }
        try {
            return bons.spaceprogram.ships.compat.MekanismSteam.ready();
        } catch (LinkageError | RuntimeException e) {
            LogManager.getLogger("Bons Space Program").warn(
                    "Bons Space Program [ships]: Mekanism's gas API not usable ({}); nuclear thrusters get no steam", e.toString());
            return false;
        }
    }

    static boolean isGas(Capability<?> cap) {
        return ON && bons.spaceprogram.ships.compat.MekanismSteam.isGas(cap);
    }

    static LazyOptional<?> handler(ThrusterBlockEntity be) {
        return ON ? bons.spaceprogram.ships.compat.MekanismSteam.handler(be) : LazyOptional.empty();
    }
}
