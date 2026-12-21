package bons.spaceprogram.lifesupport;

import earth.terrarium.adastra.api.systems.OxygenApi;
import earth.terrarium.adastra.api.systems.TemperatureApi;
import earth.terrarium.adastra.common.handlers.PlanetHandler;
import earth.terrarium.adastra.common.items.armor.SpaceSuitItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * HULL (2.1.0): what /spaceprogram air prints for an entity, so a crew member who freezes in a sealed cabin (LIFE-02 stayed
 * hidden because nothing showed this) can see why: the world cell each of Ad Astra's checks uses (the air check: the
 * block holding the eyes; the temperature tick: blockPosition(), the feet), the points of the entity that are mapped
 * into ships and the ship cells they land in, whether each cell has air or a livable temperature, Ad Astra's final
 * answers and where they come from (the world's own value, a bubble in the world, a ship bubble, Mars' depth warmth or
 * a breathable biome). Every number is asked the way Ad Astra asks it (PlanetHandler for one cell, the APIs with the
 * entity for the answers), so the report shows what the checks see, not a second opinion.
 */
public final class AirReport {
    private AirReport() {
    }

    public static List<String> describe(Entity e) {
        List<String> out = new ArrayList<>();
        if (!(e.m_9236_() instanceof ServerLevel level)) {
            out.add("air: " + e.m_7755_().getString() + " is not in a server world");
            return out;
        }
        boolean worldAir = OxygenApi.API.hasOxygen(level);
        short worldTemp = TemperatureApi.API.getTemperature(level);
        LifeConfig.Atmosphere table = LifeConfig.atmosphere(level.m_46472_());
        out.add(String.format(Locale.ROOT, "air for %s %s at %.2f %.2f %.2f in %s: the world has %s, %d C (%s)",
                EntityType.m_20613_(e.m_6095_()), e.m_7755_().getString(), e.m_20185_(), e.m_20186_(), e.m_20189_(),
                level.m_46472_().m_135782_(), worldAir ? "air" : "no air", worldTemp,
                table != null ? "atmosphere table" : "Ad Astra's planet record or default"));

        // the air check: Ad Astra's hasOxygen(entity) asks the block holding the eyes
        BlockPos eyeCell = BlockPos.m_274561_(e.m_20185_(), e.m_20188_(), e.m_20189_());
        boolean eyeWorld = PlanetHandler.hasOxygen(level, eyeCell);
        List<BlockPos> eyeShips = shipCells(level, e, eyeCell);
        StringBuilder shipAir = new StringBuilder();
        BlockPos airFrom = null;
        for (BlockPos p : eyeShips) {
            boolean air = PlanetHandler.hasOxygen(level, p);
            shipAir.append(shipAir.length() == 0 ? "" : ", ").append(cell(level, p)).append(air ? " air" : " no air");
            if (air && airFrom == null) {
                airFrom = p;
            }
        }
        boolean air = OxygenApi.API.hasOxygen(e);
        String airSource = !air ? "no bubble, gear or breathable air here" : worldAir ? "the world's air"
                : eyeWorld ? (Underground.breathable(level, eyeCell) ? "breathable biome" : "bubble in the world")
                : airFrom != null ? "ship bubble at " + cell(level, airFrom) : "a mod's gear or event";
        out.add(String.format(Locale.ROOT, "air check: eyes in world cell %s (%s), mapped %s, ship cells [%s] -> %s (%s)",
                xyz(eyeCell), eyeWorld ? "air" : "no air", points(e, eyeCell), shipAir, air ? "air" : "no air", airSource));

        // the temperature tick: Ad Astra's isHot/isCold ask blockPosition() (the feet) with the entity checked
        BlockPos feetCell = e.m_20183_();
        short feetWorld = PlanetHandler.getTemperature(level, feetCell);
        List<BlockPos> feetShips = shipCells(level, e, feetCell);
        StringBuilder shipTemp = new StringBuilder();
        BlockPos warmFrom = null;
        for (BlockPos p : feetShips) {
            short t = PlanetHandler.getTemperature(level, p);
            shipTemp.append(shipTemp.length() == 0 ? "" : ", ").append(cell(level, p)).append(' ').append(t).append(" C");
            if (warmFrom == null && t >= -50 && t <= 70) {
                warmFrom = p;
            }
        }
        short tick;
        ShipSpace.enter(e);
        try {
            tick = PlanetHandler.getTemperature(level, feetCell);
        } finally {
            ShipSpace.exit();
        }
        boolean livable = tick >= -50 && tick <= 70;
        String tempSource = feetWorld == tick ? (tick == worldTemp ? "the world's temperature"
                : Underground.warmLevel(level) ? "depth warmth" : "bubble or regulator in the world")
                : warmFrom != null ? "ship bubble at " + cell(level, warmFrom) : "ship cells";
        out.add(String.format(Locale.ROOT, "temperature tick: feet in world cell %s (%d C), mapped %s, ship cells [%s] -> %d C, %s (%s)",
                xyz(feetCell), feetWorld, points(e, feetCell), shipTemp, tick, livable ? "livable" : tick < -50 ? "freezing" : "burning",
                tempSource));

        boolean bubble = air && !worldAir && !"breathable biome".equals(airSource) && !"a mod's gear or event".equals(airSource);
        String suit = e instanceof LivingEntity living && SpaceSuitItem.hasFullSet(living)
                ? "full suit, " + SpaceSuitItem.getOxygenAmount(living) + " mB oxygen" : "no full suit";
        String grace = e instanceof ServerPlayer p && Grace.ticksLeft(p) > 0 ? ", respawn grace " + (Grace.ticksLeft(p) + 19) / 20 + " s" : "";
        out.add(String.format(Locale.ROOT, "bubble: %s; temperature %d C from %s; %s%s", bubble ? "yes" : "no", tick, tempSource, suit, grace));
        return out;
    }

    /** The ship cells Ad Astra's entity checks look at for this world cell (ShipBubbleMixin's own lookup). */
    private static List<BlockPos> shipCells(ServerLevel level, Entity e, BlockPos cell) {
        ShipSpace.enter(e);
        try {
            return ShipSpace.shipPositions(level, cell);
        } finally {
            ShipSpace.exit();
        }
    }

    private static String points(Entity e, BlockPos cell) {
        StringBuilder s = new StringBuilder();
        for (double[] c : ShipSpace.points(e, cell)) {
            s.append(s.length() == 0 ? "" : " + ").append(String.format(Locale.ROOT, "(%.2f %.2f %.2f)", c[0], c[1], c[2]));
        }
        return s.toString();
    }

    private static String cell(ServerLevel level, BlockPos p) {
        Ship ship = VSGameUtilsKt.getShipManagingPos(level, p);
        return (ship == null ? "" : "ship " + ship.getId() + " ") + xyz(p);
    }

    private static String xyz(BlockPos p) {
        return p.m_123341_() + " " + p.m_123342_() + " " + p.m_123343_();
    }
}
