package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.valkyrienskies.core.api.world.LevelYRange;

/**
 * The height range Valkyrien Skies is told for a Cosmic Horizons world (mixin.VsYRangeMixin; SHIPS-05, 2.1.0).
 *
 * <p>What Valkyrien Skies 2.4.11 does with the range (javap of its jar): (1) every dimension gets one static ground body
 * whose voxel collision shape spans exactly minY..maxY (vs-core's physics world setup builds VSVoxelCollisionShapeData
 * from (MIN_INT, minY, MIN_INT) to (MAX_INT, maxY, MAX_INT)), so terrain outside the range never collides with ships;
 * (2) a new ship's blocks are placed at the middle of the range in its shipyard claim (ChunkClaimImpl
 * .getCenterBlockCoordinates uses LevelYRange.getCenter = (minY + maxY + 1) / 2), and every world a ship later flies to
 * must hold that height; (3) each ship's own collision region spans the range (ChunkClaim.getTotalVoxelRegion), and a
 * ship counts as fully loaded only once a terrain update arrived for every section of the range in its active chunks
 * (vs-core waits on a section set built from minY >> 4 .. maxY >> 4, while MixinServerLevel sends one update per REAL
 * section of a chunk), so the range must never reach beyond the world's real build height.
 *
 * <p>2.6.11 (space sweep 6 F1): this pack's overworld is -64..735 (Tectonic max_y 736), so Valkyrien Skies puts ships
 * built on Earth at shipyard y 336 (the overworld is not a Cosmic Horizons world: Valkyrien Skies' own range, its real
 * build height). Every planet ended at y 319, and Valkyrien Skies' dimension transfer copies shipyard chunks with
 * ChunkSerializer, which drops the sections a world does not have: a ship assembled on Earth kept only its blocks below
 * y 320 on any planet (the rig: 19 of 70, a small ship nothing). Now the planets have the overworld's build top
 * (data/cosmos/dimension_type, terrain unchanged: their noise settings keep their own height), and:
 * <ul>
 *   <li>a world up to REAL_UP_TO blocks tall gets its real build height (the planets -64..735, shipyard middle 336 like
 *       Earth's; Mars -192..735 with the Martian Hollows, middle 272);</li>
 *   <li>a taller world (the star systems, -496..1503) gets the largest part of its build height whose middle is the
 *       overworld's: -496..1167 in this pack, so ships built in space sit where ships built on Earth do (the star
 *       systems' own middle, 504, would put a 500-block ship above every planet's top) and stations at y 500
 *       collide. 2.1.0 to 2.6.10 used the old overworld middle 128 here (-496..751).</li>
 * </ul>
 * Ships built before keep their shipyard heights (128 on planets and in space, 288 for ship 2126, 64 on Mars): all of
 * them lie inside every world's range. ShipFit refuses a jump whose ship would still lose blocks.
 * vs_real_height_range = false brings back Starlance's -64..319.
 *
 * <p>2.6.17 (bug sweep B3, numbers only; the rule above is unchanged): since 2026-11-20 this pack's overworld is -64..831
 * (Tectonic max_y 832), so ships built on Earth sit at shipyard y 384 and the star systems get -496..1263; the planets stay
 * -64..735, which holds every ship built at 384 up to about 700 blocks tall (ShipFit refuses taller ones).
 */
public final class VsHeight {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** The middle of a vanilla overworld (-64..319): used when the overworld's dimension type cannot be read. */
    private static final int DEFAULT_CENTRE = 128;
    /** Worlds up to this tall get their real build height (2.6.11: 1024, the planets are 800 tall and Mars 928; was 512). */
    private static final int REAL_UP_TO = 1024;
    /**
     * The answer per world and build height, fixed for the session: Valkyrien Skies registers a dimension's range once,
     * and every later caller (its assembler, our platform key) must get that same range even if the config is reloaded.
     */
    private static final Map<String, LevelYRange> FIXED = new ConcurrentHashMap<>();

    private VsHeight() {
    }

    /** The range Valkyrien Skies gets for a Cosmic Horizons world. */
    public static LevelYRange of(Level level) {
        int min = level.m_141937_();
        int max = level.m_151558_() - 1;
        return FIXED.computeIfAbsent(level.m_46472_().m_135782_() + "|" + min + "|" + max, k -> compute(level, min, max));
    }

    /**
     * 2.6.11: where Valkyrien Skies puts the blocks of a ship built on Earth: the middle of the overworld's build height,
     * read from the overworld's dimension type (the server and every client have the same one; Tectonic's height lives
     * in it), DEFAULT_CENTRE when it cannot be read.
     */
    public static int earthCentre(Level level) {
        try {
            DimensionType overworld = level.m_9598_().m_6632_(Registries.f_256787_)
                    .map(r -> r.m_6246_(BuiltinDimensionTypes.f_223538_)).orElse(null);
            if (overworld != null && overworld.f_156648_() > 0) {
                // (min + max + 1) / 2 with max = min + height - 1
                return overworld.f_156647_() + overworld.f_156648_() / 2;
            }
        } catch (RuntimeException e) {
            LOG.warn("Bons Space Program [ships]: the overworld's height could not be read; ships built in space sit at y {}", DEFAULT_CENTRE, e);
        }
        return DEFAULT_CENTRE;
    }

    private static LevelYRange compute(Level level, int min, int max) {
        if (!ShipsConfig.on(ShipsConfig.VS_REAL_HEIGHT_RANGE)) {
            return new LevelYRange(-64, 319);
        }
        int centre = earthCentre(level);
        int lo = min;
        int hi = max;
        if ((min + max + 1) / 2 != centre && max - min + 1 > REAL_UP_TO) {
            // the largest part of min..max whose middle stays centre: (lo + hi + 1) / 2 == centre when lo + hi = 2 x centre - 1
            lo = Math.max(min, 2 * centre - 1 - max);
            hi = 2 * centre - 1 - lo;
            if (hi > max || lo > hi) {
                lo = min;
                hi = max;
            }
        }
        if (lo != -64 || hi != 319) {
            LOG.info("Bons Space Program [ships]: Valkyrien Skies gets {} as y {}..{} (build height {}..{}, shipyard middle {})",
                    level.m_46472_().m_135782_(), lo, hi, min, max, (lo + hi + 1) / 2);
        }
        return new LevelYRange(lo, hi);
    }
}
