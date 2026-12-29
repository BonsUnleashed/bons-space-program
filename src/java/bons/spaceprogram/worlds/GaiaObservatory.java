package bons.spaceprogram.worlds;

import bons.spaceprogram.BonsSpaceProgram;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

/**
 * A reason to reach Gaia BH-1 (journey review JOURNEY-10): the derelict observatory (template
 * bons_space_program:gaia/observatory, sitesgen/designs/gaia.py) is placed once per world, the first time a player
 * arrives in cosmos:gaia_bh_1. It goes ahead of the system's arrival point (Cosmic Horizons' cosmic_data gaia_bh_1.json,
 * gui_data origin, read from the server's data packs, so a pack that moves the arrival point moves the observatory with
 * it): its centre OFFSETS blocks along +z, where the black hole lies and the telescope points, and only into empty space
 * (players may have built there; a ship arriving at the arrival point keeps at least 45 blocks of room). Placement
 * happens on the server tick after the arrival, never inside the dimension change. A player inside the observatory gets
 * the "Event Horizon" advancement (criterion "entered"; opening its archive counts too, a vanilla trigger in the JSON).
 * Space is a void dimension: placing the template generates a few flat chunks. Off with [worlds] gaia_observatory.
 */
public final class GaiaObservatory {
    public static final ResourceKey<Level> GAIA = ResourceKey.m_135785_(Registries.f_256858_, new ResourceLocation("cosmos", "gaia_bh_1"));
    static final ResourceLocation TEMPLATE = new ResourceLocation(BonsSpaceProgram.MOD_ID, "gaia/observatory");
    static final ResourceLocation ADVANCEMENT = new ResourceLocation(BonsSpaceProgram.MOD_ID, "worlds/event_horizon");
    static final ResourceLocation COSMIC_DATA = new ResourceLocation("cosmos", "cosmic_data/gaia_bh_1.json");
    static final BlockPos FALLBACK_ARRIVAL = new BlockPos(29000, 460, 29000);
    /** The observatory's centre relative to the arrival point along z; the first free spot wins. */
    static final int[] OFFSETS = {64, 112, 160, 208, -64, -112};
    private static final int CHECK_TICKS = 20;
    private static final int RESCAN_TICKS = 200;
    private static UUID pending;
    private static boolean pendingSet;
    /** 2.6.12 (space sweep 6 L3-05): this run placed (part of) the observatory: a clean stop confirms its record. */
    private static boolean placedThisRun;
    /** 2.14.0 (bug sweep O2-6): the last try found no free spot. Only a new arrival asks again: the rescan did it every ten seconds,
     *  each time reading six template-sized boxes and writing the same warning. */
    private static boolean noSpot;

    private GaiaObservatory() {
    }

    /** What place() did, for the log and the operator command. */
    public record Result(boolean placed, BlockPos origin, Vec3i size, BlockPos arrival, String message) {
    }

