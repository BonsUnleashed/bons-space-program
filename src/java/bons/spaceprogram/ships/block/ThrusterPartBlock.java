package bons.spaceprogram.ships.block;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One of the other blocks of a big thruster (2.6.1, C8): solid but not drawn (the core block draws the whole engine),
 * letting light through, and a doorway to the core for redstone, energy cables, steam tubes, water pipes, computers, the
 * wrench and Jade (its block entity finds the core). Breaking it by hand breaks the whole engine and drops the engine
 * once (with a tool that could break the core); an explosion takes the whole engine with it. A part whose core is gone
 * (a command, another mod) removes itself on its next random tick, never while a chunk around it is merely unloaded.
 */
public class ThrusterPartBlock extends Block implements EntityBlock {
    private final ThrusterKind kind;
    private final Supplier<Block> core;

    public ThrusterPartBlock(ThrusterKind kind, Properties properties, Supplier<Block> core) {
        super(properties);
        this.kind = kind;
        this.core = core;
    }

    public ThrusterKind kind() {
        return kind;
    }

    @Override
    public RenderShape m_7514_(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public boolean m_7420_(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    public float m_7749_(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return new ThrusterPartBlockEntity(pos, state);
    }

    @Override
    public ItemStack m_7397_(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(core.get());
    }

    @Override
    public void m_6861_(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.m_6861_(state, level, pos, block, from, moving);
        if (!level.f_46443_ && level.m_7702_(pos) instanceof ThrusterPartBlockEntity be) {
            ThrusterBlockEntity c = be.core();
            if (c != null) {
                c.partNeighborChanged();
            }
        }
    }

    /** 2.15.0 (ND8): a comparator at any block of the engine reads its steam. */
    @Override
    public boolean m_7278_(BlockState state) {
        return kind.nuclear();
    }

    @Override
    public int m_6782_(BlockState state, Level level, BlockPos pos) {
        ThrusterBlockEntity c = level.m_7702_(pos) instanceof ThrusterPartBlockEntity be ? be.core() : null;
        return c == null || !kind.nuclear() ? 0 : c.comparator();
    }

    @Override
    public void m_5707_(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.f_46443_ && level.m_7702_(pos) instanceof ThrusterPartBlockEntity be) {
            ThrusterBlockEntity c = be.core();
            if (c != null && c.m_58900_().m_60734_() instanceof BigThrusterBlock big) {
                BlockPos corePos = c.m_58899_();
                BlockState coreState = c.m_58900_();
                if (!player.m_7500_() && coreState.canHarvestBlock(level, corePos, player)) {
                    // the engine drops as if its core had been broken with this player's tool
                    Block.m_49881_(coreState, level, corePos, c, player, player.m_21205_());
                }
                big.removeParts(level, corePos, coreState, pos);
                level.m_7731_(corePos, Blocks.f_50016_.m_49966_(), 35);
                level.m_46796_(2001, corePos, Block.m_49956_(coreState));
            }
        }
        super.m_5707_(level, pos, state, player);
    }

    @Override
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        ThrusterBlockEntity c = level.m_7702_(pos) instanceof ThrusterPartBlockEntity be ? be.core() : null;
        super.onBlockExploded(state, level, pos, explosion);
        if (c != null && !level.f_46443_ && c.m_58900_().m_60734_() instanceof BigThrusterBlock big) {
            BlockPos corePos = c.m_58899_();
            big.removeParts(level, corePos, c.m_58900_(), null);
            level.m_46961_(corePos, true);
        }
    }

    @Override
    public void m_213898_(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.m_7702_(pos) instanceof ThrusterPartBlockEntity be && be.surroundingsLoaded() && be.core() == null) {
            level.m_7731_(pos, Blocks.f_50016_.m_49966_(), 3);
        }
    }
}
