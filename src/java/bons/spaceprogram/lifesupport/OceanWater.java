package bons.spaceprogram.lifesupport;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * LIFE-05 (2.1.0): Europa's ocean stays liquid around what players put in it. In airless worlds Ad Astra visits random
 * positions of every chunk section that holds a randomly ticking block and, below -20 C, turns water sources into ice
 * and dries waterlogged blocks (EnvironmentEffects.tickCold, javap 1.15.20). Europa's own terrain has nothing that ticks
 * randomly, so its ocean froze only where a player placed kelp, copper, ice and the like: then that whole 16x16x16
 * section froze within minutes, the kelp included, and the new ice kept it ticking. Ad Astra's EnvironmentTickEvent
 * (fired before it acts on a position; any false = leave the position alone) answers false for every position that
 * holds water (sources, flowing water, waterlogged blocks, kelp, seagrass) below -20 C in liquid_ocean_dimensions.
 * Living things' temperatures and every other block rule stay as they are.
 */
public final class OceanWater {
    private OceanWater() {
    }

    /** Ad Astra's EnvironmentTickEvent (server thread, airless levels only): false = Ad Astra leaves this position alone. */
    static boolean tick(ServerLevel level, BlockPos pos, BlockState state, short temperature) {
        if (temperature >= -20) {
            return true;   // only the cold branch freezes water
        }
        Set<ResourceKey<Level>> oceans = LifeConfig.liquidOceanDimensions();
        return oceans.isEmpty() || !oceans.contains(level.m_46472_()) || state.m_60819_().m_76178_();
    }
}
