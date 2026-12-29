package bons.spaceprogram.logistics.stations;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import bons.spaceprogram.logistics.StarSystems;
import earth.terrarium.adastra.api.planets.Planet;
import earth.terrarium.adastra.api.planets.PlanetApi;
import earth.terrarium.adastra.common.blocks.LaunchPadBlock;
import earth.terrarium.adastra.common.blocks.properties.LaunchPadPartProperty;
import earth.terrarium.adastra.common.handlers.LaunchingDimensionHandler;
import earth.terrarium.adastra.common.handlers.SpaceStationHandler;
import earth.terrarium.adastra.common.handlers.base.SpaceStation;
import earth.terrarium.adastra.common.recipes.SpaceStationRecipe;
import earth.terrarium.adastra.common.recipes.base.IngredientHolder;
import earth.terrarium.adastra.common.utils.ModUtils;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Sweep P5 + F13: Ad Astra's "construct space station" request for a planet whose orbit is a Cosmic Horizons star
 * system. Ad Astra's own handler would place the station at the player's launch X/Z (meaningless in a star system)
 * and, for Earth, at an orbit dimension this pack removed. This replacement keeps Ad Astra's checks (orbit record,
 * planet menu + rocket tier, recipe, ingredients), builds Ad Astra's station template on a ring around the chosen
 * planet (StationSpots), writes it into Ad Astra's own station store (so the planet menu lists it and "land on station"
 * works) and lands the player on its hub.
 */
public final class Stations {
    private Stations() {
    }

    /** True when this jar's handler takes the request for that planet (decided from static records; any thread). */
    public static boolean handles(ResourceKey<Level> planetDimension) {
        return SpaceConfig.stations() && orbitsStarSystem(planetDimension);
    }

    /**
     * LOGISTICS-08: stations switched off and the planet orbits a Cosmic Horizons star system. Ad Astra's own handler would
     * then build its station at y 100 over the player's launch X/Z (this jar's station recipes name the star systems), so
     * the request is refused instead (refuseSwitchedOff).
     */
    public static boolean switchedOff(ResourceKey<Level> planetDimension) {
        return !SpaceConfig.stations() && orbitsStarSystem(planetDimension);
    }

    public static void refuseSwitchedOff(Player player) {
        if (player instanceof ServerPlayer sp) {
            tell(sp, "text.bons_space_program.station.off", "Space stations are switched off on this server.");
        }
    }

    private static boolean orbitsStarSystem(ResourceKey<Level> planetDimension) {
        Planet planet = PlanetApi.API.getPlanet(planetDimension);
        return planet != null && planet.orbit().isPresent() && StarSystems.isCosmicOrbit(planet.orbit().get());
    }

    public static void construct(ResourceKey<Level> planetDimension, Player player) {
        if (!(player.m_9236_() instanceof ServerLevel launch) || !(player instanceof ServerPlayer sp)) {
            return;
        }
        Planet planet = PlanetApi.API.getPlanet(planetDimension);
        if (planet == null || planet.orbit().isEmpty()) {
            return;
        }
        ServerLevel system = launch.m_7654_().m_129880_(planet.orbit().get());
        if (system == null || !PlanetApi.API.isSpace(system)) {
            tell(sp, "text.bons_space_program.station.no_orbit", "That star system is not loaded on this server.");
            return;
        }
        if (!ModUtils.canTeleportToPlanet(sp, planet)) {
            return;
        }
        SpaceStationRecipe recipe = SpaceStationRecipe.getSpaceStation(system, system.m_46472_()).orElse(null);
        if (recipe == null) {
            tell(sp, "text.bons_space_program.station.no_recipe", "No space station recipe for this star system.");
            return;
        }
        if (!SpaceStationRecipe.hasIngredients(sp, system, recipe)) {
            tell(sp, "text.bons_space_program.station.missing", "You do not carry the station's materials.");
            return;
        }
        StructureTemplate template = system.m_215082_().m_230359_(recipe.structure());
        Vec3i size = template.m_163801_();
        if (size.m_123341_() <= 0 || size.m_123342_() <= 0 || size.m_123343_() <= 0) {
            Logistics.LOG.warn("Bons Space Program [logistics]: station template {} is empty or missing", recipe.structure());
            tell(sp, "text.bons_space_program.station.no_template", "The station template is missing.");
            return;
        }
        long start = System.nanoTime();
        StationSpots.Search search = StationSpots.search(system, planetDimension, size);
        StationSpots.Spot spot = search.spot();
        if (spot == null) {
            sp.m_213846_(failure(search.failure(), system).m_130940_(ChatFormatting.RED));
            return;
        }
        if (nothingStays(system, spot, size)) {
            tell(sp, "text.bons_space_program.station.empty_space", "Nothing can be built in open space on this server (enable_empty_space_chunk is on).");
            return;
        }
        if (!consume(sp, recipe)) {
            tell(sp, "text.bons_space_program.station.missing", "You do not carry the station's materials.");
            return;
        }
        Built built = place(system, planetDimension, sp.m_20148_(), sp.m_7755_().getString(), template, size, spot, start);
        LaunchingDimensionHandler.addSpawnLocation(sp, launch);
        sp.m_213846_(Component.m_237110_("text.bons_space_program.station.built", built.name(), built.origin().m_123341_(),
                built.origin().m_123342_(), built.origin().m_123343_()).m_130940_(ChatFormatting.AQUA));
        ModUtils.land(sp, system, built.landing());
    }

