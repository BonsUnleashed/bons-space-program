package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ShipsConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * The thrusters. Per block at full signal: air thruster 7.5 kN for 32 FE/t and water where the air is thin, powerful
 * thruster 450 kN burning 10 mB/t oxygen + 20 mB/t hydrogen, creative thruster 100-500 kN for nothing (this pack's
 * values; see ShipsConfig).
 *
 * <p>2.6.1 (C8, the owner 2026-10-26): the heavy nuclear thruster (3 x 3 x 3, 30 MN, a multiblock that acts as one unit) runs
 * on Mekanism steam from a fission reactor's coolant port and gives every mB back (20,000 mB/t at full signal; a full fuel
 * assembly makes 20,000 mB/t of steam).
 *
 * <p>2.6.2 (the owner 2026-10-28, "Only remove the thrusters from Bons space program that only run on electricity"): the
 * thruster (120 kN on 512 FE/t, Starlance's first block) and C8's large and heavy thrusters are gone, and with the
 * thruster its thruster_fuel_consume_rates parser; worlds that held them load quietly (RemovedThrusters). Nothing stores
 * a kind's ordinal (the block says which kind it is), so the remaining kinds may renumber.
 *
 * <p>2.15.0 (ND7, the owner 2026-12-27): the nuclear thruster has a tank for liquid oxygen. At full throttle it burns in the
 * hot steam behind the throat and the engine pushes half as hard again (Overdrive); without oxygen nothing changes. The
 * one-block nuclear thruster (300 kN) is gone, it had no room for the closed cycle's ports ("remove the small nuclear engine as
 * it does not have space for that"); RemovedThrusters lets worlds that held one load quietly.
 *
 * <p>2.17.0 (EN1, EN2, EN4, EN5, EN6, the owner 2026-12-27): the launch engine (300 kN on liquid fuel and oxygen, no titanium), the
 * jet engine (150 kN on the same fuels, in air only), the heavy rocket engine (3 x 3 x 3, 10 MN on the powerful thruster's
 * propellants), the solid booster (900 kN; once lit it burns until its casings are empty) and the four jets of the maneuvering
 * thruster, which is a block of its own (ships.engine) and only takes its numbers from here.
 */
public enum ThrusterKind {
    AIR("air_thruster", 1, 0.0, 0, 0.0),
    POWERFUL("powerful_thruster", 2, 8.0, 5, 0.3),
    CREATIVE("creative_thruster", 0, 0.0, 0, 0.0),
    HEAVY_NUCLEAR("heavy_nuclear_thruster", 1, 32.0, 9, 0.8, 3, true),
    LAUNCH("launch_engine", 2, 8.0, 5, 0.3),
    JET("jet_engine", 1, 5.0, 3, 0.25),
    SOLID("solid_booster", 0, 9.0, 6, 0.35),
    HEAVY_ROCKET("heavy_rocket_engine", 2, 24.0, 8, 0.6, 3, false),
    MANEUVERING("maneuvering_thruster", 1, 0.0, 0, 0.0);

    public static final TagKey<Fluid> HYDROGEN = TagKey.m_203882_(Registries.f_256808_, new ResourceLocation("bons_space_program", "liquid_hydrogen"));
    public static final TagKey<Fluid> OXYGEN = TagKey.m_203882_(Registries.f_256808_, new ResourceLocation("bons_space_program", "liquid_oxygen"));
    /** 2.12.0 (N4): the scooped gases as propellants, both denser than what they stand in for: half the volume a tick. */
    public static final TagKey<Fluid> METHANE = TagKey.m_203882_(Registries.f_256808_, new ResourceLocation("bons_space_program", "liquid_methane"));
    public static final TagKey<Fluid> FLUORINE = TagKey.m_203882_(Registries.f_256808_, new ResourceLocation("bons_space_program", "liquid_fluorine"));
    /** One block's share of each tank (Starlance: 10,000 mB per block of the group). */
    public static final int TANK_PER_BLOCK = 10_000;

    /** Peripheral and Lua name ("air_thruster", "powerful_thruster", ...). */
    public final String id;
    public final int tanks;
    /** Flame reach at full power (blocks), the most fire damage at the nozzle, the most push (blocks/tick per tick). */
    public final double flameReach;
    public final int flameDamage;
    public final double flamePush;
    /** Edge length in blocks (1 = one block; 3 = a multiblock run by its core block). */
    private final int size;
    /** Runs on Mekanism steam (and gives it back as water) instead of Forge Energy. */
    private final boolean steam;

    ThrusterKind(String id, int tanks, double flameReach, int flameDamage, double flamePush) {
        this(id, tanks, flameReach, flameDamage, flamePush, 1, false);
    }

    ThrusterKind(String id, int tanks, double flameReach, int flameDamage, double flamePush, int size, boolean steam) {
        this.id = id;
        this.tanks = tanks;
        this.flameReach = flameReach;
        this.flameDamage = flameDamage;
        this.flamePush = flamePush;
        this.size = size;
        this.steam = steam;
    }

    public boolean hasFlame() {
        return flameReach > 0.0;
    }

    public int size() {
        return size;
    }

    /** A multiblock (its core block runs it; the other blocks are ThrusterPartBlocks). */
    public boolean big() {
        return size > 1;
    }

    public boolean nuclear() {
        return steam;
    }

    /** 2.17.0: its nozzle glows with its heat (ND4), as the nuclear one's does. */
    public boolean glows() {
        return big();
    }

    /** 2.17.0: it takes its oxygen from the air. */
    public boolean needsAir() {
        return this == JET;
    }

    /** What reads and gives Forge Energy at its faces (2.17.0: the engines that never used any do not say so any more). */
    public boolean takesEnergy() {
        return this == AIR || this == POWERFUL || this == CREATIVE || this == MANEUVERING;
    }

    /** One thruster's share of each tank, mB (a heavy nuclear thruster: 40 seconds of Overdrive; the heavy rocket engine: 40 seconds at full power). */
    public int tankSize() {
        return switch (this) {
            case HEAVY_NUCLEAR -> 160_000;
            case HEAVY_ROCKET -> 16_000 * 20;
            case MANEUVERING -> 4_000;
            default -> TANK_PER_BLOCK;
        };
    }

    // ---- 2.17.0: what burns in it ---------------------------------------------------------------------------------------

    /** Fuel per tick at full power out of tank 0, mB, for a fuel of volume 1. */
    public int fuelRate() {
        return switch (this) {
            case POWERFUL -> 2 * ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL);
            case HEAVY_ROCKET -> 2 * ShipsConfig.get(ShipsConfig.HEAVY_ROCKET_ENGINE_OXYGEN);
            case LAUNCH -> ShipsConfig.get(ShipsConfig.LAUNCH_ENGINE_FUEL);
            case JET -> ShipsConfig.get(ShipsConfig.JET_ENGINE_FUEL);
            default -> 0;
        };
    }

    /** Oxygen (or fluorine) per tick at full power out of tank 1, mB. */
    public int oxygenRate() {
        return switch (this) {
            case POWERFUL -> ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_FUEL);
            case HEAVY_ROCKET -> ShipsConfig.get(ShipsConfig.HEAVY_ROCKET_ENGINE_OXYGEN);
            case LAUNCH -> ShipsConfig.get(ShipsConfig.LAUNCH_ENGINE_OXYGEN);
            default -> 0;
        };
    }

    /** It burns propellants from its tanks (and the settings do not make them free). */
    public boolean burns() {
        return fuelRate() > 0 || oxygenRate() > 0;
    }

    /** How much of {@code fluid} tank {@code slot} gives, against the plain propellant (1). */
    public double volume(int slot, Fluid fluid) {
        return slot == 0 && (this == LAUNCH || this == JET) ? LiquidFuel.factor(fluid) : volume(fluid);
    }

    /** 2.15.0 (ND7): liquid oxygen per tick in Overdrive (mB). */
    public int overdriveRate() {
        return this == HEAVY_NUCLEAR ? ShipsConfig.get(ShipsConfig.HEAVY_NUCLEAR_OVERDRIVE_OXYGEN) : 0;
    }

    /** How hard Overdrive pushes against full throttle (1.5 = half as hard again). */
    public static double overdrivePush() {
        return ShipsConfig.get(ShipsConfig.NUCLEAR_OVERDRIVE_PUSH);
    }

    /** Steam per tick at full power (mB; 0 for every thruster that does not run on steam). */
    public int steamRate() {
        return this == HEAVY_NUCLEAR ? ShipsConfig.get(ShipsConfig.HEAVY_NUCLEAR_THRUSTER_STEAM) : 0;
    }

    /** Each block's steam store, and the water it can hold before venting: one second at full power. */
    public long steamBuffer() {
        return 20L * steamRate();
    }

    /** Thrust per block at full power (newtons) before ship scale; creative: its own setting. */
    public double strength() {
        return switch (this) {
            case AIR -> ShipsConfig.get(ShipsConfig.AIR_THRUSTER_STRENGTH);
            case POWERFUL -> ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_STRENGTH);
            case CREATIVE -> 0.0;
            case HEAVY_NUCLEAR -> ShipsConfig.get(ShipsConfig.HEAVY_NUCLEAR_THRUSTER_STRENGTH);
            case LAUNCH -> ShipsConfig.get(ShipsConfig.LAUNCH_ENGINE_STRENGTH);
            case JET -> ShipsConfig.get(ShipsConfig.JET_ENGINE_STRENGTH);
            case SOLID -> ShipsConfig.get(ShipsConfig.SOLID_BOOSTER_STRENGTH);
            case HEAVY_ROCKET -> ShipsConfig.get(ShipsConfig.HEAVY_ROCKET_ENGINE_STRENGTH);
            case MANEUVERING -> ShipsConfig.get(ShipsConfig.MANEUVERING_THRUSTER_STRENGTH);
        };
    }

    /** FE per tick per block at full power. */
    public int energyRate() {
        return switch (this) {
            case AIR -> ShipsConfig.get(ShipsConfig.AIR_THRUSTER_ENERGY);
            case POWERFUL -> ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_ENERGY);
            case MANEUVERING -> ShipsConfig.get(ShipsConfig.MANEUVERING_THRUSTER_ENERGY);
            case CREATIVE, HEAVY_NUCLEAR, LAUNCH, JET, SOLID, HEAVY_ROCKET -> 0;
        };
    }

    /** 2.12.0 (N4): how much of this propellant a powerful thruster burns, against hydrogen or oxygen (1). */
    public static double volume(Fluid fluid) {
        return fluid.m_205067_(METHANE) || fluid.m_205067_(FLUORINE) ? 0.5 : 1.0;
    }

    /** Whether tank {@code slot} takes {@code fluid}. */
    public boolean accepts(int slot, Fluid fluid) {
        if (fluid == null || fluid == Fluids.f_76191_) {
            return false;
        }
        return switch (this) {
            case AIR, MANEUVERING -> slot == 0 && fluid == Fluids.f_76193_;
            case LAUNCH -> slot == 0 ? LiquidFuel.factor(fluid) > 0.0 : slot == 1 && (fluid.m_205067_(OXYGEN) || fluid.m_205067_(FLUORINE));
            case JET -> slot == 0 && LiquidFuel.factor(fluid) > 0.0;
            case POWERFUL, HEAVY_ROCKET -> slot == 0 ? fluid.m_205067_(HYDROGEN) || fluid.m_205067_(METHANE)
                    : slot == 1 && (fluid.m_205067_(OXYGEN) || fluid.m_205067_(FLUORINE));
            case HEAVY_NUCLEAR -> slot == 0 && fluid.m_205067_(OXYGEN) && ShipsConfig.on(ShipsConfig.NUCLEAR_OVERDRIVE);
            case CREATIVE, SOLID -> false;
        };
    }
}
