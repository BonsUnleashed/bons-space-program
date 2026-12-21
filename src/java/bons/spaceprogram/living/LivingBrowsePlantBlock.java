package bons.spaceprogram.living;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A sprite plant that grazers eat (2.6.18, space sweep 7 A15 e): browsed=true shows it cropped. It grows back with one
 *  scheduled tick 12,000 to 24,000 ticks after the bite (or at the next bloom day's dawn, if that comes first); nothing
 *  ticks until something is eaten. LivingGrazing.graze is the hook the grazers call. */
public class LivingBrowsePlantBlock extends LivingPlantBlock {
    public static final BooleanProperty BROWSED = BooleanProperty.m_61465_("browsed");

    public LivingBrowsePlantBlock(Properties properties, TagKey<Block> ground, boolean water, VoxelShape shape, LivingTouch touch) {
        super(properties, ground, water, shape, touch);
        this.m_49959_(this.m_49965_().m_61090_().m_61124_(BROWSED, Boolean.FALSE));
    }

    @Override
    protected void m_7926_(StateDefinition.Builder<Block, BlockState> builder) {   // createBlockStateDefinition
        builder.m_61104_(BROWSED);
    }

    /** Bite it: true if it was whole (it is browsed now and will grow back). Server side. */
    public boolean browse(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.m_61143_(BROWSED)) {
            return false;
        }
        level.m_7731_(pos, state.m_61124_(BROWSED, Boolean.TRUE), 2);
        level.m_186460_(pos, this, LivingBloom.regrowDelay(level, 12000, 24000));
        return true;
    }

    @Override
    public void m_213897_(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {   // tick: grows back
        if (state.m_61143_(BROWSED)) {
            level.m_7731_(pos, state.m_61124_(BROWSED, Boolean.FALSE), 2);
        }
    }
}
