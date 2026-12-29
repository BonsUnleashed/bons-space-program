package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.DhFarView;
import com.seibel.distanthorizons.core.multiplayer.server.ServerPlayerStateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2.13.0: tells {@link DhFarView} which server levels Distant Horizons keeps far terrain for. */
@Mixin(targets = "com.seibel.distanthorizons.core.level.AbstractDhServerLevel", remap = false)
public abstract class DhFarViewMixin {
    @Shadow(remap = false)
    @Final
    protected ServerPlayerStateManager serverPlayerStateManager;

    @Inject(method = "<init>(Lcom/seibel/distanthorizons/core/file/structure/ISaveStructure;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IServerLevelWrapper;Lcom/seibel/distanthorizons/core/multiplayer/server/ServerPlayerStateManager;Z)V",
            at = @At("RETURN"), remap = false)
    private void bsp_compat$opened(CallbackInfo ci) {
        DhFarView.opened(this, this.serverPlayerStateManager);
    }

    @Inject(method = "close()V", at = @At("HEAD"), remap = false)
    private void bsp_compat$closed(CallbackInfo ci) {
        DhFarView.closed(this);
    }
}
