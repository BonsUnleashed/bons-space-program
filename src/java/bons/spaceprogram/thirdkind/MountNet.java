package bons.spaceprogram.thirdkind;

import bons.spaceprogram.SpaceNetwork;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

/** 2.6.10: the rider's control byte (up / down / attack / dismount) on the mod's channel, client -> server; accepted only
 *  from the owner riding that mount (as Ice and Fire's MessageDragonControl did). Registered last, after the boots key
 *  and the two compat messages. */
public final class MountNet {
    private MountNet() {
    }

    public static void register() {
        SpaceNetwork.CHANNEL.messageBuilder(Control.class, SpaceNetwork.nextId(), NetworkDirection.PLAY_TO_SERVER)
                .encoder(Control::encode).decoder(Control::decode).consumerMainThread(Control::handle).add();
    }

    static void send(XenoMount mount, byte state) {
        SpaceNetwork.CHANNEL.sendToServer(new Control(mount.m_19879_(), state));
    }

    public record Control(int entity, byte state) {
        static void encode(Control msg, FriendlyByteBuf buf) {
            buf.m_130130_(msg.entity);
            buf.writeByte(msg.state);
        }

        static Control decode(FriendlyByteBuf buf) {
            return new Control(buf.m_130242_(), buf.readByte());
        }

        static void handle(Control msg, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            Entity e = player.m_9236_().m_6815_(msg.entity);
            if (e instanceof XenoMount mount && player.m_20202_() == mount && mount.m_21830_(player)) mount.setControlState(msg.state);
        }
    }
}
