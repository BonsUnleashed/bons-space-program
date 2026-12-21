package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.18 (space sweep 7 A17 c / d, lane air_big): the view trembles in a quake and under a close impact, through the pack's
 * Bons Shake Dial. The dial (bons_aquamirae_shake 1.0.0, a client mod of ours) exposes no hook of its own: it scales every
 * call of Aquamirae's CameraShake.shake(strength in degrees, duration in seconds) by its shake_percent (one
 * ModifyVariable at the head of that method; 0 % makes Aquamirae drop the shake). So the shake goes through that same
 * call: Aquamirae ticks it every frame (MinecraftHandler.onRunTick) and rotates the view by it (MixinGameRenderer), and
 * the dial applies to ours exactly as to the Shipbreaker's. Without both mods there is no shake at all, so no shake ever
 * escapes the dial. The Distortion Effects slider scales it too, and planet_camera_shake turns it off.
 */
final class PlanetShake {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static int state = -1;   // -1 unknown, 0 unavailable, 1 ready
    private static Method shake;
    private static long shakes;

    private PlanetShake() {
    }

    static String report() {
        return shakes == 0 ? "" : "camera shakes " + shakes;
    }

    private static boolean ready() {
        if (state < 0) {
            state = 0;
            if (ModList.get().isLoaded("aquamirae") && ModList.get().isLoaded("bons_aquamirae_shake")) {
                try {
                    shake = Class.forName("dev.obscuria.aquamirae.client.CameraShake").getMethod("shake", float.class, float.class);
                    state = 1;
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    LOG.warn("Bons Space Program [compat]: Aquamirae's CameraShake.shake not found ({}); quakes and impacts do not shake the view",
                            e.toString());
                }
            } else {
                LOG.info("Bons Space Program [compat]: quakes and impacts shake the view only with Aquamirae and Bons Shake Dial (the dial "
                        + "scales the shake); one of them is not installed, so there is none");
            }
        }
        return state == 1;
    }

    /** A shake of up to degrees for seconds (Aquamirae fades it out over that time), scaled by the dial and the slider. */
    static void shake(float degrees, float seconds) {
        if (!CompatConfig.planetCameraShake() || degrees <= 0F || seconds <= 0F || !ready()) {
            return;
        }
        float slider = Minecraft.m_91087_().f_91066_.m_231924_().m_231551_().floatValue();   // Distortion Effects
        if (slider <= 0F) {
            return;
        }
        try {
            shake.invoke(null, degrees * slider, seconds);
            shakes++;
        } catch (ReflectiveOperationException | RuntimeException e) {
            state = 0;
            LOG.warn("Bons Space Program [compat]: Aquamirae's camera shake failed ({}); no more shakes this session", e.toString());
        }
    }
}
