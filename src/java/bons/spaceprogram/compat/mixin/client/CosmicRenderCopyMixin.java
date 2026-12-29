package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Cosmic Horizons' sky and planet renderer deep-copies its dimension's planet list, then every planet entry and its
 * light/skybox/atmosphere tags, out of the synced world data each frame (27 copy calls), and only ever reads the copies:
 * RenderMINTProcedure has no NBT write, and the one tag it hands on (global_position_map) already goes uncopied. Reading
 * the originals draws the same frame. JFR at the Sun view 2026-10-11: the copies were 11 % of the render thread.
 */
@Mixin(targets = "net.lointain.cosmos.procedures.RenderMINTProcedure", remap = false)
public abstract class CosmicRenderCopyMixin {
    private static final String EXECUTE =
            "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;DD)V";

    @Redirect(method = EXECUTE, remap = false,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/ListTag;m_6426_()Lnet/minecraft/nbt/ListTag;", remap = false))
    private static ListTag bsp_compat$list(ListTag tag) {
        return CompatConfig.skipRenderCopies() ? tag : tag.m_6426_();
    }

    @Redirect(method = EXECUTE, remap = false,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/CompoundTag;m_6426_()Lnet/minecraft/nbt/CompoundTag;", remap = false))
    private static CompoundTag bsp_compat$compound(CompoundTag tag) {
        // 2.8.10 (B3): without a shader pack the star box is handed out dimmed to the brightness of the planet's sky
        CompoundTag stars = bons.spaceprogram.compat.client.PlanetSky.stars(tag);
        if (stars != null) {
            return stars;
        }
        return CompatConfig.skipRenderCopies() ? tag : tag.m_6426_();
    }
}
