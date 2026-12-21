package bons.spaceprogram.logistics.cargo;

import bons.spaceprogram.logistics.StarSystems;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * The lines a shipment's sender reads (2.1.0, CARGO): translated on their client, kept in the ledger row so a sender
 * who was offline gets them at the next login (CargoLedger.welcome). Places are named with the planet's own name.
 */
final class CargoNotices {
    private static final String P = "text.bons_space_program.cargo.";

    private CargoNotices() {
    }

    static String shortId(UUID id) {
        return id == null ? "?" : id.toString().substring(0, 8);
    }

    /** "the cargo pad at x y z (Moon)" */
    static MutableComponent pad(ResourceKey<Level> dimension, BlockPos pos) {
        return Component.m_237110_(P + "at.pad", pos.m_123341_(), pos.m_123342_(), pos.m_123343_(), StarSystems.planetName(dimension));
    }

    /** 2.6.0 (space sweep 4 C4): "the cargo pad Borehole station (Europa)" for a named pad, else as pad(dimension, pos). */
    static MutableComponent pad(ResourceKey<Level> dimension, BlockPos pos, Component name) {
        return name == null ? pad(dimension, pos) : Component.m_237110_(P + "at.named_pad", name, StarSystems.planetName(dimension));
    }

    /** 2.6.0 (C4): the pad at pos with the name it has now (its chunk loaded), else its coordinates. */
    static MutableComponent pad(Level level, BlockPos pos) {
        CargoPadBlockEntity pad = CargoPadBlockEntity.at(level, pos);
        return pad(level.m_46472_(), pos, pad == null ? null : pad.padName());
    }

    /**
     * 2.6.0 (C4): where a flight card sends its cargo, as a short route label for the shipment list: "Europa · Borehole
     * station", "Europa · pad 12 64 -30", "Sol · ship Kestrel", or "back home" for a card without a pad.
     */
    static MutableComponent route(CompoundTag card) {
        if (card == null || !card.m_128425_(FlightCardItem.DESTINATION, 8)) {
            return Component.m_237115_(P + "route.back");
        }
        ResourceLocation id = ResourceLocation.m_135820_(card.m_128461_(FlightCardItem.DESTINATION));
        if (id == null) {
            return Component.m_237115_(P + "route.back");
        }
        ResourceKey<Level> dimension = ResourceKey.m_135785_(Registries.f_256858_, id);
        Object planet = StarSystems.planetName(dimension);
        if (card.m_128454_(FlightCardItem.SHIP) != 0) {
            return Component.m_237110_(P + "route.ship", planet, card.m_128461_(FlightCardItem.SHIP_NAME));
        }
        if (!card.m_128425_(FlightCardItem.PAD, 4)) {
            return Component.m_237115_(P + "route.back");
        }
        Component name = FlightCardItem.padName(card);
        BlockPos pos = BlockPos.m_122022_(card.m_128454_(FlightCardItem.PAD));
        return Component.m_237110_(P + "route.pad", planet, name != null ? name
                : Component.m_237110_(P + "pad_label", pos.m_123341_(), pos.m_123342_(), pos.m_123343_()));
    }

    /** "the cargo pad on ship name (Sol)" */
    static MutableComponent ship(String name, ResourceKey<Level> dimension) {
        return Component.m_237110_(P + "at.ship", name, StarSystems.planetName(dimension));
    }

    /** "the launch site at x y z (Earth)" */
    static MutableComponent site(ResourceKey<Level> dimension, BlockPos pos) {
        return Component.m_237110_(P + "at.site", pos.m_123341_(), pos.m_123342_(), pos.m_123343_(), StarSystems.planetName(dimension));
    }

    /** "a chest at x y z (Earth)" */
    static MutableComponent chest(ResourceKey<Level> dimension, BlockPos pos) {
        return Component.m_237110_(P + "at.chest", pos.m_123341_(), pos.m_123342_(), pos.m_123343_(), StarSystems.planetName(dimension));
    }

    /** "x y z (Earth)" */
    static MutableComponent place(ResourceKey<Level> dimension, BlockPos pos) {
        return Component.m_237110_(P + "at.place", pos.m_123341_(), pos.m_123342_(), pos.m_123343_(), StarSystems.planetName(dimension));
    }

    /** Why a shipment did not go (or could not unload) where its card said: cargo.why.&lt;key&gt;. */
    static MutableComponent why(String key, Object... args) {
        return Component.m_237110_(P + "why." + key, args);
    }

    /** One notice line: cargo.notice.&lt;key&gt;, the short shipment id first. */
    static MutableComponent notice(String key, Object... args) {
        return Component.m_237110_(P + "notice." + key, args);
    }

    /** What the sender is told at launch about where the shipment will go: cargo.plan.&lt;key&gt;. */
    static MutableComponent plan(String key, Object... args) {
        return Component.m_237110_(P + "plan." + key, args);
    }
}