    /** 2.14.0 (bug sweep O1-4): with enable_empty_space_chunk on, open space holds no block: the station's materials were taken
     *  and nothing stood there, or (beside a meteor field, whose chunks are real) only a part. True = refuse before anything is taken. */
    public static boolean nothingStays(ServerLevel system, StationSpots.Spot spot, Vec3i size) {
        return bons.spaceprogram.ships.space.EmptySpaceChunks.touches(system, spot.origin(), size);
    }

    /** What place() built: template origin, station chunk, launch pad (or null), name, and where a lander should start. */
    public record Built(BlockPos origin, ChunkPos chunk, BlockPos pad, Component name, int deck, Vec3 landing) {
    }

    /**
     * Places the template at the spot, adds the launch pad, and records the station in Ad Astra's store (the planet menu
     * lists it; land-on-station works) and in this jar's records. Shared by the planet menu and /spaceprogram station.
     */
    public static Built place(ServerLevel system, ResourceKey<Level> planetDimension, UUID owner, String ownerName, StructureTemplate template,
                              Vec3i size, StationSpots.Spot spot, long start) {
        BlockPos origin = spot.origin();
        system.m_7726_().m_8387_(TicketType.f_9447_, new ChunkPos(origin), 2, origin);
        template.m_230328_(system, origin, origin, new StructurePlaceSettings(), system.f_46441_, 2);
        BlockPos pad = SpaceConfig.stationLaunchPad() ? placeLaunchPad(system, origin, size) : null;
        StationRecords records = StationRecords.get(system);
        int number = records.countFor(owner, planetDimension) + 1;
        Component name = Component.m_237110_("text.bons_space_program.station_name", StarSystems.planetName(planetDimension), number);
        SpaceStationHandler.getAllSpaceStations(system).computeIfAbsent(owner, k -> new HashSet<>()).add(new SpaceStation(spot.chunk(), name));
        records.add(new StationRecords.Station(planetDimension, origin, size, owner, spot.chunk()));
        BlockPos hub = spot.chunk().m_151394_(0);
        int deck = deckBelow(system, hub.m_123341_(), hub.m_123343_(), origin.m_123342_() + size.m_123342_(), origin.m_123342_());
        Logistics.LOG.info("Bons Space Program [logistics]: {} built station {} of {} in {} at {} {} {} (ring {}, hub {} {} deck y {}, launch pad {}, {} ms)",
                ownerName, number, planetDimension.m_135782_(), system.m_46472_().m_135782_(), origin.m_123341_(), origin.m_123342_(),
                origin.m_123343_(), Math.round(spot.ring()), hub.m_123341_(), hub.m_123343_(), deck,
                pad == null ? "none" : pad.m_123341_() + " " + pad.m_123342_() + " " + pad.m_123343_(), (System.nanoTime() - start) / 1_000_000);
        Vec3 landing = new Vec3(hub.m_123341_() - 0.5, origin.m_123342_() + size.m_123342_() + 14, hub.m_123343_() - 0.5);
        return new Built(origin, spot.chunk(), pad, name, deck, landing);
    }

    /**
     * Ad Astra's land-on-station packet drops the lander at y 600 over the station chunk's middle (about 77 blocks above
     * the hub). Over a station this jar built, start 14 blocks above its top instead: no crash even without braking.
     */
    public static Vec3 landingOverStation(ServerLevel target, Vec3 pos) {
        if (!SpaceConfig.stations() || !SpaceConfig.stationLowDrop() || !StarSystems.isCosmicOrbit(target.m_46472_())) {
            return pos;
        }
        StationRecords.Station s = StationRecords.get(target).at(pos.f_82479_, pos.f_82481_);
        if (s == null || pos.f_82480_ <= s.top() + 14) {
            return pos;
        }
        Logistics.LOG.info("Bons Space Program [logistics]: landing over the {} station at {} {} {} starts at y {} instead of {}", s.planet().m_135782_(),
                s.origin().m_123341_(), s.origin().m_123342_(), s.origin().m_123343_(), s.top() + 14, (int) pos.f_82480_);
        return new Vec3(pos.f_82479_, s.top() + 14, pos.f_82481_);
    }

