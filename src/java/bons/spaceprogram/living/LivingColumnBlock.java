package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One segment of a column plant (kelp, tendril, tube worm, spindle). A column is a chain of body blocks ending in a
 *  tip block, growing either up from a floor or down from a ceiling. Each segment survives while the block it grows
 *  away from is another segment of the same family or a sturdy face. Placed by minecraft:block_column at world
 *  generation; no growth ticks. The water variant always holds a water source. 2.6.18: bloom-day spores (client). */
public class LivingColumnBlock extends Block {
    private static final VoxelShape SHAPE = Block.m_49796_(3.0D, 0.0D, 3.0D, 13.0D, 16.0D, 13.0D);
    public final String family;
    public final Direction growth;
    public final boolean water;

    public LivingColumnBlock(Properties properties, String family, Direction growth, boolean water) {
        super(properties);
        this.family = family;
        this.growth = growth;
        this.water = water;
    }

    private boolean sameFamily(BlockState state) {
        return state.m_60734_() instanceof LivingColumnBlock other && other.family.equals(family);
    }

    /** 2.6.18 (A19 Dark Earth): a column that hangs (growth DOWN) also holds under leaves, as vanilla's mangrove
     *  propagule does under mangrove leaves. Leaves have no sturdy face, so Dark Earth's lantern fruit (hung under the
     *  lantern trees' leaves by the tree decorator) dropped off at the trees' first leaf ticks: the census rig found 178
     *  fruit items on the ground in 512 fresh chunks. */
    @Override
    public boolean m_7898_(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos anchor = pos.m_121945_(growth.m_122424_());
        BlockState against = level.m_8055_(anchor);
        return sameFamily(against) || against.m_60783_(level, anchor, growth)
                || growth == Direction.DOWN && against.m_204336_(BlockTags.f_13035_);   // is(#minecraft:leaves)
    }

    @Override
    public BlockState m_7417_(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
                              BlockPos pos, BlockPos neighbourPos) {
        if (water) {
            level.m_186469_(pos, Fluids.f_76193_, Fluids.f_76193_.m_6718_(level));
        }
        if (direction == growth.m_122424_() && !m_7898_(state, level, pos)) {
            return (water ? Blocks.f_49990_ : Blocks.f_50016_).m_49966_();
        }
        return state;
    }

    @Override
    public VoxelShape m_5940_(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public FluidState m_5888_(BlockState state) {
        return water ? Fluids.f_76193_.m_76068_(false) : Fluids.f_76191_.m_76145_();
    }

    /** 2.6.18 (space sweep 7 A15 g): spores in the air on bloom days (client). */
    @Override
    public void m_214162_(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
        LivingBloom.spores(level, pos, random);
    }
}
