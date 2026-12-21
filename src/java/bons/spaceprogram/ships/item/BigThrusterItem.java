package bons.spaceprogram.ships.item;

import bons.spaceprogram.ships.block.BigThrusterBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/**
 * The item of a big thruster (2.6.1, C8). A 3 x 3 x 3 engine's core is its middle, so the item places it one block back
 * toward the player: its push face then sits against the face that was clicked (see ThrusterShape). The facing rule is
 * the thruster's own: it pushes the way the player looks, sneaking flips it. (2.6.2: every big thruster is 3 x 3 x 3
 * since the 2 x 2 x 2 large thruster left.)
 *
 * <p>The move happens in place() itself, not in updatePlacementContext: Valkyrien Skies 2.4.11 wraps the
 * getPlacementState call inside BlockItem.place and hands it place()'s own context (MixinBlockItem, block_placement),
 * so a context changed in updatePlacementContext was checked at the old spot (where the engine overlaps the hull) and
 * every 3 x 3 x 3 was refused (C8 rig, 2026-10-27).
 *
 * <p>2.6.7 (space sweep 5 review): the core steps out from the clicked face, not along the player's look. The face is in
 * the ship's own frame on a ship and the look is not, so on a ship turned from its assembly heading the core landed in the
 * hull or beside it (S2); and a sneaking player (thrust flipped) no longer puts the core into the clicked block (S4). A
 * placer without a player (Quark's dispensers place blocks, Botania's Rannuncarpus) is refused: the moved context is a
 * plain one, and its look reads the missing player (Direction.orderedByNearest(null): the dispenser's block tick threw
 * and the server stopped, S1).
 */
public class BigThrusterItem extends BlockItem {
    private final int size;

    public BigThrusterItem(Block block, int size, Properties properties) {
        super(block, properties);
        this.size = size;
    }

    @Override
    public InteractionResult m_40576_(BlockPlaceContext ctx) {
        if (ctx.m_43723_() == null) {
            return InteractionResult.FAIL;
        }
        BlockPos core = ctx.m_8083_().m_121945_(ctx.m_43719_());
        if (!ctx.m_43725_().m_8055_(core).m_247087_()) {
            // a context at an occupied spot would move the placement on by itself; refuse instead
            BigThrusterBlock.blocked(ctx.m_43723_(), ctx.m_43725_(), size);
            return InteractionResult.FAIL;
        }
        return super.m_40576_(BlockPlaceContext.m_43644_(ctx, core, ctx.m_43719_()));
    }
}
