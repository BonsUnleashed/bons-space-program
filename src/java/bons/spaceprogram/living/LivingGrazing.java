package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The hook for grazers (2.6.18, space sweep 7 A15 e; the herds lane calls it where a grazer picks its plant).
 *
 * <ul>
 *   <li>{@link #isFresh(BlockState)}: a plant a grazer may eat (a whole Living Worlds plant that can be browsed): use it
 *       in the search for the next plant, so a herd moves on from cropped ground;</li>
 *   <li>{@link #graze(Level, BlockPos)}: the bite, when the eating clip starts: the plant shows it is cropped and grows
 *       back by itself later (one scheduled tick). Returns true if there was a whole plant to eat.</li>
 * </ul>
 * Plants that can be browsed today (bons_space_program): rime_tuft (Glacio), sporeling (the Martian cathedrals),
 * sulphur_sprout (Venus), ferro_bloom (J-1900).
 */
public final class LivingGrazing {
    private LivingGrazing() {
    }

    public static boolean isFresh(BlockState state) {
        return state.m_60734_() instanceof LivingBrowsePlantBlock && !state.m_61143_(LivingBrowsePlantBlock.BROWSED);
    }

    public static boolean graze(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        BlockState state = level.m_8055_(pos);
        return state.m_60734_() instanceof LivingBrowsePlantBlock plant && plant.browse(server, pos, state);
    }
}
