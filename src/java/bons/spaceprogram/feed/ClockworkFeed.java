package bons.spaceprogram.feed;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * 2.8.4 (the owner 2026-12-19, "remove both dependencies"): the one door to the injector's Clockwork side. Called only when
 * vs_clockwork is loaded ({@link BonsThrusterFeed#CLOCKWORK}); no other class names {@link ClockworkInjectorBlock} or
 * {@link ClockworkInjectorBlockEntity} (tools/optional_classes.py: ALLOWED), so without Clockwork neither class, nor any
 * Clockwork or Kelvin class, is ever loaded. 2.8.9: its signatures name vanilla types only (2.8.4 named Create's
 * SmartBlockEntity), so the door itself needs neither Clockwork nor Create.
 */
final class ClockworkFeed {
    private ClockworkFeed() {
    }

    static FuelInjectorBlock block(BlockBehaviour.Properties properties) {
        return new ClockworkInjectorBlock(properties);
    }

    static BlockEntityType<?> blockEntityType(Block block) {
        return BlockEntityType.Builder.m_155273_(ClockworkInjectorBlockEntity::new, block).m_58966_(null);
    }
}
