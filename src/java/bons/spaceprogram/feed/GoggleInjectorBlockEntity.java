package bons.spaceprogram.feed;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 2.8.9 (the owner 2026-12-19, "remove the create dependency"): the injector's block entity WITH Create and WITHOUT Clockwork:
 * the plain {@link FuelInjectorBlockEntity} plus Create's goggle lines (fuel, store, output), as 2.8.4's Create-based block
 * entity showed them. Only {@link CreateFeed} names this class, and only when Create is loaded (tools/optional_classes.py).
 */
public class GoggleInjectorBlockEntity extends FuelInjectorBlockEntity implements IHaveGoggleInformation {
    public GoggleInjectorBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        core.goggleLines(tooltip);
        return true;
    }
}
