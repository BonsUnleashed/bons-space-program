package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.ShipPackets;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.valkyrienskies.mod.common.networking.VSGamePackets;

/**
 * 2.14.0 (bug sweep T19): what Valkyrien Skies does with its packets it does on the game's own thread, not on the network's
 * ({@link ShipPackets}). Taken where it signs its answers up, so a packet more or less in another version changes nothing.
 */
@Mixin(value = VSGamePackets.class, remap = false)
public abstract class VsPacketThreadMixin {
    @ModifyArg(method = "registerHandlers", index = 1, require = 0, remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/valkyrienskies/core/impl/networking/simple/SimplePacketNetworking;registerServerHandler1(Lkotlin/reflect/KClass;Lkotlin/jvm/functions/Function2;)Lorg/valkyrienskies/core/api/event/RegisteredListener;"))
    private Function2<?, ?, ?> bsp_ships$serverThread(Function2<?, ?, ?> handler) {
        return ShipPackets.onServer(handler);
    }

    @ModifyArg(method = "registerHandlers", index = 1, require = 0, remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/valkyrienskies/core/impl/networking/simple/SimplePacketNetworking;registerClientHandler1(Lkotlin/reflect/KClass;Lkotlin/jvm/functions/Function1;)Lorg/valkyrienskies/core/api/event/RegisteredListener;"))
    private Function1<?, ?> bsp_ships$clientThread(Function1<?, ?> handler) {
        return ShipPackets.onClient(handler);
    }
}
