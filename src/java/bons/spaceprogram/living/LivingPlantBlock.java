package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A one-block cross-sprite plant. Stands on its planet's ground tag or any sturdy top face; the water variant always
 *  holds a water source (seagrass style) so it only exists under water. SRG names, no refmap (the pack's toolchain).
 *  2.6.18 (space sweep 7 A15): an optional touch (particles and a quiet sound when walked through, client only) and
 *  spores in the air on bloom days (client, animateTick). No tick of any kind. */
public class LivingPlantBlock extends BushBlock {
    private final TagKey<Block> ground;
    private final boolean water;
    private final VoxelShape shape;
    private final LivingTouch touch;

    public LivingPlantBlock(Properties properties, TagKey<Block> ground, boolean water, VoxelShape shape) {
        this(properties, ground, water, shape, null);
    }

    public LivingPlantBlock(Properties properties, TagKey<Block> ground, boolean water, VoxelShape shape, LivingTouch touch) {
        super(properties);
        this.ground = ground;
        this.water = water;
        this.shape = shape;
        this.touch = touch;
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
    public FluidState m_5888_(BlockState state) {
        return water ? Fluids.f_76193_.m_76068_(false) : Fluids.f_76191_.m_76145_();
    }

    @Override
    public BlockState m_7417_(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
                              BlockPos pos, BlockPos neighbourPos) {
        if (water) {
            level.m_186469_(pos, Fluids.f_76193_, Fluids.f_76193_.m_6718_(level));
        }
        if (!state.m_60710_(level, pos)) {
            return (water ? Blocks.f_49990_ : Blocks.f_50016_).m_49966_();
        }
        return state;
    }

    @Override
    public void m_7892_(BlockState state, Level level, BlockPos pos, Entity entity) {        // entityInside
        if (touch != null) {
            touch.touch(level, pos, entity);
        }
    }

    @Override
    public void m_214162_(BlockState state, Level level, BlockPos pos, RandomSource random) {      // animateTick
        LivingBloom.spores(level, pos, random);
    }
}
