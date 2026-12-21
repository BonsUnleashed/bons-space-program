package bons.spaceprogram.ships.block;

import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * The core block of a big thruster (2.6.1, C8): an ordinary thruster block entity runs the whole engine, the model of
 * the whole engine is drawn by this block, and {@link ThrusterPartBlock}s fill the other places of its 3 x 3 x 3 (see
 * {@link ThrusterShape}). Placing it needs every one of those places free. (2.6.2: the 2 x 2 x 2 large thruster and its
 * corner handling left with the electric thrusters.)
 *
 * <p>Taking it apart happens only on purpose (a player breaking any block of it, an explosion): never from neighbour or
 * shape updates, because Valkyrien Skies assembles a ship by removing every original block with plain setBlock calls
 * after copying them, and a thruster that fell apart on those would lose its parts on the ship. A part removed some other
 * way leaves the engine incomplete (it stops pushing and Jade says so) instead.
 */
public class BigThrusterBlock extends ThrusterBlock {
    private final Supplier<Block> part;

    public BigThrusterBlock(ThrusterKind kind, Properties properties, Supplier<Block> part) {
        super(kind, properties);
        this.part = part;
    }

    public Block part() {
        return part.get();
    }

    @Override
    public BlockState m_5573_(BlockPlaceContext ctx) {
        BlockState state = super.m_5573_(ctx);
        if (state == null) {
            return null;
        }
        Level level = ctx.m_43725_();
        BlockPos core = ctx.m_8083_();
        if (fits(level, core, state)) {
            return state;
        }
        blocked(ctx.m_43723_(), level, kind().size());
        return null;
    }

    /** Whether every other place of the engine is loaded, inside the world, replaceable and free of entities. */
    private boolean fits(Level level, BlockPos core, BlockState state) {
        BlockState partState = part().m_49966_();
        for (BlockPos off : ThrusterShape.parts(state)) {
            BlockPos p = core.m_121955_(off);
            if (!level.m_46805_(p) || level.m_151570_(p) || !level.m_8055_(p).m_247087_()
                    || !level.m_45752_(partState, p, CollisionContext.m_82749_())) {
                return false;
            }
        }
        return !entityInTheWay(level, core);
    }

    /**
     * 2.6.8 (space sweep 5 review S5): on a Valkyrien Skies ship the engine's places are shipyard positions and the people
     * on deck stand in the world, so isUnobstructed above never saw them, and the parts went in around a crewmate or the
     * placer. Valkyrien Skies' getEntities looks a shipyard box up in the world: any entity that blocks building inside the
     * engine's box blocks it.
     */
    private boolean entityInTheWay(Level level, BlockPos core) {
        if (!org.valkyrienskies.mod.common.VSGameUtilsKt.isBlockInShipyard(level, core)) {
            return false;
        }
        AABB box = new AABB(core).m_82400_((kind().size() - 1) / 2.0);
        return !level.m_6249_(null, box, e -> e.f_19850_ && !e.m_5833_()).isEmpty();
    }

    /**
     * 2.6.8 (space sweep 5 review S6): a core with none of its parts and every place free = one placed without
     * setPlacedBy: a Create schematicannon prints the core (parts have no item, so it skips them) and the engine stayed
     * "Broken". The core's shape check then builds the parts, once.
     */
    public boolean lone(Level level, BlockPos core, BlockState state) {
        Block partBlock = part();
        for (BlockPos off : ThrusterShape.parts(state)) {
            BlockPos p = core.m_121955_(off);
            if (!level.m_46805_(p) || level.m_8055_(p).m_60713_(partBlock)) {
                return false;
            }
        }
        return fits(level, core, state);
    }

    /** Tell a placing player that the engine needs a clear n x n x n space (once, from the server). */
    public static void blocked(Player player, Level level, int n) {
        if (player != null && !level.f_46443_) {
            player.m_5661_(Component.m_237110_("bons_space_program.message.big_thruster_blocked", new Object[] {n, n, n})
                    .m_130940_(ChatFormatting.RED), true);
        }
    }

    @Override
    public void m_6402_(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.m_6402_(level, pos, state, placer, stack);
        if (!level.f_46443_) {
            placeParts(level, pos, state);
        }
    }

    /**
     * Fill the other places of the engine with parts. 2.6.12 (space sweep 6 B5): only when every place is free (fits). A
     * player's placement checked that in getStateForPlacement, but Create's schematicannon calls setPlacedBy without it,
     * and the parts then replaced whatever stood in the 3 x 3 x 3, up to 26 blocks, without drops. A core that does not
     * fit stays alone (incomplete: it does not push, Jade says so); once its places are clear, its shape check builds the
     * parts (lone).
     */
    public boolean placeParts(Level level, BlockPos core, BlockState state) {
        if (!fits(level, core, state)) {
            return false;
        }
        BlockState partState = part().m_49966_();
        for (BlockPos off : ThrusterShape.parts(state)) {
            level.m_7731_(core.m_121955_(off), partState, 3);
        }
        return true;
    }

    /**
     * Remove this engine's parts without drops (the core holds the item), with break particles; {@code keep} is left
     * alone (the part a player is breaking, which goes the normal way).
     */
    public void removeParts(Level level, BlockPos core, BlockState state, BlockPos keep) {
        Block partBlock = part();
        for (BlockPos off : ThrusterShape.parts(state)) {
            BlockPos p = core.m_121955_(off);
            if (p.equals(keep) || !level.m_46805_(p)) {
                continue;
            }
            BlockState s = level.m_8055_(p);
            if (s.m_60713_(partBlock)) {
                level.m_7731_(p, Blocks.f_50016_.m_49966_(), 35);
                level.m_46796_(2001, p, Block.m_49956_(s));
            }
        }
    }

    @Override
    public void m_5707_(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.f_46443_) {
            removeParts(level, pos, state, null);
        }
        super.m_5707_(level, pos, state, player);
    }

    @Override
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        super.onBlockExploded(state, level, pos, explosion);
        if (!level.f_46443_) {
            removeParts(level, pos, state, null);
        }
    }

    /** The engine's facing (the way it pushes). */
    public static Direction facing(BlockState state) {
        return state.m_61143_(f_52588_);
    }
}
