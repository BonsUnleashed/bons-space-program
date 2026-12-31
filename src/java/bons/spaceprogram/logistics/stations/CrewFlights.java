package bons.spaceprogram.logistics.stations;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.logistics.StarSystems;
import bons.spaceprogram.ships.api.SpaceBodies;
import earth.terrarium.adastra.api.planets.Planet;
import earth.terrarium.adastra.common.config.AdAstraConfig;
import earth.terrarium.adastra.common.entities.vehicles.Rocket;
import earth.terrarium.adastra.common.handlers.base.SpaceStation;
import earth.terrarium.adastra.common.menus.PlanetsMenu;
import earth.terrarium.adastra.common.planets.AdAstraData;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * the owner 2026-12-28: Ad Astra's rockets no longer carry crew from planet to planet. Their planet menu is a jump that skips
 * space, whatever its size; ships and nodules are how people travel. Unmanned cargo rockets fly as before, and so does the
 * traffic between a world and its own space stations: a rocket with crew goes up to a station of the world it left (or
 * builds one there), and from a station down to that station's planet. A planet and its moon count as neighbours ("you
 * can allow the rocket to go to the moon of whatever planet it is on"): crews fly from one to the other, both ways, and
 * use the stations of both, within the rocket's tier.
 *
 * <p>The world a crew left is its home. Home is always allowed, whatever the rocket's tier: a player in survival cannot
 * close the planet menu at the top of the flight, so there must be a way down (a tier 1 rocket brought to Mars by ship).
 * Ad Astra's own planets, where a pack keeps them, can be reached by rocket only: from Earth and from each other they
 * stay open under Ad Astra's own rules. From a Cosmic Horizons world they are closed too, or they would be a way round.
 */
public final class CrewFlights {
    /** Stands in the menu's list of hidden planets when the rocket's tier is too low for its home: the client then ignores the tier. */
    public static final ResourceLocation ANY_TIER = new ResourceLocation("bons_space_program", "crew_any_tier");
    private static final String COSMOS = "cosmos";
    /** Moon = planet, as Cosmic Horizons places them (size and distance; its data calls J1900 "unknown_moon"). */
    private static final Map<ResourceKey<Level>, ResourceKey<Level>> PLANET_OF = Map.of(
            world("earth_moon"), Level.f_46428_, world("europa_lands"), world("jupiterlands"), world("j_1900"), world("j_1407blands"));

    private CrewFlights() {
    }

    /**
     * The planet a rocket at x/z of this level belongs to: the level's own planet; in a star system the planet of the
     * station under it, or without a station (a pad on a ship or on blocks in open space) the nearest planet.
     */
    public static ResourceKey<Level> home(Level level, double x, double z) {
        ResourceKey<Level> here = level.m_46472_();
        if (!StarSystems.isCosmicOrbit(here)) {
            ResourceKey<Level> planet = AdAstraData.getPlanetLocation(here);
            return planet != null ? planet : Level.f_46428_;
        }
        if (level instanceof ServerLevel system) {
            StationRecords.Station station = StationRecords.get(system).at(x, z);
            if (station != null && AdAstraData.isPlanet(station.planet())) {
                return station.planet();
            }
        }
        ResourceKey<Level> nearest = Level.f_46428_;
        double best = Double.MAX_VALUE;
        for (bons.spaceprogram.ships.space.Planet p : SpaceBodies.planets(level)) {
            if (!AdAstraData.isPlanet(p.dimension())) {
                continue;
            }
            double dx = p.position().x() - x, dz = p.position().z() - z;
            double d = Math.sqrt(dx * dx + dz * dz) - p.radius();
            if (d < best) {
                best = d;
                nearest = p.dimension();
            }
        }
        return nearest;
    }

    private static ResourceKey<Level> world(String path) {
        return ResourceKey.m_135785_(Registries.f_256858_, new ResourceLocation(COSMOS, path));
    }

