package bons.spaceprogram.species7;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * The lane's own channel (bons_space_program:species7, protocol 1): one server-to-client message, the far-life roster
 * (A11 f). The handler only stores the roster in a common field; the client renderer reads it.
 */
public final class Species7Network {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(Species7.ID, "species7"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private Species7Network() {
    }

    static void register() {
        CHANNEL.messageBuilder(Roster.class, 0, NetworkDirection.PLAY_TO_CLIENT).encoder(Roster::encode).decoder(Roster::decode)
                .consumerMainThread(Roster::handle).add();
    }

    /** Sends only to a real client that has the channel (fake players and channel-less connections are skipped). */
    static void send(ServerPlayer player, Object message) {
        if (player instanceof FakePlayer || player.f_8906_ == null || player.f_8906_.f_9742_ == null) {
            return;
        }
        boolean present;
        try {
            present = CHANNEL.isRemotePresent(player.f_8906_.f_9742_);
        } catch (RuntimeException noChannel) {
            return;
        }
        if (present) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
        }
    }

    /** One far herd: where (world blocks), which species (entity id), how many, how it moves (0 ground, 1 air). */
    public record Herd(int cellX, int cellZ, double x, double y, double z, String species, int count, int kind) {
    }

    /** The herds of one dimension within reach of this player; an empty list clears the client's roster. */
    public record Roster(String dimension, List<Herd> herds) {
        static void encode(Roster r, FriendlyByteBuf buf) {
            buf.m_130070_(r.dimension);                       // writeUtf
            buf.m_130130_(r.herds.size());                    // writeVarInt
            for (Herd h : r.herds) {
                buf.m_130130_(h.cellX);
                buf.m_130130_(h.cellZ);
                buf.writeDouble(h.x);
                buf.writeDouble(h.y);
                buf.writeDouble(h.z);
                buf.m_130070_(h.species);
                buf.writeByte(h.count);
                buf.writeByte(h.kind);
            }
        }

        static Roster decode(FriendlyByteBuf buf) {
            String dim = buf.m_130136_(256);                  // readUtf(max)
            int n = Math.min(buf.m_130242_(), 256);           // readVarInt
            List<Herd> herds = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                herds.add(new Herd(buf.m_130242_(), buf.m_130242_(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.m_130136_(128), buf.readByte(), buf.readByte()));
            }
            return new Roster(dim, herds);
        }

        static void handle(Roster r, Supplier<NetworkEvent.Context> ctx) {
            HorizonRoster.received(r);
        }
    }
}
