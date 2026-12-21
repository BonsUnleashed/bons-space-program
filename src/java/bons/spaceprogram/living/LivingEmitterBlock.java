package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A full block of the giant flora that shows something happening, client side only (2.6.18, space sweep 7 A16):
 *  DRIP   the cathedral's hive masses weep bright drops that fall to the floor far below;
 *  VENT   a black smoker's mouth pours a dark plume and bubbles into the water above it;
 *  STEAM  a Pitcher Titan's crown steams in the acid rain and for three minutes after it.
 *  No tick of any kind on the server; animateTick runs only for blocks near a player, under the Particles setting. */
public class LivingEmitterBlock extends Block {
    public enum Kind { DRIP, VENT, STEAM }

    private final Kind kind;

    public LivingEmitterBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public void m_214162_(BlockState state, Level level, BlockPos pos, RandomSource r) {      // animateTick
        double x = pos.m_123341_(), y = pos.m_123342_(), z = pos.m_123343_();
        switch (kind) {
            case DRIP:
                if (r.m_188503_(4) == 0 && level.m_8055_(pos.m_7495_()).m_60795_()) {
                    level.m_7106_(ParticleTypes.f_123800_, x + 0.15D + r.m_188500_() * 0.7D, y - 0.05D, z + 0.15D + r.m_188500_() * 0.7D,
                            0.0D, 0.0D, 0.0D);
                }
                break;
            case VENT:
                for (int i = 0; i < 2; i++) {
                    level.m_7106_(ParticleTypes.f_123755_, x + 0.3D + r.m_188500_() * 0.4D, y + 1.05D, z + 0.3D + r.m_188500_() * 0.4D,
                            0.0D, 0.06D + r.m_188500_() * 0.04D, 0.0D);
                }
                if (r.m_188503_(2) == 0) {
                    level.m_7106_(ParticleTypes.f_123774_, x + 0.3D + r.m_188500_() * 0.4D, y + 1.05D, z + 0.3D + r.m_188500_() * 0.4D,
                            0.0D, 0.04D, 0.0D);
                }
                break;
            case STEAM:
                boolean wet = LivingWeather.wet(level, pos);
                if ((wet && r.m_188503_(2) == 0) || (!wet && LivingWeather.after(level, 3600L) && r.m_188503_(5) == 0)) {
                    level.m_7106_(ParticleTypes.f_123796_, x + r.m_188500_(), y + 1.05D, z + r.m_188500_(),
                            0.0D, 0.04D + r.m_188500_() * 0.03D, 0.0D);
                }
                break;
            default:
                break;
        }
    }
}
