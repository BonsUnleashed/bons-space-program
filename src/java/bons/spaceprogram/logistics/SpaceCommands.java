package bons.spaceprogram.logistics;

import bons.spaceprogram.logistics.cargo.CargoTickets;
import bons.spaceprogram.logistics.stations.StationRecords;
import bons.spaceprogram.logistics.stations.StationSpots;
import bons.spaceprogram.logistics.stations.Stations;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import earth.terrarium.adastra.api.planets.Planet;
import earth.terrarium.adastra.api.planets.PlanetApi;
import earth.terrarium.adastra.common.handlers.SpaceStationHandler;
import earth.terrarium.adastra.common.planets.AdAstraData;
import earth.terrarium.adastra.common.recipes.SpaceStationRecipe;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Operator commands (permission 2), also the server-rig entry points:
 * <ul><li>/spaceprogram status - the three star systems as Ad Astra sees them (record, orbit, launchable, the "not a
 * planet" answers), Earth's orbit, stations built, active cargo chunk tickets, the main switches;</li>
 * <li>/spaceprogram station &lt;planet dimension&gt; [owner] - builds a station near that planet exactly as the planet
 * menu would (same ring, template, launch pad and records) but without rocket, materials or landing; owned by the
 * given player (listed in his planet menu) or by nobody.</li></ul>
 */
public final class SpaceCommands {
    private static final List<String> SYSTEMS = List.of("cosmos:solar_system", "cosmos:alpha_system", "cosmos:b_1400_centauri", "cosmos:gaia_bh_1");
    private static final UUID NOBODY = new UUID(0L, 0L);

    private SpaceCommands() {
    }

    /** status and station under /spaceprogram (SpaceProgramCommands). */
    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.m_82127_("status").executes(ctx -> status(ctx.getSource())))
                .then(Commands.m_82127_("station").then(Commands.m_82129_("planet", DimensionArgument.m_88805_())
                        .executes(ctx -> station(ctx.getSource(), DimensionArgument.m_88808_(ctx, "planet"), null))
                        .then(Commands.m_82129_("owner", EntityArgument.m_91466_())
                                .executes(ctx -> station(ctx.getSource(), DimensionArgument.m_88808_(ctx, "planet"),
                                        EntityArgument.m_91474_(ctx, "owner"))))));
    }

    private static void say(CommandSourceStack source, String text) {
        source.m_288197_(() -> Component.m_237113_(text), false);
    }

    private static int status(CommandSourceStack source) {
        MinecraftServer server = source.m_81377_();
        for (String id : SYSTEMS) {
            ResourceKey<Level> key = ResourceKey.m_135785_(Registries.f_256858_, new ResourceLocation(id));
            ServerLevel level = server.m_129880_(key);
            int ours = level == null ? 0 : StationRecords.get(level).stations().size();
            int theirs = 0;
            if (level != null && AdAstraData.isPlanet(key)) {
                for (Set<?> s : SpaceStationHandler.getAllSpaceStations(level).values()) {
                    theirs += s.size();
                }
            }
            say(source, id + ": loaded=" + (level != null) + " record=" + AdAstraData.isPlanet(key) + " orbit=" + AdAstraData.isSpace(key)
                    + " launchable=" + AdAstraData.canLaunchFrom(key) + " api.isPlanet=" + PlanetApi.API.isPlanet(key)
                    + " api.isExtraterrestrial=" + PlanetApi.API.isExtraterrestrial(key) + " solar=" + PlanetApi.API.getSolarPower(key)
                    + " stations=" + ours + " (Ad Astra store " + theirs + ")");
        }
        Planet earth = PlanetApi.API.getPlanet(Level.f_46428_);
        say(source, "minecraft:overworld orbit = " + (earth == null ? "no record" : earth.orbit().map(k -> k.m_135782_().toString()).orElse("none")));
        say(source, "cargo chunk tickets active: " + CargoTickets.count() + "; switches: stations=" + SpaceConfig.stations() + " cargo="
                + SpaceConfig.cargo() + " scoop=" + SpaceConfig.scoop() + " triggers=" + SpaceConfig.triggers());
        return 1;
    }

    private static int station(CommandSourceStack source, ServerLevel planetLevel, ServerPlayer owner) throws CommandSyntaxException {
        ResourceKey<Level> planetKey = planetLevel.m_46472_();
        if (Stations.switchedOff(planetKey)) {
            source.m_81352_(Component.m_237113_("space stations are switched off ([stations] enabled = false in bons_space_program-common.toml)"));
            return 0;
        }
        if (!Stations.handles(planetKey)) {
            source.m_81352_(Component.m_237113_(planetKey.m_135782_() + " has no Ad Astra record whose orbit is a Cosmic Horizons star system"));
            return 0;
        }
        Planet planet = PlanetApi.API.getPlanet(planetKey);
        ServerLevel system = source.m_81377_().m_129880_(planet.orbit().get());
        if (system == null) {
            source.m_81352_(Component.m_237113_("star system " + planet.orbit().get().m_135782_() + " is not loaded"));
            return 0;
        }
        SpaceStationRecipe recipe = SpaceStationRecipe.getSpaceStation(system, system.m_46472_()).orElse(null);
        if (recipe == null) {
            source.m_81352_(Component.m_237113_("no space station recipe for " + system.m_46472_().m_135782_()));
            return 0;
        }
        StructureTemplate template = system.m_215082_().m_230359_(recipe.structure());
        Vec3i size = template.m_163801_();
        long start = System.nanoTime();
        if (size.m_123341_() <= 0) {
            source.m_81352_(Component.m_237113_("the station template " + recipe.structure() + " is empty or missing"));
            return 0;
        }
        StationSpots.Search search = StationSpots.search(system, planetKey, size);
        StationSpots.Spot spot = search.spot();
        if (spot == null) {
            source.m_81352_(Component.m_237113_("no station slot near " + planetKey.m_135782_() + " (" + search.failure() + ", "
                    + search.shipBlocked() + " slot(s) with a ship): ").m_7220_(Stations.failure(search.failure(), system)));
            return 0;
        }
        if (Stations.nothingStays(system, spot, size)) {
            source.m_81352_(Component.m_237113_("nothing can be built in open space while enable_empty_space_chunk is on (bons_space_program-server.toml)"));
            return 0;
        }
        UUID id = owner == null ? NOBODY : owner.m_20148_();
        Stations.Built b = Stations.place(system, planetKey, id, owner == null ? "/spaceprogram (nobody)" : owner.m_7755_().getString(),
                template, size, spot, start);
        say(source, "built " + b.name().getString() + " in " + system.m_46472_().m_135782_() + " at " + b.origin().m_123341_() + " "
                + b.origin().m_123342_() + " " + b.origin().m_123343_() + ", hub deck y " + b.deck() + ", landing " + (int) b.landing().f_82479_ + " "
                + (int) b.landing().f_82480_ + " " + (int) b.landing().f_82481_ + ", launch pad "
                + (b.pad() == null ? "none" : b.pad().m_123341_() + " " + b.pad().m_123342_() + " " + b.pad().m_123343_()));
        return 1;
    }
}
