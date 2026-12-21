package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import java.util.HashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmic Horizons' rocket "coordinate warp" reads the X/Y/Z text boxes from the menu's static guistate map, which only
 * the client's screen fills. On a dedicated server the map is empty, every box reads as "", and the warp teleports the
 * rocket to 0,0,0, which in the solar system is inside Mercury's cube. With no typed coordinates the warp now does
 * nothing and tells the player to use the planet list instead (warping to visited planets works on servers).
 */
@Mixin(targets = "net.lointain.cosmos.procedures.TravelCoordProcedure", remap = false)
public abstract class CosmicTravelCoordMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;Ljava/util/HashMap;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void bsp_compat$guard(LevelAccessor world, Entity entity, HashMap<?, ?> guistate, CallbackInfo ci) {
        if (!CompatConfig.guardCoordinateWarp() || guistate == null) {
            return;
        }
        if (!guistate.containsKey("text:XPOS") || !guistate.containsKey("text:YPOS") || !guistate.containsKey("text:ZPOS")) {
            if (entity instanceof ServerPlayer player) {
                player.m_5661_(Component.m_237113_("Coordinate warp needs the typed coordinates, which do not reach a server: "
                        + "use the planet list instead."), false);
            }
            ci.cancel();
        }
    }
}
