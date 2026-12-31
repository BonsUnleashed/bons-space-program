package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;

/**
 * A big thruster's part (2.6.1, C8): hands every capability and wrench use to the core. It finds the core among its
 * neighbours (a core is always within one block of each of its parts): the big thruster of its kind whose blocks include
 * this place. Nothing is saved, so the link holds wherever the engine goes: into a Valkyrien Skies shipyard, or turned
 * and mirrored by a schematic or a structure (the core's facing and corner turn with it). Never ticks.
 */
public class ThrusterPartBlockEntity extends BlockEntity implements Wrenchable {
    /** Where the core was found last (checked again on every use). */
    private BlockPos found;

    public ThrusterPartBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.THRUSTER_PART_BE.get(), pos, state);
    }

    /** The core's block entity: a loaded big thruster within one block whose blocks include this place; else null. */
    public ThrusterBlockEntity core() {
        Level level = f_58857_;
        if (level == null) {
            return null;
        }
        if (found != null) {
            ThrusterBlockEntity c = coreAt(level, found);
            if (c != null) {
                return c;
            }
            found = null;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    p.m_122178_(f_58858_.m_123341_() + dx, f_58858_.m_123342_() + dy, f_58858_.m_123343_() + dz);
                    ThrusterBlockEntity c = coreAt(level, p);
                    if (c != null) {
                        found = p.m_7949_();
                        return c;
                    }
                }
            }
        }
        return null;
    }

    private ThrusterBlockEntity coreAt(Level level, BlockPos p) {
        if (!level.m_46805_(p)) {
            return null;
        }
        BlockState s = level.m_8055_(p);
        if (!(s.m_60734_() instanceof BigThrusterBlock big) || big.part() != m_58900_().m_60734_()
                || !ThrusterShape.contains(p, s, f_58858_)) {
            return null;
        }
        return level.m_7702_(p) instanceof ThrusterBlockEntity t && !t.m_58901_() ? t : null;
    }

    /** Whether every place its core could be is loaded (a core in an unloaded chunk is unknown, not missing). */
    public boolean surroundingsLoaded() {
        return f_58857_ != null && f_58857_.m_46832_(f_58858_.m_7918_(-1, -1, -1), f_58858_.m_7918_(1, 1, 1));
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        ThrusterBlockEntity c = core();
        if (c != null) {
            // 2.15.0: what a tube or a pipe finds depends on the port it is at
            LazyOptional<T> o = !c.kind().nuclear()
                    ? cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER ? c.propellantAt(f_58858_, side).cast()
                            : c.getCapability(cap, side)
                    : cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER ? c.fluidsAt(f_58858_, side).cast()
                    : SteamPort.isGas(cap) ? c.gasAt(f_58858_, side).cast() : c.getCapability(cap, side);
            if (o.isPresent()) {
                return o;
            }
        }
        return super.getCapability(cap, side);
    }

    @Override
    public InteractionResult onUseWrench(UseOnContext context) {
        ThrusterBlockEntity c = core();
        return c == null ? InteractionResult.PASS : c.onUseWrench(context);
    }

    @Override
    public void onFocusWithWrench(ItemStack wrench, Level level, Player player) {
        ThrusterBlockEntity c = core();
        if (c != null) {
            c.onFocusWithWrench(wrench, level, player);
        }
    }
}
