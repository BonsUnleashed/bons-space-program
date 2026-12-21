package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.LevelEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Up to 2.6.7 this switched Distant Horizons' rendering off in the dimensions of dh_no_rendering_in (Cosmic Horizons' star
 * systems, 2026-10-12: DH's passes cost 9-13 % of the render thread there) through DH's API override
 * (renderingEnabled().setValue(false)), on the belief that DH keeps the override apart from DistantHorizons.toml. It does
 * not: DH 3.3.2's QuickRenderToggleConfigEventHandler answers the override by saving rendererMode = DISABLED into the
 * file, and clearValue() restores nothing, so after one visit to a listed star system DH stayed off everywhere (the owner's
 * client from 2026-10-30 04:52:38 until 2026-10-31; space sweep 5).
 *
 * <p>2.6.8: Bons Space Program never calls DH's rendering API. A dh_no_rendering_in that still lists dimensions is
 * reported once, when the first world opens.
 */
public final class DhSpaceRendering {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static boolean reported;

    private DhSpaceRendering() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(DhSpaceRendering::levelLoad);
    }

    private static void levelLoad(LevelEvent.Load e) {
        if (reported || !(e.getLevel() instanceof ClientLevel)) {
            return;
        }
        reported = true;
        Set<String> listed = CompatConfig.dhNoRendering();
        if (!listed.isEmpty()) {
            LOG.warn("Bons Space Program [compat]: dh_no_rendering_in lists {} but is no longer applied (2.6.8): Distant Horizons 3.3 saves"
                    + " an API switch-off into DistantHorizons.toml as rendererMode = DISABLED and then stays off everywhere", listed);
        }
    }
}
