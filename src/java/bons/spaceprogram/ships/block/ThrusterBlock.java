package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A thruster: pushes its ship toward its facing (the exhaust leaves the opposite face). Placed facing where the player
 * looks (sneak: the other way). Adjacent thrusters of the same kind, facing and mode in one plane share power, energy and
 * fuel (see ThrusterGroup). {@code lit} shows that it is asked to thrust (no light; it changes without neighbour updates).
 * 2.6.12 (space sweep 6 B9): only the two nuclear thrusters set it, the only ones with a lit model; the property stays on
 * every thruster so saved states load.
 */
public class ThrusterBlock extends DirectionalBlock implements EntityBlock {
    public static final BooleanProperty LIT = BlockStateProperties.f_61443_;
    private final ThrusterKind kind;
    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

    public ThrusterBlock(ThrusterKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        m_49959_(m_49965_().m_61090_().m_61124_(f_52588_, Direction.NORTH).m_61124_(LIT, false));
        for (Direction d : Direction.values()) {
            shapes.put(d, kind == ThrusterKind.AIR ? airShape(d) : Shapes.m_83144_());
        }
    }

    /** The air thruster is a 10 x 10 x 8 pixel box on its facing side. */
    private static VoxelShape airShape(Direction d) {
        return switch (d) {
            case DOWN -> Block.m_49796_(3, 0, 3, 13, 8, 13);
            case UP -> Block.m_49796_(3, 8, 3, 13, 16, 13);
            case NORTH -> Block.m_49796_(3, 3, 0, 13, 13, 8);
            case SOUTH -> Block.m_49796_(3, 3, 8, 13, 13, 16);
            case WEST -> Block.m_49796_(0, 3, 3, 8, 13, 13);
            case EAST -> Block.m_49796_(8, 3, 3, 16, 13, 13);
        };
    }

    public ThrusterKind kind() {
        return kind;
    }

    @Override
    protected void m_7926_(StateDefinition.Builder<Block, BlockState> builder) {
        builder.m_61104_(f_52588_, LIT);
    }

    @Override
    public BlockState m_5573_(BlockPlaceContext ctx) {
        Direction dir = ctx.m_7820_();
        if (ctx.m_7078_()) {
            dir = dir.m_122424_();
        }
        return m_49966_().m_61124_(f_52588_, dir);
    }

    @Override
    public VoxelShape m_5940_(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapes.get(state.m_61143_(f_52588_));
    }

    @Override
    public BlockState m_6843_(BlockState state, Rotation rotation) {
        return state.m_61124_(f_52588_, rotation.m_55954_(state.m_61143_(f_52588_)));
    }

    @Override
    public BlockState m_6943_(BlockState state, Mirror mirror) {
        return state.m_60717_(mirror.m_54846_(state.m_61143_(f_52588_)));
    }

    @Override
    public BlockEntity m_142194_(BlockPos pos, BlockState state) {
        return new ThrusterBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> m_142354_(Level level, BlockState state, BlockEntityType<T> type) {
        if (!ModContent.isThrusterType(type)) {
            return null;
        }
        return level.f_46443_ ? (l, p, s, be) -> ((ThrusterBlockEntity) be).clientTick()
                : (l, p, s, be) -> ((ThrusterBlockEntity) be).serverTick((ServerLevel) l);
    }

    @Override
    public void m_6861_(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.m_6861_(state, level, pos, block, from, moving);
        if (!level.f_46443_ && level.m_7702_(pos) instanceof ThrusterBlockEntity be) {
            be.neighborChanged(from);
        }
    }

    /** 2.15.0 (ND8): a comparator reads the steam a nuclear thruster holds. */
    @Override
    public boolean m_7278_(BlockState state) {
        return kind.nuclear();
    }

    @Override
    public int m_6782_(BlockState state, Level level, BlockPos pos) {
        return kind.nuclear() && level.m_7702_(pos) instanceof ThrusterBlockEntity be ? be.comparator() : 0;
    }

    @Override
    public void m_5871_(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.m_5871_(stack, level, tooltip, flag);
        tooltip.add(ModContent.thrusterTooltip(kind));
    }
}