    /** Takes exactly the recipe's counts, across as many slots as needed (Ad Astra's own takes from the first slot only). */
    private static boolean consume(ServerPlayer player, SpaceStationRecipe recipe) {
        if (player.m_7500_() || player.m_5833_()) {
            return true;
        }
        Inventory inv = player.m_150109_();
        for (IngredientHolder holder : recipe.ingredients()) {
            int have = 0;
            for (int i = 0; i < inv.m_6643_(); i++) {
                ItemStack s = inv.m_8020_(i);
                if (holder.ingredient().test(s)) {
                    have += s.m_41613_();
                }
            }
            if (have < holder.count()) {
                return false;
            }
        }
        for (IngredientHolder holder : recipe.ingredients()) {
            int left = holder.count();
            for (int i = 0; i < inv.m_6643_() && left > 0; i++) {
                ItemStack s = inv.m_8020_(i);
                if (holder.ingredient().test(s)) {
                    int take = Math.min(left, s.m_41613_());
                    inv.m_7407_(i, take);
                    left -= take;
                }
            }
        }
        return true;
    }

    /**
     * An Ad Astra launch pad on the flat solid deck nearest the hub (not the hub's own landing pit), with free space above
     * it: rockets placed there launch, since the star system has an Ad Astra record. Ad Astra's template: the spoke deck.
     */
    private static BlockPos placeLaunchPad(ServerLevel level, BlockPos origin, Vec3i size) {
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("ad_astra", "launch_pad"));
        if (!(block instanceof LaunchPadBlock)) {
            return null;
        }
        int sx = size.m_123341_(), sz = size.m_123343_(), top = origin.m_123342_() + size.m_123342_();
        int hubX = sx / 2, hubZ = sz / 2;
        int[][] deck = new int[sx][sz];
        for (int x = 0; x < sx; x++) {
            for (int z = 0; z < sz; z++) {
                deck[x][z] = deckBelow(level, origin.m_123341_() + x, origin.m_123343_() + z, top, origin.m_123342_());
            }
        }
        BlockPos best = null;
        int bestDist = Integer.MAX_VALUE;
        for (int x = 1; x < sx - 1; x++) {
            for (int z = 1; z < sz - 1; z++) {
                int d = Math.abs(x - hubX) + Math.abs(z - hubZ);
                if (d <= 2 || d >= bestDist || deck[x][z] == Integer.MIN_VALUE) {
                    continue;
                }
                int y = deck[x][z];
                boolean flat = true;
                for (int dx = -1; dx <= 1 && flat; dx++) {
                    for (int dz = -1; dz <= 1 && flat; dz++) {
                        flat = deck[x + dx][z + dz] == y && free(level, origin.m_123341_() + x + dx, y + 1, origin.m_123343_() + z + dz, 8);
                    }
                }
                if (flat) {
                    best = new BlockPos(origin.m_123341_() + x, y + 1, origin.m_123343_() + z);
                    bestDist = d;
                }
            }
        }
        if (best == null) {
            return null;
        }
        BlockState base = block.m_49966_();
        for (LaunchPadPartProperty part : LaunchPadPartProperty.values()) {
            // exactly LaunchPadBlock.setPlacedBy: pos.north(xOffset).east(yOffset); getController walks it back
            level.m_7731_(best.m_122013_(part.xOffset()).m_122030_(part.yOffset()), base.m_61124_(LaunchPadBlock.PART, part), 3);
        }
        return best;
    }

    /** Highest solid (collision) block in this column between top (exclusive) and bottom, or MIN_VALUE. */
    private static int deckBelow(ServerLevel level, int x, int z, int top, int bottom) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = top - 1; y >= bottom; y--) {
            p.m_122178_(x, y, z);
            BlockState s = level.m_8055_(p);
            if (!s.m_60795_() && s.m_280555_()) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    private static boolean free(ServerLevel level, int x, int y, int z, int height) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < height; i++) {
            p.m_122178_(x, y + i, z);
            if (!level.m_8055_(p).m_60795_()) {
                return false;
            }
        }
        return true;
    }

    private static void tell(ServerPlayer player, String key, String fallback) {
        player.m_213846_(Component.m_264568_(key, fallback).m_130940_(ChatFormatting.RED));
    }

    /** Which of the four reasons left no station slot, in the player's words (EXPLAIN; each also has its own log line). */
    public static MutableComponent failure(StationSpots.Failure failure, ServerLevel system) {
        if (failure == null) {
            return Component.m_264568_("text.bons_space_program.station.slots_full", "Every station slot around that planet is taken.");
        }
        return switch (failure) {
            case NO_PLANET_DATA -> Component.m_264568_("text.bons_space_program.station.no_planet",
                    "Bons Space Program cannot find that planet in its star system, so it has no station slots.");
            case STATION_Y -> Component.m_264642_("text.bons_space_program.station.bad_height",
                    "The station height set in the config (y %s) does not fit this star system (build height %s to %s).",
                    SpaceConfig.stationY(), system.m_141937_(), system.m_151558_());
            case NO_RING -> Component.m_264642_("text.bons_space_program.station.no_ring",
                    "No orbit within 20,000 blocks of that planet keeps %s blocks from every planet.", SpaceConfig.stationClearance());
            case NO_SLOT -> Component.m_264568_("text.bons_space_program.station.slots_full",
                    "Every station slot around that planet is taken, built over, blocked by a ship or too close to another station.");
        };
    }
}
