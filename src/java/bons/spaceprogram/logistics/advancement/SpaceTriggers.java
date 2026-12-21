package bons.spaceprogram.logistics.advancement;

import bons.spaceprogram.logistics.Logistics;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.resources.ResourceLocation;

/** The Space Program tab's own triggers (registered once, in common setup on the main thread). */
public final class SpaceTriggers {
    /** A Cosmic Horizons warp (planet selector: travel to a planet, to coordinates, back to origin) that moved the player. */
    public static final SpaceTrigger COSMIC_WARP = new SpaceTrigger(id("cosmic_warp"));
    /** Bons Space Ships moved a ship the player is aboard: direction to_space / to_planet, dimension = where it goes. */
    public static final SpaceTrigger SHIP_TRAVEL = new SpaceTrigger(id("ship_travel"));
    /** Breathable air at the player while on a ship in an airless world. */
    public static final SpaceTrigger OXYGENATED_CABIN = new SpaceTrigger(id("oxygenated_cabin"));
    /** The player's gas scoop made fluid: fluid, gas, dimension. */
    public static final SpaceTrigger GAS_HARVEST = new SpaceTrigger(id("gas_harvest"));
    /** An Ad Astra rocket the player rides started its launch: efficient_fuel true/false, tier. */
    public static final SpaceTrigger ROCKET_LAUNCH = new SpaceTrigger(id("rocket_launch"));

    private static boolean registered;

    private SpaceTriggers() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Logistics.MOD_ID, path);
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        CriteriaTriggers.m_10595_(COSMIC_WARP);
        CriteriaTriggers.m_10595_(SHIP_TRAVEL);
        CriteriaTriggers.m_10595_(OXYGENATED_CABIN);
        CriteriaTriggers.m_10595_(GAS_HARVEST);
        CriteriaTriggers.m_10595_(ROCKET_LAUNCH);
    }
}
