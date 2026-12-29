package bons.spaceprogram.worlds;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Whether this world's Gaia BH-1 already has its derelict observatory, and where (the Gaia level's
 * data/bons_space_program_gaia_observatory.dat). Written once when GaiaObservatory places it; "skipped" holds the reason
 * when no free spot was found (the next arrival tries again).
 *
 * <p>2.6.12 (space sweep 6 L3-05): written to disk the moment the observatory is placed (2.6.11 only marked it dirty for
 * the next autosave while the observatory's chunks were written much sooner: a crash in between built a second
 * observatory at the next arrival), and "Unconfirmed" until a clean stop has written the observatory's chunks too.
 */
final class ObservatoryRecord extends SavedData {
    static final String FILE = "bons_space_program_gaia_observatory";
    boolean placed;
    BlockPos origin = new BlockPos(0, 0, 0);
    Vec3i size = new Vec3i(0, 0, 0);
    BlockPos arrival = new BlockPos(0, 0, 0);
    String by = "";
    long tick;
    String skipped = "";
    /**
     * 2.6.12 (space sweep 6 L3-05): placed since the last clean stop (its chunks may not be on disk yet). Read as true at a
     * start = the run that placed it ended without a clean stop: {@link #fromDisk}, checked once its chunks are loaded.
     */
    boolean unconfirmed;
    /** Not saved: unconfirmed was read from the file (an earlier run), not set by a placement in this run. */
    boolean fromDisk;

    static ObservatoryRecord get(ServerLevel gaia) {
        return gaia.m_8895_().m_164861_(ObservatoryRecord::load, ObservatoryRecord::new, FILE);
    }

    static ObservatoryRecord load(CompoundTag tag) {
        ObservatoryRecord r = new ObservatoryRecord();
        r.placed = tag.m_128471_("Placed");
        r.origin = BlockPos.m_122022_(tag.m_128454_("Origin"));
        r.size = new Vec3i(tag.m_128451_("SizeX"), tag.m_128451_("SizeY"), tag.m_128451_("SizeZ"));
        r.arrival = BlockPos.m_122022_(tag.m_128454_("Arrival"));
        r.by = tag.m_128461_("By");
        r.tick = tag.m_128454_("Tick");
        r.skipped = tag.m_128461_("Skipped");
        r.unconfirmed = tag.m_128471_("Unconfirmed");
        r.fromDisk = r.unconfirmed;
        return r;
    }

    @Override
    public CompoundTag m_7176_(CompoundTag tag) {
        tag.m_128379_("Placed", placed);
        tag.m_128356_("Origin", origin.m_121878_());
        tag.m_128405_("SizeX", size.m_123341_());
        tag.m_128405_("SizeY", size.m_123342_());
        tag.m_128405_("SizeZ", size.m_123343_());
        tag.m_128356_("Arrival", arrival.m_121878_());
        tag.m_128359_("By", by);
        tag.m_128356_("Tick", tick);
        tag.m_128359_("Skipped", skipped);
        if (unconfirmed) {
            tag.m_128379_("Unconfirmed", true);
        }
        tag.m_128405_("Schema", 1);
        return tag;
    }

    void record(BlockPos origin, Vec3i size, BlockPos arrival, String by, long tick) {
        this.placed = true;
        this.origin = origin;
        this.size = size;
        this.arrival = arrival;
        this.by = by;
        this.tick = tick;
        this.skipped = "";
        this.unconfirmed = true;   // 2.6.12 (L3-05): until a clean stop has written its chunks
        this.fromDisk = false;
        m_77762_();
    }

    /** 2.13.0: the arrival point moved away (space size): the next arrival gets an observatory of its own; the old one stays. */
    void moveOn() {
        this.placed = false;
        this.unconfirmed = false;
        this.fromDisk = false;
        m_77762_();
    }

    void skip(String why) {
        this.skipped = why;
        m_77762_();
    }

    /** The position lies in the observatory's box grown by margin blocks on every side. */
    boolean contains(BlockPos p, int margin) {
        return placed && p.m_123341_() >= origin.m_123341_() - margin && p.m_123341_() < origin.m_123341_() + size.m_123341_() + margin
                && p.m_123342_() >= origin.m_123342_() - margin && p.m_123342_() < origin.m_123342_() + size.m_123342_() + margin
                && p.m_123343_() >= origin.m_123343_() - margin && p.m_123343_() < origin.m_123343_() + size.m_123343_() + margin;
    }
}
