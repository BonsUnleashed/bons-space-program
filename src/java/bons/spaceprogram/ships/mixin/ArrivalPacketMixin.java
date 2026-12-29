package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.ArrivalListener;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.4.0 (JOURNEY, journey4 2026-10-23): ArrivalHold lets a ship go only once every player aboard is really back in play.
 * A client moves its player, and sends where it is, only while the chunk under that player is loaded on the client
 * (LocalPlayer.tick); right after a jump it sits in the new world's loading screen for a moment, and a ship let go then
 * fell away from a standing crew member (journey4: up through the roof over the overworld, the ceiling cell without air
 * on the Moon). The hold now waits until the client has accepted the jump's teleport (awaitingPositionFromClient cleared:
 * {@link ArrivalListener}) and then sent a movement packet in a later tick; the packet that answers the teleport itself
 * comes with the acceptance and proves nothing. Packets dropped while a teleport is pending do not count. Handlers run on
 * the server thread: the netty thread's first pass leaves through ensureRunningOnSameThread's exception, never RETURN.
 * 2.6.4: the same packets end a player's arrival shield (ArrivalShield), for every arrival, ship or not.
 * 2.14.0 (T4): and tell the far view of the wonders (WonderSight) that this player's game takes what is sent.
 * 2.14.0 (T21): one such packet is not enough for any of the three, the game's first picture comes after it (InPlay).
 */
@Mixin(targets = "net.minecraft.server.network.ServerGamePacketListenerImpl", remap = false)
public abstract class ArrivalPacketMixin implements ArrivalListener {
    @Shadow(remap = false)
    public ServerPlayer f_9743_;

    @Shadow(remap = false)
    private Vec3 f_9766_;

    @Inject(method = "m_7185_(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V", at = @At("RETURN"), remap = false)
    private void bsp_ships$clientTicking(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (this.f_9766_ == null) {
            bons.spaceprogram.ships.space.ArrivalHold.clientMoved(this.f_9743_);
            bons.spaceprogram.lifesupport.ArrivalShield.clientMoved(this.f_9743_);
            bons.spaceprogram.wonders.Wonders.clientMoved(this.f_9743_);
        }
    }

    @Override
    public boolean bsp_ships$awaitingTeleport() {
        return this.f_9766_ != null;
    }
}
