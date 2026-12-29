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
 * <p>2.6.1 (C8, the owner 2026-10-26): the nuclear thruster (one block, 300 kN) and the heavy nuclear thruster
 * (3 x 3 x 3, 30 MN, a multiblock that acts as one unit) run on Mekanism steam from a fission reactor's coolant port and
 * give every mB back as water (200 and 20,000 mB/t at full signal; a full fuel assembly makes 20,000 mB/t of steam).
 *
 * <p>2.6.2 (the owner 2026-10-28, "Only remove the thrusters from Bons space program that only run on electricity"): the
 * thruster (120 kN on 512 FE/t, Starlance's first block) and C8's large and heavy thrusters are gone, and with the
 * thruster its thruster_fuel_consume_rates parser; worlds that held them load quietly (RemovedThrusters). Nothing stores
 * a kind's ordinal (the block says which kind it is), so the remaining kinds may renumber.
 */
public enum ThrusterKind {
    AIR("air_thruster", 1, 0.0, 0, 0.0),
    POWERFUL("powerful_thruster", 2, 8.0, 5, 0.3),
    CREATIVE("creative_thruster", 0, 0.0, 0, 0.0),
    NUCLEAR("nuclear_thruster", 0, 10.0, 3, 0.2, 1, true),
    HEAVY_NUCLEAR("heavy_nuclear_thruster", 0, 32.0, 9, 0.8, 3, true);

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

    /** Steam per tick per block at full power (mB; 0 for every thruster that does not run on steam). */
    public int steamRate() {
        return switch (this) {
            case NUCLEAR -> ShipsConfig.get(ShipsConfig.NUCLEAR_THRUSTER_STEAM);
            case HEAVY_NUCLEAR -> ShipsConfig.get(ShipsConfig.HEAVY_NUCLEAR_THRUSTER_STEAM);
            default -> 0;
        };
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
            case NUCLEAR -> ShipsConfig.get(ShipsConfig.NUCLEAR_THRUSTER_STRENGTH);
            case HEAVY_NUCLEAR -> ShipsConfig.get(ShipsConfig.HEAVY_NUCLEAR_THRUSTER_STRENGTH);
        };
    }

    /** FE per tick per block at full power. */
    public int energyRate() {
        return switch (this) {
            case AIR -> ShipsConfig.get(ShipsConfig.AIR_THRUSTER_ENERGY);
            case POWERFUL -> ShipsConfig.get(ShipsConfig.POWERFUL_THRUSTER_ENERGY);
            case CREATIVE, NUCLEAR, HEAVY_NUCLEAR -> 0;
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
            case AIR -> slot == 0 && fluid == Fluids.f_76193_;
            case POWERFUL -> slot == 0 ? fluid.m_205067_(HYDROGEN) || fluid.m_205067_(METHANE)
                    : slot == 1 && (fluid.m_205067_(OXYGEN) || fluid.m_205067_(FLUORINE));
            case CREATIVE, NUCLEAR, HEAVY_NUCLEAR -> false;
        };
    }
}
