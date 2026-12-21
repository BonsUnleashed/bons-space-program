package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A bracket fungus (2.6.18, space sweep 7 A16 a): a shelf 4 pixels thick sticking 14 pixels out of a wall, its top
 *  firm to stand on. facing = the way it sticks out; it needs a sturdy wall behind it. ShelfStairFeature lays them up the
 *  cathedrals' pillars one block apart, a stair to the roof. No tick. */
public class LivingShelfBlock extends HorizontalDirectionalBlock {
    private static final VoxelShape NORTH = Block.m_49796_(0.0D, 4.0D, 2.0D, 16.0D, 8.0D, 16.0D);
    private static final VoxelShape SOUTH = Block.m_49796_(0.0D, 4.0D, 0.0D, 16.0D, 8.0D, 14.0D);
    private static final VoxelShape EAST = Block.m_49796_(0.0D, 4.0D, 0.0D, 14.0D, 8.0D, 16.0D);
    private static final VoxelShape WEST = Block.m_49796_(2.0D, 4.0D, 0.0D, 16.0D, 8.0D, 16.0D);

    public LivingShelfBlock(Properties properties) {
        super(properties);
        this.m_49959_(this.m_49965_().m_61090_().m_61124_(f_54117_, Direction.NORTH));
    }

    @Override
    protected void m_7926_(StateDefinition.Builder<Block, BlockState> builder) {   // createBlockStateDefinition
        builder.m_61104_(f_54117_);
    }

    @Override
    public VoxelShape m_5940_(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {   // getShape
        switch (state.m_61143_(f_54117_)) {
            case SOUTH:
                return SOUTH;
            case EAST:
                return EAST;
            case WEST:
                return WEST;
            default:
                return NORTH;
        }
    }

    @Override
    public boolean m_7898_(BlockState state, LevelReader level, BlockPos pos) {   // canSurvive: a sturdy wall behind it
        Direction out = state.m_61143_(f_54117_);
        BlockPos wall = pos.m_121945_(out.m_122424_());
        return level.m_8055_(wall).m_60783_(level, wall, out);
    }

    @Override
    public BlockState m_7417_(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos,
                              BlockPos neighbourPos) {                         // updateShape: falls when its wall goes
        if (direction == state.m_61143_(f_54117_).m_122424_() && !this.m_7898_(state, level, pos)) {
            return Blocks.f_50016_.m_49966_();
        }
        return state;
    }

    @Override
    public BlockState m_5573_(BlockPlaceContext context) {                    // placed by a player on a wall
        Direction face = context.m_43719_();
        Direction out = face.m_122434_().m_122479_() ? face : context.m_8125_().m_122424_();
        BlockState state = this.m_49966_().m_61124_(f_54117_, out);
        return this.m_7898_(state, context.m_43725_(), context.m_8083_()) ? state : null;
    }
}
