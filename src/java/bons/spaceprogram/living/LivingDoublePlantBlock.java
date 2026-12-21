package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A two-block tall cross-sprite plant (vanilla DoublePlantBlock rules: lower half on the ground, upper half above).
 *  2.6.18 (space sweep 7 A15 f, g): spores on bloom days; a plant that answers the weather (the cinder pitcher) glows
 *  harder and breathes steam while rain falls on it and drips for a minute after. All client side (animateTick). */
public class LivingDoublePlantBlock extends DoublePlantBlock {
    private final TagKey<Block> ground;
    private final VoxelShape shape;
    private final boolean weather;

    public LivingDoublePlantBlock(Properties properties, TagKey<Block> ground, VoxelShape shape) {
        this(properties, ground, shape, false);
    }

    public LivingDoublePlantBlock(Properties properties, TagKey<Block> ground, VoxelShape shape, boolean weather) {
        super(properties);
        this.ground = ground;
        this.shape = shape;
        this.weather = weather;
    }

    @Override
    protected boolean m_6266_(BlockState floor, BlockGetter level, BlockPos pos) {
        return floor.m_204336_(ground) || floor.m_60783_(level, pos, Direction.UP);
    }

    @Override
    public VoxelShape m_5940_(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Vec3 off = state.m_60824_(level, pos);
        return shape.m_83216_(off.f_82479_, off.f_82480_, off.f_82481_);
    }

    @Override
    public void m_214162_(BlockState state, Level level, BlockPos pos, RandomSource r) {      // animateTick
        LivingBloom.spores(level, pos, r);
        if (!weather || state.m_61143_(f_52858_) != DoubleBlockHalf.UPPER) {
            return;
        }
        double x = pos.m_123341_() + 0.5D, y = pos.m_123342_() + 0.75D, z = pos.m_123343_() + 0.5D;
        if (LivingWeather.wet(level, pos)) {
            if (r.m_188503_(3) == 0) {           // steam from the open throat
                level.m_7106_(ParticleTypes.f_123796_, x + (r.m_188500_() - 0.5D) * 0.3D, y, z + (r.m_188500_() - 0.5D) * 0.3D,
                        0.0D, 0.03D + r.m_188500_() * 0.02D, 0.0D);
            }
            if (r.m_188503_(4) == 0) {           // the throat glows harder: embers deep inside
                level.m_7106_(ParticleTypes.f_175834_, x + (r.m_188500_() - 0.5D) * 0.2D, y - 0.25D, z + (r.m_188500_() - 0.5D) * 0.2D,
                        0.0D, 0.005D, 0.0D);
            }
        } else if (LivingWeather.after(level, 1200L) && r.m_188503_(4) == 0) {
            // for a minute after the storm the lip drips
            level.m_7106_(ParticleTypes.f_175824_, x + (r.m_188500_() - 0.5D) * 0.5D, y - 0.1D, z + (r.m_188500_() - 0.5D) * 0.5D,
                    0.0D, 0.0D, 0.0D);
        }
    }
}
