package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.sound.SpaceMusic;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.Music;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 2.12.0 (the owner 2026-12-22): Minecraft.getSituationalMusic answers with {@link SpaceMusic}'s piece in space and on the
 * worlds without air. Forge 47 has no music event; every other world, and every screen with music of its own, is left alone.
 */
@Mixin(value = Minecraft.class, remap = false)
public abstract class SpaceMusicMixin {
    @Inject(method = "m_91107_", at = @At("RETURN"), cancellable = true, remap = false)
    private void bsp_compat$spaceMusic(CallbackInfoReturnable<Music> cir) {
        Music ours = SpaceMusic.choose((Minecraft) (Object) this);
        if (ours != null) {
            cir.setReturnValue(ours);
        }
    }
}