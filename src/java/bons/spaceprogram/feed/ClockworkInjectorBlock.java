package bons.spaceprogram.feed;

import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntityTicker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.valkyrienskies.kelvin.util.INodeBlock;

/**
 * The injector block WITH Clockwork (2.8.4; only {@link ClockworkFeed} names it, and only when vs_clockwork is loaded): a
 * Kelvin node, so Clockwork's ducts connect on any face. Node placement and removal as in 2.8.3's FuelInjectorBlock.
 *
 * <p>2.8.9: {@link FuelInjectorBlock} is a vanilla block now, so this variant (Clockwork means Create is loaded too) keeps
 * Create's IBE itself and Create's ticker for its SmartBlockEntity (client and server, exactly what IBE's default ticker
 * gave 2.8.4); its block entity comes from the registered type as before.
 */
public class ClockworkInjectorBlock extends FuelInjectorBlock implements INodeBlock, IBE<SmartBlockEntity> {
    public ClockworkInjectorBlock(Properties properties) {
        super(properties);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Class<SmartBlockEntity> getBlockEntityClass() {
        return (Class<SmartBlockEntity>) (Class<?>) ClockworkInjectorBlockEntity.class;
    }

    @Override
    @SuppressWarnings("unchecked")
    public BlockEntityType<? extends SmartBlockEntity> getBlockEntityType() {
        return (BlockEntityType<? extends SmartBlockEntity>) BonsThrusterFeed.INJECTOR_BE.get();
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        return new SmartBlockEntityTicker<>();
    }

    @Override
    public void m_6807_(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.m_6807_(state, level, pos, oldState, moved);
        nodePlace(state, level, pos, oldState, moved);
    }

    @Override
    public void m_6810_(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        nodeRemove(state, level, pos, newState, moved);
        super.m_6810_(state, level, pos, newState, moved);
    }
}
