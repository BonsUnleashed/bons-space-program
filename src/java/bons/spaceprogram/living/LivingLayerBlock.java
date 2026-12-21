package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A layered drift like snow layers (2.6.18, space sweep 7 UR2: diamond dust on the ice giants' decks). Unlike snow it
 *  never ticks: no melting, and no random ticks, which in airless worlds would also pull Ad Astra's block pass into the
 *  section. It glitters: now and then a spark of light on its surface (client only). Stacks like snow layers. */
public class LivingLayerBlock extends SnowLayerBlock {
    public LivingLayerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public boolean m_6724_(BlockState state) {          // isRandomlyTicking
        return false;
    }

    @Override
    public void m_213898_(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {   // randomTick
    }

    @Override
    public void m_214162_(BlockState state, Level level, BlockPos pos, RandomSource random) {        // animateTick
        if (random.m_188503_(5) == 0) {
            double top = pos.m_123342_() + state.m_61143_(f_56581_) * 0.125D + 0.03D;
            level.m_7106_(ParticleTypes.f_175829_, pos.m_123341_() + random.m_188500_(), top, pos.m_123343_() + random.m_188500_(),
                    0.0D, 0.0D, 0.0D);
        }
    }
}
