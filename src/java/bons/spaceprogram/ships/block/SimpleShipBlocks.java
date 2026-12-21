package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ship.ShipTierRecord;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * The plain blocks: vent (lets thruster flames through) and the rocket tier blocks. Starlance's docker, an empty
 * placeholder kept in 2.0.0 only so its id existed, is gone in 2.1.0.
 */
public final class SimpleShipBlocks {
    private SimpleShipBlocks() {
    }

    /** Lets a thruster's flame pass (on ships too: Starlance's vent test used the wrong coordinates there). */
    public static class VentBlock extends Block {
        public VentBlock(Properties properties) {
            super(properties);
        }

        @Override
        public void m_5871_(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
            super.m_5871_(stack, level, tooltip, flag);
            tooltip.add(Component.m_237115_("bons_space_program.tooltip.vent_block").m_130944_(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        }
    }

    /**
     * Rocket tier blocks 1-5: a ship's tier is the highest tier block on it (at least 1), kept with the ship. Nothing in
     * this pack reads it any more (only Starlance's Ad Astra planet menu did, and that was switched off here).
     */
    public static class TierBlock extends Block {
        public final int tier;

        public TierBlock(int tier, Properties properties) {
            super(properties);
            this.tier = tier;
        }

        @Override
        public void m_6807_(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
            super.m_6807_(state, level, pos, old, moving);
            if (level instanceof ServerLevel server && !old.m_60713_(this)) {
                LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(server, pos);
                if (ship != null) {
                    ShipTierRecord.get(ship).put(pos, tier);
                }
            }
        }

        @Override
        public void m_6810_(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
            if (level instanceof ServerLevel server && !now.m_60713_(this)) {
                LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(server, pos);
                if (ship != null) {
                    ShipTierRecord.get(ship).remove(pos);
                }
            }
            super.m_6810_(state, level, pos, now, moving);
        }
    }
}
