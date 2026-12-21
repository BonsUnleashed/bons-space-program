package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.compat.KnownDimensions;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Space travel in this pack uses Cosmic Horizons only; Ad Astra stays for its machines and items. Ad Astra's 11
 * dimensions (5 planets, 6 orbits) are plain data-pack dimension stems in its jar, and every world load ends in
 * WorldDimensions.bake (m_245300_), which merges the data-pack stems with the ones saved in level.dat. Dropping the
 * stems of the configured namespaces from the key stream there removes those dimensions from new and existing worlds
 * alike (no level is created, and the next save writes level.dat without them); every other dimension is untouched.
 * Removing this mod brings the empty dimensions back from Ad Astra's data. Paired with AdAstraPlanetsMixin, which
 * removes the matching planet records so Ad Astra's rocket menu never looks up a missing level (that crashes); the
 * baked list is recorded for it too (the bake runs before the data reload that loads the planet records).
 */
@Mixin(WorldDimensions.class)
public abstract class WorldDimensionsMixin {
    private static final Logger BONS_LOG = LogManager.getLogger("Bons Space Program");

    @ModifyArg(method = "m_245300_", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;m_247421_(Ljava/util/stream/Stream;)Ljava/util/stream/Stream;"))
    private Stream<ResourceKey<LevelStem>> bsp_compat$drop(Stream<ResourceKey<LevelStem>> keys) {
        Set<String> drop = CompatConfig.removedDimensionNamespaces();
        if (drop.isEmpty()) {
            return keys;
        }
        return keys.filter(key -> {
            boolean removed = drop.contains(key.m_135782_().m_135827_());
            if (removed) {
                BONS_LOG.info("Bons Space Program [compat]: dimension {} not loaded (removed_dimension_namespaces)", key.m_135782_());
            }
            return !removed;
        });
    }

    @Inject(method = "m_245300_", remap = false, at = @At("RETURN"))
    private void bsp_compat$known(Registry<LevelStem> stems, CallbackInfoReturnable<WorldDimensions.Complete> cir) {
        KnownDimensions.set(cir.getReturnValue().f_244049_().m_6566_());
    }
}