    /** The moon of a planet, the planet of a moon, or null. */
    private static ResourceKey<Level> neighbour(ResourceKey<Level> home) {
        ResourceKey<Level> planet = PLANET_OF.get(home);
        if (planet != null) {
            return planet;
        }
        for (Map.Entry<ResourceKey<Level>, ResourceKey<Level>> e : PLANET_OF.entrySet()) {
            if (e.getValue().equals(home)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** True for home's neighbour when a rocket of this tier can land there. */
    private static boolean nextDoor(ResourceKey<Level> home, ResourceKey<Level> target, int tier) {
        Planet planet = AdAstraData.getPlanet(target);
        return target.equals(neighbour(home)) && planet != null && planet.tier() <= tier;
    }

    private static boolean homeOrOrbit(ResourceKey<Level> target, ResourceKey<Level> home) {
        if (target.equals(home)) {
            return true;
        }
        Planet planet = AdAstraData.getPlanet(home);
        return planet != null && target.equals(planet.orbit().orElse(null));
    }

    private static boolean cosmic(ResourceKey<Level> dimension) {
        return COSMOS.equals(dimension.m_135782_().m_135827_());
    }

    /** True for a world this crew has to reach by ship or nodule: from Cosmic Horizons' worlds everything but home and its neighbour. */
    private static boolean closed(Level from, ResourceKey<Level> home, ResourceKey<Level> target) {
        ResourceKey<Level> other = neighbour(home);   // its stations may stand in another space: Ad Astra's own Earth orbit, where a pack keeps it
        return !homeOrOrbit(target, home) && !(other != null && homeOrOrbit(target, other)) && (cosmic(target) || cosmic(from.m_46472_()));
    }

    /** Where the way back down must not depend on the rocket's tier or the hidden list: the menu may offer nothing else. */
    private static boolean alwaysHome(Level from, ResourceKey<Level> home) {
        return cosmic(from.m_46472_()) || home.equals(Level.f_46428_);
    }

    /**
     * For ModUtils.canTeleportToPlanet, which every request of the planet menu passes (land, land on a station, build a
     * station): TRUE = home or its star system, FALSE = closed, null = Ad Astra's own rule.
     */
    public static Boolean ruling(Player player, Planet target) {
        if (CompatConfig.crewsToOtherPlanets() || target == null || !(player.m_9236_() instanceof ServerLevel level)
                || !(player.m_20202_() instanceof Rocket rocket) || !(player.f_36096_ instanceof PlanetsMenu)
                || rocket.m_20186_() < AdAstraConfig.atmosphereLeave) {
            return null;
        }
        ResourceKey<Level> home = home(level, rocket.m_20185_(), rocket.m_20189_());
        ResourceKey<Level> to = target.dimension();
        if (alwaysHome(level, home) && (to.equals(home) || (homeOrOrbit(to, home) && StarSystems.isCosmicOrbit(to)))) {
            return Boolean.TRUE;
        }
        return closed(level, home, to) ? Boolean.FALSE : null;
    }

    /** May this crew land on the station at that chunk? In Cosmic Horizons' star systems only on those of its home and of home's neighbour. */
    public static boolean mayDock(ServerPlayer player, ServerLevel system, ChunkPos chunk) {
        if (CompatConfig.crewsToOtherPlanets() || !(player.m_20202_() instanceof Rocket rocket) || !StarSystems.isCosmicOrbit(system.m_46472_())) {
            return true;
        }
        ResourceKey<Level> home = home(player.m_9236_(), rocket.m_20185_(), rocket.m_20189_());
        ResourceKey<Level> planet = stationOf(system, chunk);
        return planet.equals(home) || nextDoor(home, planet, rocket.tier());
    }

    private static ResourceKey<Level> stationOf(ServerLevel system, ChunkPos chunk) {
        BlockPos middle = chunk.m_151394_(0);
        return home(system, middle.m_123341_(), middle.m_123343_());
    }

    /** Ad Astra's comma list of hidden planets as this crew's menu gets it: with every closed world, never with its home. */
    public static String hidden(ServerPlayer player, String configured) {
        if (CompatConfig.crewsToOtherPlanets() || !(player.m_20202_() instanceof Rocket rocket)) {
            return configured;
        }
        Level level = player.m_9236_();
        ResourceKey<Level> home = home(level, rocket.m_20185_(), rocket.m_20189_());
        Set<String> out = new LinkedHashSet<>(List.of(configured.split(",")));
        Planet homePlanet = AdAstraData.getPlanet(home);
        boolean always = alwaysHome(level, home);
        boolean tooLow = always && homePlanet != null && rocket.tier() < homePlanet.tier();
        for (Planet record : AdAstraData.planets().values()) {
            ResourceKey<Level> planet = record.dimension();
            if (always && homeOrOrbit(planet, home)) {
                out.remove(planet.m_135782_().toString());
            } else if (closed(level, home, planet) || (tooLow && record.tier() > rocket.tier())) {   // tooLow: the menu ignores the tier
                out.add(planet.m_135782_().toString());
            }
        }
        if (tooLow) {
            out.add(ANY_TIER.toString());
        }
        return String.join(",", out);
    }

    /** Of the stations in a star system, those the menu shows this crew. */
    public static Map<UUID, Set<SpaceStation>> listed(ServerPlayer player, ServerLevel system, Map<UUID, Set<SpaceStation>> all) {
        if (system == null || all.isEmpty() || CompatConfig.crewsToOtherPlanets() || !(player.m_20202_() instanceof Rocket)
                || !StarSystems.isCosmicOrbit(system.m_46472_())) {
            return all;
        }
        Map<UUID, Set<SpaceStation>> out = new HashMap<>();
        all.forEach((owner, stations) -> {
            Set<SpaceStation> kept = new HashSet<>();
            for (SpaceStation s : stations) {
                if (mayDock(player, system, s.position())) {
                    kept.add(s);
                }
            }
            if (!kept.isEmpty()) {
                out.put(owner, kept);
            }
        });
        return out;
    }

    /** True when this flight reaches no planet but its own and the neighbour, and there are others it could have flown to before. */
    public static boolean homeOnly(Level level, ResourceKey<Level> home, int tier) {
        boolean shut = false;
        for (Planet planet : AdAstraData.planets().values()) {
            if (planet.isSpace() || planet.dimension().equals(home) || planet.dimension().equals(neighbour(home))) {
                continue;
            }
            if (closed(level, home, planet.dimension())) {
                shut = true;
            } else if (planet.tier() <= tier) {
                return false;
            }
        }
        return shut;
    }

    /** What a crew is told at the launch; null where the rocket can still reach other planets. */
    public static Component message(Level level, ResourceKey<Level> home, int tier) {
        if (!homeOnly(level, home, tier)) {
            return null;
        }
        ResourceKey<Level> other = neighbour(home);
        return other != null && nextDoor(home, other, tier)
                ? Component.m_237110_("text.bons_space_program.rocket.crew_home_and_neighbour", StarSystems.planetName(home), StarSystems.planetName(other))
                : Component.m_237110_("text.bons_space_program.rocket.crew_home_only", StarSystems.planetName(home));
    }

    /** At the start of the countdown: what this flight can reach, while there is still time to think again. */
    public static void tell(ServerPlayer player, Rocket rocket) {
        if (CompatConfig.crewsToOtherPlanets()) {
            return;
        }
        Level level = player.m_9236_();
        Component message = message(level, home(level, rocket.m_20185_(), rocket.m_20189_()), rocket.tier());
        if (message != null) {
            player.m_213846_(message.m_6881_().m_130940_(ChatFormatting.GRAY));
        }
    }
}
