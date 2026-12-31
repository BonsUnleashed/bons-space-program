package bons.spaceprogram.ships.block;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;

/**
 * Where the blocks of a big thruster sit (2.6.1, C8). The core block draws the whole model in model space, where +Y is
 * the way the thruster pushes; its blockstate turns that model with the same x/y rotations as every thruster (up as
 * drawn; north x=90; east x=90 y=90; south x=90 y=180; west x=90 y=270; down x=180), so the other blocks are the
 * model-space offsets turned the same way. The blocks reach from the push face toward the exhaust, so a thruster placed
 * against a hull grows away from it.
 *
 * <p>Size 3: the core is the centre (offsets -1..1, model -16..32 on every axis); the engine looks the same from all four
 * sides, so turning or mirroring it only turns its facing. (2.6.2: size 2, the large thruster that grew toward a corner,
 * left with the electric thrusters.)
 */
public final class ThrusterShape {
    /** A face of the thruster's outside: the block (offset from the core) and the side it looks out of. */
    public record Face(BlockPos offset, Direction side) {
    }

    /**
     * 2.15.0: what a marked face of the heavy nuclear thruster is for. They are all on the face that sits on the hull (the push
     * face) and nowhere else ("only keep them on the back", the owner 2026-12-27), so an engine in the middle of a cluster can be
     * reached, too: live steam comes in at the middle (white), spent steam leaves at the corners (blue), liquid oxygen comes in at
     * the middles of the edges (green). The same from all four sides, as the engine is; tools/thruster_art.py draws them there.
     * Tubes at the middle and at a corner do not touch, so they do not grow together.
     *
     * <p>2.17.0: the heavy rocket engine has five, on the same face: fuel at the middle (orange), liquid oxygen at the corners
     * (green); pipes for the two never touch.
     */
    public enum Port { STEAM, RETURN, OXYGEN, FUEL }

    private static final List<java.util.Map<Face, Port>> PORTS_3 = new ArrayList<>();
    private static final List<java.util.Map<Face, Port>> PORTS_ROCKET = new ArrayList<>();
    private static final List<List<BlockPos>> PARTS_3 = new ArrayList<>();
    private static final List<List<Face>> OUTLETS_3 = new ArrayList<>();

    static {
        for (Direction f : Direction.values()) {
            PARTS_3.add(List.copyOf(build(f)));
            java.util.Map<Face, Port> ports = ports(f);
            PORTS_3.add(java.util.Map.copyOf(ports));
            java.util.Map<Face, Port> rocket = new java.util.LinkedHashMap<>();
            ports.forEach((face, port) -> {
                if (port != Port.OXYGEN) {
                    rocket.put(face, port == Port.STEAM ? Port.FUEL : Port.OXYGEN);
                }
            });
            PORTS_ROCKET.add(java.util.Map.copyOf(rocket));
            OUTLETS_3.add(ports.entrySet().stream().filter(e -> e.getValue() == Port.RETURN).map(java.util.Map.Entry::getKey).toList());
        }
    }

    private ThrusterShape() {
    }

    /** Where model +X, +Y (the push) and +Z point in the world for a thruster facing {@code facing}. */
    static Direction[] axes(Direction facing) {
        return switch (facing) {
            case UP -> new Direction[] {Direction.EAST, Direction.UP, Direction.SOUTH};
            case DOWN -> new Direction[] {Direction.EAST, Direction.DOWN, Direction.NORTH};
            case NORTH -> new Direction[] {Direction.EAST, Direction.NORTH, Direction.UP};
            case SOUTH -> new Direction[] {Direction.WEST, Direction.SOUTH, Direction.UP};
            case EAST -> new Direction[] {Direction.SOUTH, Direction.EAST, Direction.UP};
            case WEST -> new Direction[] {Direction.NORTH, Direction.WEST, Direction.UP};
        };
    }

    /** World offset of the model offset (x, y, z). */
    static BlockPos turn(Direction facing, int x, int y, int z) {
        Direction[] a = axes(facing);
        return BlockPos.f_121853_.m_5484_(a[0], x).m_5484_(a[1], y).m_5484_(a[2], z);
    }

    private static List<BlockPos> build(Direction facing) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (x != 0 || y != 0 || z != 0) {
                        out.add(turn(facing, x, y, z));
                    }
                }
            }
        }
        return out;
    }

    private static java.util.Map<Face, Port> ports(Direction facing) {
        java.util.Map<Face, Port> out = new java.util.LinkedHashMap<>();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                out.put(new Face(turn(facing, x, 1, z), facing), x == 0 && z == 0 ? Port.STEAM : x != 0 && z != 0 ? Port.RETURN : Port.OXYGEN);
            }
        }
        return out;
    }

    /** What the face {@code side} of the thruster's block at {@code offset} from the core is marked for; null: nothing. */
    public static Port port(BlockState core, BlockPos offset, Direction side) {
        if (side == null || !(core.m_60734_() instanceof ThrusterBlock t) || t.kind().size() != 3) {
            return null;
        }
        return (t.kind().nuclear() ? PORTS_3 : PORTS_ROCKET).get(facing(core).ordinal()).get(new Face(offset, side));
    }

    private static int size(BlockState state) {
        return state.m_60734_() instanceof ThrusterBlock t ? t.kind().size() : 1;
    }

    private static Direction facing(BlockState state) {
        return state.m_61143_(DirectionalBlock.f_52588_);
    }

    /** Offsets from the core of every OTHER block of the thruster whose core block is {@code core} (none for size 1). */
    public static List<BlockPos> parts(BlockState core) {
        return size(core) == 3 ? PARTS_3.get(facing(core).ordinal()) : List.of();
    }

    /** The faces a nuclear thruster's water and spent steam leave through: its return ports. */
    public static List<Face> outlets(BlockState core) {
        return size(core) == 3 ? OUTLETS_3.get(facing(core).ordinal()) : List.of();
    }

    /** Whether {@code pos} is one of the blocks of the thruster whose core block {@code state} sits at {@code core}. */
    public static boolean contains(BlockPos core, BlockState state, BlockPos pos) {
        return pos.equals(core) || parts(state).contains(pos.m_121996_(core));
    }

    /** World coordinates (block units) of the middle of the whole thruster: the core's centre (sizes 1 and 3). */
    public static Vector3d centre(BlockPos core, BlockState state) {
        return new Vector3d(core.m_123341_() + 0.5, core.m_123342_() + 0.5, core.m_123343_() + 0.5);
    }
}
