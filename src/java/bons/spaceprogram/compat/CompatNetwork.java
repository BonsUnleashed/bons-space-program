package bons.spaceprogram.compat;

import bons.spaceprogram.SpaceNetwork;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * The two things the client cannot learn from vanilla packets, on the mod's channel. Planet storms that rain reach the
 * client through vanilla's own per-dimension weather packets (ServerLevel already sends them only to that dimension); a
 * Mars dust storm has no precipitation, so its strength comes here (Dust). Bubble tells a player's client that it stands
 * in a gravity bubble (T3/T4), because the client simulates its own movement and runs Cosmic Horizons' gravity for it.
 * 2.6.18: Flash carries a sheet-lightning flash (MA7); Sky a world's sky state (storm fronts, squalls, meteor showers) and
 * SkyEvent a meteor impact or a quake (A17 / A18, lane air_big). The handlers only store values in common fields (no client
 * class is referenced here).
 */
public final class CompatNetwork {
    public static final SimpleChannel CHANNEL = SpaceNetwork.CHANNEL;

    private CompatNetwork() {
    }

    public static void register() {
        CHANNEL.messageBuilder(Dust.class, SpaceNetwork.nextId(), NetworkDirection.PLAY_TO_CLIENT).encoder(Dust::encode).decoder(Dust::decode)
                .consumerMainThread(Dust::handle).add();
        CHANNEL.messageBuilder(Bubble.class, SpaceNetwork.nextId(), NetworkDirection.PLAY_TO_CLIENT).encoder(Bubble::encode).decoder(Bubble::decode)
                .consumerMainThread(Bubble::handle).add();
        // 2.6.18 (space sweep 7 MA7): a sheet-lightning flash for one player's client
        CHANNEL.messageBuilder(Flash.class, SpaceNetwork.nextId(), NetworkDirection.PLAY_TO_CLIENT).encoder(Flash::encode).decoder(Flash::decode)
                .consumerMainThread(Flash::handle).add();
        // 2.6.18 (space sweep 7 A17 / A18, lane air_big): a world's sky state (fronts, squalls, showers) and its events
        CHANNEL.messageBuilder(Sky.class, SpaceNetwork.nextId(), NetworkDirection.PLAY_TO_CLIENT).encoder(Sky::encode).decoder(Sky::decode)
                .consumerMainThread(Sky::handle).add();
        CHANNEL.messageBuilder(SkyEvent.class, SpaceNetwork.nextId(), NetworkDirection.PLAY_TO_CLIENT).encoder(SkyEvent::encode)
                .decoder(SkyEvent::decode).consumerMainThread(SkyEvent::handle).add();
    }

    /**
     * Sends only to a real client that has this channel (a vanilla or mod-less client would ignore or reject it). Fake
     * players (machines, rig fixtures: they too fire dimension-change events) have a connection without a channel, on
     * which Forge's isRemotePresent throws (ship rig S4, 2026-10-13): never sent to.
     */
    public static void send(ServerPlayer player, Object message) {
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

    public static void sendToLevel(ServerLevel level, Object message) {
        for (ServerPlayer player : level.m_6907_()) {
            send(player, message);
        }
    }

    /** Dust storm strength 0..1 of a dimension (only the receiving player's current dimension matters to it). */
    public record Dust(ResourceLocation dimension, float level) {
        void encode(FriendlyByteBuf buf) {
            buf.m_130085_(dimension);
            buf.writeFloat(level);
        }

        static Dust decode(FriendlyByteBuf buf) {
            return new Dust(buf.m_130281_(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            PlanetWeather.ClientSide.dust(dimension, level);
        }
    }

    /** The receiving player stands in a gravity bubble (true) or not; value = the bubble's gravity (g). */
    public record Bubble(boolean on, float value) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(on);
            buf.writeFloat(value);
        }

        static Bubble decode(FriendlyByteBuf buf) {
            return new Bubble(buf.readBoolean(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            GravityBubbles.localBubble(on, value);
        }
    }

    /**
     * 2.6.18 (space sweep 7 MA7): sheet lightning seen by the receiving player only, at a point inside the haze (GasGiantSkies);
     * the client draws it (AirSignals -> client/SheetLightning). Nothing exists on the server.
     */
    public record Flash(double x, double y, double z) {
        void encode(FriendlyByteBuf buf) {
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
        }

        static Flash decode(FriendlyByteBuf buf) {
            return new Flash(buf.readDouble(), buf.readDouble(), buf.readDouble());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            AirSignals.flash(x, y, z);
        }
    }

    /**
     * 2.6.18 (space sweep 7 A17 c, A18 a / b, PlanetWeather.syncSky): a world's sky state for its players: the weather kind
     * (PlanetWeather.Kind ordinal), the phase and the ticks left in it (the client times the storm front from them),
     * whether doWeatherCycle runs, a squall's strength, and the meteor shower running now (ticks left, whole length,
     * seed: every player's client draws the same streaks from it). Sent at changes and on arrival, never per tick.
     */
    public record Sky(ResourceLocation dimension, byte kind, byte phase, int ticks, boolean running, float squall, int showerLeft, int showerLen,
                      int showerSeed, float frontYaw) {
        // frontYaw (2.6.18 photo review): the yaw a camera turns to face a front set by /spaceprogram weather <dim> front
        // <progress> <yaw>; NaN = the front comes from upwind as always
        void encode(FriendlyByteBuf buf) {
            buf.m_130085_(dimension);
            buf.writeByte(kind);
            buf.writeByte(phase);
            buf.writeInt(ticks);
            buf.writeBoolean(running);
            buf.writeFloat(squall);
            buf.writeInt(showerLeft);
            buf.writeInt(showerLen);
            buf.writeInt(showerSeed);
            buf.writeFloat(frontYaw);
        }

        static Sky decode(FriendlyByteBuf buf) {
            return new Sky(buf.m_130281_(), buf.readByte(), buf.readByte(), buf.readInt(), buf.readBoolean(), buf.readFloat(), buf.readInt(),
                    buf.readInt(), buf.readInt(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            AirSignals.sky(this);
        }
    }

    /**
     * 2.6.18 (space sweep 7 A17 c / d): one sky event for every player of a world: a low meteor impact at x, z (visual and
     * sound only, nothing on the ground) or a quake (power 0..1, length in ticks). Seed: the client's look of it.
     */
    public record SkyEvent(ResourceLocation dimension, byte type, double x, double z, float power, int length, int seed) {
        public static final byte IMPACT = 1;
        public static final byte QUAKE = 2;
        /** 2.6.18 (lane air_big, photo review): a dust devil at x, z for length ticks (/spaceprogram weather marslands devil x z). */
        public static final byte DEVIL = 3;

        void encode(FriendlyByteBuf buf) {
            buf.m_130085_(dimension);
            buf.writeByte(type);
            buf.writeDouble(x);
            buf.writeDouble(z);
            buf.writeFloat(power);
            buf.writeInt(length);
            buf.writeInt(seed);
        }

        static SkyEvent decode(FriendlyByteBuf buf) {
            return new SkyEvent(buf.m_130281_(), buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readInt(), buf.readInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            AirSignals.event(this);
        }
    }
}
