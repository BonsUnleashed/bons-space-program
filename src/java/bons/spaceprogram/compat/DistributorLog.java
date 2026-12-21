package bons.spaceprogram.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Debug line (debug.log) for sweep item F15: a running distributor rebuilt its bubble on its first tick. */
public final class DistributorLog {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");

    private DistributorLog() {
    }

    public static void rebuilt(ServerLevel level, BlockPos pos) {
        LOG.debug("Bons Space Program [compat]: oxygen distributor at {} {} {} in {} rebuilt its bubble on its first tick", pos.m_123341_(),
                pos.m_123342_(), pos.m_123343_(), level.m_46472_().m_135782_());
    }
}
