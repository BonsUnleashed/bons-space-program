package bons.spaceprogram.species7;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;

/**
 * One sky leviathan per grid cell (256 x 256 blocks by default) near players on Saturn and Neptune, kept by this saved
 * grid and never by the mob cap (A13 c). Per world: cell -> the leviathan's UUID and where it was last seen.
 * <ul>
 *   <li>Every 100 ticks, for each player: the player's cell and the eight around it. An empty cell whose centre column
 *       is loaded and within 192 blocks of the player gets a leviathan at the cell's centre, in the band between the
 *       decks (y 132-184); the cell records it at once, so two players never place two.</li>
 *   <li>A recorded leviathan that is loaded is seen (its place is noted). One that is not loaded while the chunk of
 *       its last place is loaded for 600 ticks is counted as gone (a /kill, a removed chunk) and its cell freed; its
 *       death frees the cell at once. A leviathan that wanders off stays its cell's own (it steers back home).</li>
 *   <li>Saved with the world (data/bons_space_program_leviathans.dat in the dimension folder): a reload keeps every
 *       record; the entities themselves are saved in their chunks as persistent mobs.</li>
 * </ul>
 * Cost: per world with a leviathan list, every 5 s, nine map lookups and at most nine entity lookups per player.
 */
public final class LeviathanGrid extends SavedData {
    static final Set<String> WORLDS = Set.of("cosmos:saturn_lands", "cosmos:neptune_lands");
    private static final String NAME = "bons_space_program_leviathans";
    private final Map<Long, Entry> cells = new HashMap<>();

    private static final class Entry {
        UUID id;
        double x, y, z;
        long missingSince = -1;
    }

    public static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    public static LeviathanGrid get(ServerLevel level) {
        return level.m_8895_().m_164861_(LeviathanGrid::load, LeviathanGrid::new, NAME);   // getDataStorage().computeIfAbsent
    }

    private static LeviathanGrid load(CompoundTag tag) {
        LeviathanGrid grid = new LeviathanGrid();
        ListTag list = tag.m_128437_("cells", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.m_128728_(i);
            if (!c.m_128441_("idM")) {
                continue;
            }
            Entry e = new Entry();
            e.id = new UUID(c.m_128454_("idM"), c.m_128454_("idL"));
            e.x = c.m_128459_("x");
            e.y = c.m_128459_("y");
            e.z = c.m_128459_("z");
            grid.cells.put(c.m_128454_("cell"), e);
        }
        return grid;
    }

    @Override
    public CompoundTag m_7176_(CompoundTag tag) {                                       // save
        ListTag list = new ListTag();
        for (Map.Entry<Long, Entry> me : this.cells.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.m_128356_("cell", me.getKey());
            c.m_128356_("idM", me.getValue().id.getMostSignificantBits());
            c.m_128356_("idL", me.getValue().id.getLeastSignificantBits());
            c.m_128347_("x", me.getValue().x);
            c.m_128347_("y", me.getValue().y);
            c.m_128347_("z", me.getValue().z);
            list.add(c);
        }
        tag.m_128365_("cells", list);
        return tag;
    }

    /** Number of cells holding a leviathan (the rig reads it). */
    public int size() {
        return this.cells.size();
    }

    /** The recorded leviathan of a cell, or null. */
    public UUID holder(int cx, int cz) {
        Entry e = this.cells.get(key(cx, cz));
        return e == null ? null : e.id;
    }

    void release(long cell, UUID id) {
        Entry e = this.cells.get(cell);
        if (e != null && e.id.equals(id)) {
            this.cells.remove(cell);
            this.m_77762_();                                                            // setDirty
        }
    }