    static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (GAIA.equals(event.getTo()) && event.getEntity() instanceof ServerPlayer player) {
            pend(player);
        }
    }

    static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && GAIA.equals(player.m_9236_().m_46472_())) {
            pend(player);
        }
    }

    static void serverStopped(ServerStoppedEvent event) {
        // 2.6.12 (space sweep 6 L3-05): a clean stop has written the observatory's chunks too: its record is confirmed
        if (placedThisRun) {
            ServerLevel gaia = event.getServer().m_129880_(GAIA);
            if (gaia != null) {
                ObservatoryRecord record = ObservatoryRecord.get(gaia);
                if (record.unconfirmed && !record.fromDisk) {
                    record.unconfirmed = false;
                    SiteParts.saveNow(gaia, record, ObservatoryRecord.FILE);
                }
            }
        }
        placedThisRun = false;
        noSpot = false;
        pending = null;
        pendingSet = false;
    }

    private static void pend(ServerPlayer player) {
        pending = player.m_20148_();
        pendingSet = true;
    }

    static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        int now = server.m_129921_();
        if (!pendingSet && now % RESCAN_TICKS != 0 && now % CHECK_TICKS != 0) {
            return;
        }
        ServerLevel gaia = server.m_129880_(GAIA);
        if (gaia == null) {
            pendingSet = false;
            return;
        }
        ObservatoryRecord record = ObservatoryRecord.get(gaia);
        if (pendingSet) {
            pendingSet = false;
            if (!record.placed && WorldsConfig.observatory()) {
                ServerPlayer player = pending == null ? null : server.m_6846_().m_11259_(pending);
                Result r = place(gaia, false, player == null ? "an arrival" : player.m_7755_().getString());
                if (r.placed() && player != null && GAIA.equals(player.m_9236_().m_46472_())) {
                    player.m_213846_(Component.m_264568_("text.bons_space_program.worlds.observatory_found",
                            "Something drifts in the dark ahead: a derelict observatory.").m_130940_(ChatFormatting.AQUA));
                }
            }
        }
        // the Gaia level's own players (ServerLevel.players): also a test fixture's FakePlayer added with addNewPlayer
        if (now % RESCAN_TICKS == 0 && !noSpot && !record.placed && WorldsConfig.observatory()) {
            for (ServerPlayer p : gaia.m_6907_()) {
                if (!p.m_5833_()) {
                    pend(p);   // an arrival the events did not report (a teleport of another mod): placed next tick
                    break;
                }
            }
        }
        if (now % CHECK_TICKS == 0 && record.placed) {
            if (record.unconfirmed && record.fromDisk) {
                verify(gaia, record);   // 2.6.12 (L3-05)
            }
            for (ServerPlayer p : gaia.m_6907_()) {
                if (record.contains(p.m_20183_(), 2)) {
                    award(server, p);
                }
            }
        }
    }

    private static void award(MinecraftServer server, ServerPlayer player) {
        Advancement adv = server.m_129889_().m_136041_(ADVANCEMENT);
        if (adv == null) {
            return;
        }
        PlayerAdvancements progress = player.m_8960_();
        if (!progress.m_135996_(adv).m_8193_()) {
            progress.m_135988_(adv, "entered");
        }
    }

    /**
     * Places the observatory unless this world has it already (force = place another one anyway, at the next free spot).
     * The caller is on the server thread.
     */
    public static Result place(ServerLevel gaia, boolean force, String who) {
        ObservatoryRecord record = ObservatoryRecord.get(gaia);
        if (record.placed && !force) {
            return new Result(false, record.origin, record.size, record.arrival, "already placed");
        }
        StructureTemplate template = gaia.m_215082_().m_230359_(TEMPLATE);
        Vec3i size = template.m_163801_();
        if (size.m_123341_() <= 0 || size.m_123342_() <= 0 || size.m_123343_() <= 0) {
            if (!noSpot) {
                BonsSpaceProgram.LOG.warn("Bons Space Program [worlds]: template {} is empty or missing; no observatory at Gaia BH-1", TEMPLATE);
            }
            noSpot = true;
            return new Result(false, null, size, null, "template " + TEMPLATE + " missing");
        }
        long start = System.nanoTime();
        BlockPos arrival = arrivalPoint(gaia.m_7654_());
        for (int dz : OFFSETS) {
            BlockPos centre = arrival.m_7918_(0, 0, dz);
            BlockPos origin = centre.m_7918_(-size.m_123341_() / 2, -size.m_123342_() / 2, -size.m_123343_() / 2);
            if (origin.m_123342_() < gaia.m_141937_() + 4 || origin.m_123342_() + size.m_123342_() > gaia.m_151558_() - 4) {
                continue;
            }
            if (force && record.placed && overlaps(record, origin, size)) {
                continue;
            }
            if (bons.spaceprogram.ships.space.EmptySpaceChunks.touches(gaia, origin, size)) {
                continue;   // 2.14.0: with enable_empty_space_chunk on it was recorded as placed, and nothing stood there
            }
            if (!empty(gaia, origin, size)) {
                continue;
            }
            template.m_230328_(gaia, origin, origin, new StructurePlaceSettings(), gaia.f_46441_, 2);
            record.record(origin, size, arrival, who, gaia.m_46467_());
            // 2.6.12 (space sweep 6 L3-05): the record on disk now (it waited for the next autosave while the observatory's
            // chunks were written sooner: a crash in between built a second observatory at the next arrival)
            SiteParts.saveNow(gaia, record, ObservatoryRecord.FILE);
            placedThisRun = true;
            noSpot = false;
            BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: placed the derelict observatory in {} at {} {} {} ({} x {} x {}, {} blocks "
                            + "from the arrival point {} {} {}) for {} in {} ms", GAIA.m_135782_(), origin.m_123341_(), origin.m_123342_(),
                    origin.m_123343_(), size.m_123341_(), size.m_123342_(), size.m_123343_(), Math.abs(dz), arrival.m_123341_(),
                    arrival.m_123342_(), arrival.m_123343_(), who, (System.nanoTime() - start) / 1_000_000);
            return new Result(true, origin, size, arrival, "placed");
        }
        if (noSpot && !force) {
            return new Result(false, null, size, arrival, record.skipped);   // said once
        }
        noSpot = true;
        record.skip("no empty spot along z from the arrival point " + arrival.m_123341_() + " " + arrival.m_123342_() + " " + arrival.m_123343_());
        BonsSpaceProgram.LOG.warn("Bons Space Program [worlds]: no empty {} x {} x {} spot near Gaia BH-1's arrival point {} {} {}: no observatory yet",
                size.m_123341_(), size.m_123342_(), size.m_123343_(), arrival.m_123341_(), arrival.m_123342_(), arrival.m_123343_());
        return new Result(false, null, size, arrival, record.skipped);
    }

    /**
     * 2.6.12 (space sweep 6 L3-05): the run that placed the observatory ended without a clean stop, so its chunks may never
     * have reached the disk. Once they are loaded (nothing is loaded for this), the parts that are missing (SiteParts) are
     * placed again at the recorded spot; the parts that are there stay as they are.
     */
    private static void verify(ServerLevel gaia, ObservatoryRecord record) {
        StructureTemplate template = gaia.m_215082_().m_230359_(TEMPLATE);
        if (template.m_163801_().m_123341_() <= 0) {
            record.fromDisk = false;   // no template to compare with (the placement warned already)
            return;
        }
        net.minecraft.world.level.levelgen.structure.BoundingBox box = SiteParts.box(template, record.origin, Rotation.NONE);
        if (!SiteParts.loaded(gaia, box)) {
            return;
        }
        java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> missing =
                SiteParts.missing(gaia, template, record.origin, Rotation.NONE);
        for (net.minecraft.world.level.levelgen.structure.BoundingBox part : missing) {
            SiteParts.place(gaia, template, record.origin, Rotation.NONE, part);
        }
        record.fromDisk = false;
        record.unconfirmed = !missing.isEmpty();
        placedThisRun |= !missing.isEmpty();
        SiteParts.saveNow(gaia, record, ObservatoryRecord.FILE);
        if (missing.isEmpty()) {
            BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: the derelict observatory at {} {} {} is on disk whole",
                    record.origin.m_123341_(), record.origin.m_123342_(), record.origin.m_123343_());
        } else {
            BonsSpaceProgram.LOG.info("Bons Space Program [worlds]: {} of {} chunk parts of the derelict observatory at {} {} {} were lost in a crash "
                            + "before they were written; placed again", missing.size(), SiteParts.parts(box).size(), record.origin.m_123341_(),
                    record.origin.m_123342_(), record.origin.m_123343_());
        }
    }

    private static boolean overlaps(ObservatoryRecord r, BlockPos o, Vec3i s) {
        return o.m_123341_() < r.origin.m_123341_() + r.size.m_123341_() && o.m_123341_() + s.m_123341_() > r.origin.m_123341_()
                && o.m_123342_() < r.origin.m_123342_() + r.size.m_123342_() && o.m_123342_() + s.m_123342_() > r.origin.m_123342_()
                && o.m_123343_() < r.origin.m_123343_() + r.size.m_123343_() && o.m_123343_() + s.m_123343_() > r.origin.m_123343_();
    }

    /** Nothing but air in the box (loads the flat space chunks it touches). */
    private static boolean empty(ServerLevel level, BlockPos o, Vec3i size) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = 0; x < size.m_123341_(); x++) {
            for (int z = 0; z < size.m_123343_(); z++) {
                for (int y = 0; y < size.m_123342_(); y++) {
                    p.m_122178_(o.m_123341_() + x, o.m_123342_() + y, o.m_123343_() + z);
                    if (!level.m_8055_(p).m_60795_()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Gaia BH-1's arrival point: origin_x/y/z of the gui_data system whose travel_dimension is cosmos:gaia_bh_1. */
    static BlockPos arrivalPoint(MinecraftServer server) {
        try {
            Optional<Resource> res = server.m_177941_().m_213713_(COSMIC_DATA);
            if (res.isPresent()) {
                try (Reader reader = res.get().m_215508_()) {
                    JsonObject root = SpaceSize.spread(java.util.List.of(JsonParser.parseReader(reader).getAsJsonObject()), SpaceSize.of(server)).get(0);
                    JsonObject gui = root.getAsJsonObject("gui_data");
                    for (Map.Entry<String, JsonElement> e : gui.entrySet()) {
                        JsonObject sys = e.getValue().getAsJsonObject();
                        if (sys.has("travel_dimension") && GAIA.m_135782_().toString().equals(sys.get("travel_dimension").getAsString())) {
                            return BlockPos.m_274561_(sys.get("origin_x").getAsDouble(), sys.get("origin_y").getAsDouble(),
                                    sys.get("origin_z").getAsDouble());
                        }
                    }
                }
            }
        } catch (Exception e) {
            BonsSpaceProgram.LOG.warn("Bons Space Program [worlds]: could not read {} ({}); using the arrival point {} {} {}", COSMIC_DATA,
                    e.toString(), FALLBACK_ARRIVAL.m_123341_(), FALLBACK_ARRIVAL.m_123342_(), FALLBACK_ARRIVAL.m_123343_());
        }
        return FALLBACK_ARRIVAL;
    }

    /** The record for /spaceprogram worlds gaia status. */
    static String describe(ServerLevel gaia) {
        ObservatoryRecord r = ObservatoryRecord.get(gaia);
        if (r.placed) {
            return "placed at " + r.origin.m_123341_() + " " + r.origin.m_123342_() + " " + r.origin.m_123343_() + " (" + r.size.m_123341_()
                    + " x " + r.size.m_123342_() + " x " + r.size.m_123343_() + ", arrival point " + r.arrival.m_123341_() + " "
                    + r.arrival.m_123342_() + " " + r.arrival.m_123343_() + ") for " + r.by + " at game time " + r.tick;
        }
        return "not placed yet" + (r.skipped.isEmpty() ? "" : " (last try: " + r.skipped + ")") + "; gaia_observatory = "
                + WorldsConfig.observatory();
    }
}
