package bons.spaceprogram.feed;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * 2.8.9 (the owner 2026-12-19, "remove the create dependency"): the one door to the injector's Create side. Called only when
 * Create is loaded and Clockwork is not ({@link BonsThrusterFeed#CREATE}); no other class names {@link
 * GoggleInjectorBlockEntity} (tools/optional_classes.py: ALLOWED), so without Create no Create class is ever loaded. Its own
 * signatures name vanilla types only, like {@link ClockworkFeed}.
 */
final class CreateFeed {
    private CreateFeed() {
    }

    static BlockEntityType<?> blockEntityType(Block block) {
        return BlockEntityType.Builder.m_155273_(GoggleInjectorBlockEntity::new, block).m_58966_(null);
    }
}
