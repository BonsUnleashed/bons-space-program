package bons.spaceprogram.logistics.mixin;

import bons.spaceprogram.logistics.stations.Stations;
import earth.terrarium.adastra.common.network.messages.ServerboundConstructSpaceStationPacket;
import java.util.function.Consumer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ad Astra's construct-station packet handler returns the work as a Consumer<Player>. For a planet whose orbit is a
 * Cosmic Horizons star system, return this jar's handler instead (Stations.construct), or, with [stations] enabled =
 * false, one that only tells the player stations are off (LOGISTICS-08: Ad Astra's own handler would build at y 100 over
 * the launch X/Z there); every other request (none in this pack once Earth orbits Sol) stays with Ad Astra.
 */
@Mixin(targets = "earth.terrarium.adastra.common.network.messages.ServerboundConstructSpaceStationPacket$Type", remap = false)
public abstract class StationConstructMixin {
    @Inject(method = "handle(Learth/terrarium/adastra/common/network/messages/ServerboundConstructSpaceStationPacket;)Ljava/util/function/Consumer;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_logistics$construct(ServerboundConstructSpaceStationPacket packet, CallbackInfoReturnable<Consumer<Player>> cir) {
        if (Stations.handles(packet.dimension())) {
            cir.setReturnValue(player -> Stations.construct(packet.dimension(), player));
        } else if (Stations.switchedOff(packet.dimension())) {
            cir.setReturnValue(Stations::refuseSwitchedOff);
        }
    }
}
