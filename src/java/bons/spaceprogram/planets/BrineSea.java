package bons.spaceprogram.planets;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Space sweep 7, HO6 (2.6.18): the Brine Sea's fluid, chosen per column. Mars' Martian Hollows hold one sea under one
 * waterline in the brine province; the vents keep their lava.
 *
 * <p>Why code: the game builds one fluid picker per generator (NoiseBasedChunkGenerator.createFluidPicker): below
 * min(-54, sea level) it hands out lava, above it the settings' default fluid. Mars' sea level is -176 (lava under the
 * vents), so no noise-settings value can put water at y -166..-186; aquifers (the only per-area fluid levels) are off on
 * every planet and cost Mars 49 ms a chunk when tried. So the picker of a Mars noise chunk is wrapped here.
 *
 * <p>Where: water below {@link #WATERLINE} in every block whose four quart corners (the corners of its 4 x 4 noise cell)
 * all have a positive {@link #MASK} value; everywhere else the game's own picker. The mask (s7/ho6_sea = minus the
 * habitat noise) is named by Mars' noise router in its fluid_level_floodedness slot, which only aquifers read (they are
 * off): a world whose settings do not name it there, or that has aquifers, is never touched. The terrain
 * (tools/s7_brine_sea.py) puts a rock dyke on every quart corner whose 3 x 3 corner neighbourhood holds both signs, so
 * a cell with any corner outside the sea is rock to y -163 and water never lies beside open space or lava below the
 * waterline. The disabled aquifer schedules no fluid tick (shouldScheduleFluidUpdate = false), so the sea is still.
 */
public final class BrineSea implements Aquifer.FluidPicker {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** Water in every open block below this y: the sea's surface is at y -165.0 (tools/s7_brine_sea.py WATERLINE). */
    public static final int WATERLINE = -165;
    /** The density function a noise router names in its fluid_level_floodedness slot to have a Brine Sea. */
    static final ResourceLocation MASK = new ResourceLocation("bons_space_program", "s7/ho6_sea");
    private static final Aquifer.FluidStatus WATER = new Aquifer.FluidStatus(WATERLINE, Blocks.f_49990_.m_49966_());
    private static final AtomicBoolean SAID = new AtomicBoolean();
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    private final Aquifer.FluidPicker base;
    private final DensityFunction mask;
    private final int qx0, qz0, n;
    /**
     * Per quart corner of this noise chunk (n x n from qx0, qz0): mask > 0. Filled on the first question below the
     * waterline (a height query that stops at the surface, the usual single-column noise chunk, never asks), then
     * read-only; two threads filling it at once would only do the same work twice.
     */
    private volatile boolean[] corners;

    private BrineSea(Aquifer.FluidPicker base, DensityFunction mask, int qx0, int qz0, int n) {
        this.base = base;
        this.mask = mask;
        this.qx0 = qx0;
        this.qz0 = qz0;
        this.n = n;
    }

    private boolean[] table() {
        boolean[] t = corners;
        if (t == null) {
            t = new boolean[n * n];
            for (int i = 0; i < n; i++) {
                for (int k = 0; k < n; k++) {
                    t[i * n + k] = sample(qx0 + i, qz0 + k);
                }
            }
            corners = t;
        }
        return t;
    }

    /**
     * NoiseChunk's constructor (mixin.BrineSeaMixin): the fluid picker for this noise chunk, or null to keep the game's.
     * Null unless aquifers are off and the settings' fluid_level_floodedness slot names {@link #MASK}: on every other
     * world this is two field reads per noise chunk.
     *
     * @param firstX  first block x of the noise chunk (a chunk's min x, or a single column's cell)
     * @param span    its width in blocks (cells x cell width)
     */
    public static Aquifer.FluidPicker picker(NoiseGeneratorSettings settings, RandomState random, Aquifer.FluidPicker base,
                                            int firstX, int firstZ, int span, int cellWidth) {
        if (settings.m_158567_()) {
            return null;
        }
        if (!(settings.f_209353_().f_209379_() instanceof DensityFunctions.HolderHolder holder) || !holder.f_208636_().m_203373_(MASK)) {
            return null;
        }
        if (cellWidth != 4) {
            // the seal (a dyke on every corner whose 3 x 3 straddles the sea's edge) assumes 4-block noise cells
            if (WARNED.compareAndSet(false, true)) {
                LOG.warn("Bons Space Program: {} is named by a noise router with {}-block cells; the Brine Sea needs 4-block cells and stays dry",
                        MASK, cellWidth);
            }
            return null;
        }
        if (SAID.compareAndSet(false, true)) {
            LOG.info("Bons Space Program: Brine Sea on (water below y {} where {} is positive at all four corners of a column's noise cell)",
                    WATERLINE, MASK);
        }
        return new BrineSea(base, random.m_224578_().f_209379_(), firstX >> 2, firstZ >> 2, (span >> 2) + 1);
    }

    private boolean sample(int qx, int qz) {
        return mask.m_207386_(new DensityFunction.SinglePointContext(qx << 2, 0, qz << 2)) > 0.0;
    }

    private boolean wet(int qx, int qz) {
        int i = qx - qx0, k = qz - qz0;
        return i >= 0 && k >= 0 && i < n && k < n ? table()[i * n + k] : sample(qx, qz);
    }

    @Override
    public Aquifer.FluidStatus m_183538_(int x, int y, int z) {
        if (y < WATERLINE) {
            int qx = x >> 2, qz = z >> 2;
            if (wet(qx, qz) && wet(qx + 1, qz) && wet(qx, qz + 1) && wet(qx + 1, qz + 1)) {
                return WATER;
            }
        }
        return base.m_183538_(x, y, z);
    }
}
