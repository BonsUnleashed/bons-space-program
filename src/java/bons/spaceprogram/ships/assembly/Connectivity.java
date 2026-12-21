package bons.spaceprogram.ships.assembly;

import java.util.EnumSet;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BaseCoralPlantTypeBlock;
import net.minecraft.world.level.block.BaseCoralWallFanBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Which neighbours a block holds on to when the rocket assembler gathers a structure (vtil's rules): two blocks join only
 * if each holds on toward the other. Most blocks hold all six faces; plants, torches, candles, pressure plates, redstone
 * dust and cakes only their support below; carpets and campfires everything but the top; wall-mounted things (wall
 * torches, banners, coral fans, buttons, levers) only their wall; slabs, trapdoors, fence gates, doors, chains, stems and
 * tall plants follow their shape. That is what lets a rocket stand on bottom slabs, carpets, closed trapdoors or fence
 * gates and lift off without its pad. Air and fluid blocks (water, lava, also source blocks) separate.
 *
 * <p>Fixes against vtil: fluid sources no longer count as solid (a rocket touching a lake took the lake), waterlogged
 * slabs and trapdoors keep their separating shape, and redstone wall torches use the wall rule (vtil gave them the
 * standing-torch rule, so they were left behind).
 */
public final class Connectivity {
    private static final Set<Direction> ALL = EnumSet.allOf(Direction.class);
    private static final Set<Direction> DOWN = EnumSet.of(Direction.DOWN);
    private static final Set<Direction> NOT_UP = EnumSet.complementOf(EnumSet.of(Direction.UP));
    private static final Set<Direction> NOT_DOWN = EnumSet.complementOf(EnumSet.of(Direction.DOWN));

    private Connectivity() {
    }

    /** A gap: air, or a fluid block. */
    public static boolean separates(BlockState state) {
        return state.m_60795_() || state.m_60734_() instanceof LiquidBlock;
    }

    /** The faces {@code state} holds on to. */
    public static Set<Direction> holds(BlockState state) {
        Block b = state.m_60734_();
        if (b instanceof RedstoneWallTorchBlock || b instanceof WallTorchBlock || b instanceof WallBannerBlock || b instanceof BaseCoralWallFanBlock) {
            return EnumSet.of(state.m_61143_(BlockStateProperties.f_61374_).m_122424_());
        }
        if (b instanceof FaceAttachedHorizontalDirectionalBlock) {
            Direction facing = state.m_61143_(BlockStateProperties.f_61374_);
            Direction support = switch (state.m_61143_(BlockStateProperties.f_61376_)) {
                case FLOOR -> Direction.DOWN;
                case CEILING -> Direction.UP;
                case WALL -> facing.m_122424_();
            };
            return EnumSet.of(support);
        }
        if (b instanceof AttachedStemBlock) {
            return EnumSet.of(Direction.DOWN, state.m_61143_(BlockStateProperties.f_61374_));
        }
        if (b instanceof DoublePlantBlock) {
            return state.m_61143_(BlockStateProperties.f_61401_) == DoubleBlockHalf.LOWER ? EnumSet.of(Direction.DOWN, Direction.UP) : DOWN;
        }
        if (b instanceof ChainBlock) {
            Direction.Axis axis = state.m_61143_(BlockStateProperties.f_61365_);
            return EnumSet.of(Direction.m_122390_(Direction.AxisDirection.POSITIVE, axis), Direction.m_122390_(Direction.AxisDirection.NEGATIVE, axis));
        }
        if (b instanceof SlabBlock) {
            SlabType type = state.m_61143_(BlockStateProperties.f_61397_);
            return type == SlabType.TOP ? NOT_DOWN : type == SlabType.BOTTOM ? NOT_UP : ALL;
        }
        if (b instanceof TrapDoorBlock) {
            boolean open = state.m_61143_(BlockStateProperties.f_61446_);
            boolean top = state.m_61143_(BlockStateProperties.f_61402_) == Half.TOP;
            Set<Direction> out = EnumSet.noneOf(Direction.class);
            if (open || top) {
                out.add(Direction.UP);
            }
            if (open || !top) {
                out.add(Direction.DOWN);
            }
            Direction facing = state.m_61143_(BlockStateProperties.f_61374_);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (!open || d != facing) {
                    out.add(d);
                }
            }
            return out;
        }
        if (b instanceof FenceGateBlock) {
            Direction facing = state.m_61143_(BlockStateProperties.f_61374_);
            return EnumSet.of(Direction.UP, Direction.DOWN, facing.m_122427_(), facing.m_122428_());
        }
        if (b instanceof DoorBlock) {
            Direction facing = state.m_61143_(BlockStateProperties.f_61374_);
            Direction hinge = state.m_61143_(BlockStateProperties.f_61394_) == DoorHingeSide.LEFT ? facing.m_122427_() : facing.m_122428_();
            return EnumSet.of(Direction.UP, Direction.DOWN, facing, hinge);
        }
        if (b instanceof CampfireBlock || b instanceof CarpetBlock) {
            return NOT_UP;
        }
        if (b instanceof AbstractCandleBlock || b instanceof BambooSaplingBlock || b instanceof BambooStalkBlock || b instanceof BannerBlock
                || b instanceof BaseCoralPlantTypeBlock || b instanceof BasePressurePlateBlock || b instanceof BushBlock || b instanceof CakeBlock
                || b instanceof DiodeBlock || b instanceof RedStoneWireBlock || b instanceof TorchBlock || b instanceof TurtleEggBlock) {
            return DOWN;
        }
        return ALL;
    }

    /** Whether a at side {@code dir} and its neighbour b hold on to each other. */
    public static boolean joined(BlockState a, Direction dir, BlockState b) {
        return !separates(a) && !separates(b) && holds(a).contains(dir) && holds(b).contains(dir.m_122424_());
    }
}