    /**
     * A leviathan checks its cell now and then (SkyLeviathan, every 200 ticks): false when another living leviathan holds
     * the cell's record and is loaded (this one is a duplicate: it leaves); an empty record is claimed; its own record
     * notes where it is.
     */
    boolean claim(ServerLevel level, SkyLeviathan l) {
        long k = l.cellKey();
        Entry e = this.cells.get(k);
        if (e != null && !e.id.equals(l.m_20148_())) {
            Entity holder = level.m_8791_(e.id);
            if (holder != null && holder.m_6084_()) {
                return false;
            }
            e.id = l.m_20148_();                                                        // the record's holder is gone: take it
        }
        if (e == null) {
            e = new Entry();
            e.id = l.m_20148_();
            this.cells.put(k, e);
        }
        e.x = l.m_20185_();
        e.y = l.m_20186_();
        e.z = l.m_20189_();
        e.missingSince = -1;
        this.m_77762_();
        return true;
    }

    /** True when the chunks within 32 blocks of a place are all loaded (only then can a missing leviathan be told). */
    private static boolean around(ServerLevel level, double x, double y, double z) {
        for (int dx = -32; dx <= 32; dx += 32) {
            for (int dz = -32; dz <= 32; dz += 32) {
                if (!level.m_46749_(BlockPos.m_274561_(x + dx, y, z + dz))) {
                    return false;
                }
            }
        }
        return true;
    }

    static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.m_46467_() % 100L != 0L) {
            return;
        }
        if (!WORLDS.contains(level.m_46472_().m_135782_().toString()) || level.m_6907_().isEmpty()) {
            return;
        }
        LeviathanGrid grid = get(level);
        int cell = Species7Config.leviathanCell();
        long now = level.m_46467_();
        for (ServerPlayer player : level.m_6907_()) {
            int pcx = Math.floorDiv((int) Math.floor(player.m_20185_()), cell);
            int pcz = Math.floorDiv((int) Math.floor(player.m_20189_()), cell);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    grid.visit(level, player, pcx + dx, pcz + dz, cell, now);
                }
            }
        }
    }

    private void visit(ServerLevel level, ServerPlayer player, int cx, int cz, int cell, long now) {
        long k = key(cx, cz);
        Entry e = this.cells.get(k);
        if (e != null) {
            Entity found = level.m_8791_(e.id);                                         // getEntity(UUID)
            if (found != null && found.m_6084_()) {
                e.x = found.m_20185_();
                e.y = found.m_20186_();
                e.z = found.m_20189_();
                e.missingSince = -1;
                this.m_77762_();
                return;
            }
            if (around(level, e.x, e.y, e.z)) {                                         // its last place and 32 blocks round are loaded
                if (e.missingSince < 0) {
                    e.missingSince = now;
                } else if (now - e.missingSince >= 600) {
                    this.cells.remove(k);
                    this.m_77762_();
                }
            } else {
                e.missingSince = -1;
            }
            return;
        }
        if (!Species7Config.leviathans()) {
            return;
        }
        double x = cx * (double) cell + cell / 2.0, z = cz * (double) cell + cell / 2.0;
        double band = (SkyLeviathan.BAND_LOW + SkyLeviathan.BAND_HIGH) / 2.0;
        BlockPos at = BlockPos.m_274561_(x, band, z);
        if (!level.m_46749_(at) || player.m_20275_(x, player.m_20186_(), z) > 192.0 * 192.0) {
            return;
        }
        SkyLeviathan l = Species7.SKY_LEVIATHAN.get().m_20615_(level);                  // create
        if (l == null) {
            return;
        }
        float yaw = (float) Math.floorMod(key(cx, cz) * 31L, 360L);
        l.m_7678_(x, band, z, yaw, 0F);                                                // moveTo(x, y, z, yaw, pitch)
        l.home(cx, cz, level.m_7328_());
        if (level.m_7967_(l)) {                                                          // addFreshEntity
            Entry n = new Entry();
            n.id = l.m_20148_();
            n.x = x;
            n.y = band;
            n.z = z;
            this.cells.put(k, n);
            this.m_77762_();
        }
    }
}
