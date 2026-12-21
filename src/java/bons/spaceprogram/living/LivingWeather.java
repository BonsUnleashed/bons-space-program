package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Client-side memory of the last rain a weather-answering plant saw (2.6.18, space sweep 7 A15 f, A16 g): plants steam
 *  in the rain and drip or steam for a while after it. One value per client, for the world the player is in; nothing is
 *  saved or sent. */
final class LivingWeather {
    private static long lastWet = Long.MIN_VALUE / 2;
    private static ResourceKey<Level> lastWetLevel;

    private LivingWeather() {
    }

    /** True while rain falls on the block above pos (and remembers it). */
    static boolean wet(Level level, BlockPos pos) {
        if (level.m_46471_() && level.m_45527_(pos.m_7494_())) {
            lastWet = level.m_46467_();
            lastWetLevel = level.m_46472_();
            return true;
        }
        return false;
    }

    /** True for {@code ticks} after the last rain this client saw on a weather plant in this world. */
    static boolean after(Level level, long ticks) {
        return level.m_46472_() == lastWetLevel && level.m_46467_() - lastWet < ticks;
    }
}
