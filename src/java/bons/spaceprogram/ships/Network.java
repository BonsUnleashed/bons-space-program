package bons.spaceprogram.ships;

import bons.spaceprogram.SpaceNetwork;
import bons.spaceprogram.ships.item.MagnetBootItem;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** The ships' message on the mod's channel: the boots key (client -> server). */
public final class Network {
    public static final SimpleChannel CHANNEL = SpaceNetwork.CHANNEL;

    private Network() {
    }

    public static void register() {
        CHANNEL.messageBuilder(ToggleBoots.class, SpaceNetwork.nextId(), NetworkDirection.PLAY_TO_SERVER)
                .encoder(ToggleBoots::encode).decoder(ToggleBoots::decode).consumerMainThread(ToggleBoots::handle).add();
    }

    /** Toggle the sender's worn magnetic boots: the armour slot, else a Curios "boots" slot. */
    public record ToggleBoots(boolean curios) {
        static void encode(ToggleBoots msg, FriendlyByteBuf buf) {
            buf.writeBoolean(msg.curios);
        }

        static ToggleBoots decode(FriendlyByteBuf buf) {
            return new ToggleBoots(buf.readBoolean());
        }

        static void handle(ToggleBoots msg, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            ItemStack feet = player.m_6844_(EquipmentSlot.FEET);
            if (!msg.curios && feet.m_41720_() instanceof MagnetBootItem) {
                MagnetBootItem.toggle(player, feet);
                return;
            }
            if (ModList.get().isLoaded("curios")) {
                bons.spaceprogram.ships.compat.CuriosBoots.toggleWorn(player);
            }
        }
    }
}
