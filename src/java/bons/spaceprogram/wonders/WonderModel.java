package bons.spaceprogram.wonders;

import bons.spaceprogram.BonsSpaceProgram;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The blocks of one wonder (2.11.0), read from data/bons_space_program/bons_space_program/wonder/&lt;id&gt;.nbt: a palette and,
 * per 16 x 16 tile, a run-length coded column of cells (y, then z, then x). Palette index 0 = leave the world as it is.
 * Written by projects/bsp_wonders_20261222/wonders/kit.py. Models are kept packed; a tile is unpacked when it is placed.
 */
final class WonderModel {
    /** One 16 x 16 tile; y0 > y1 never happens, an empty {@code cells} means the tile only carries the terrain slope. */
    record Tile(int x, int z, int y0, int y1, byte[] cells, List<CompoundTag> blockEntities, List<CompoundTag> entities) {
    }

    private static final WonderModel MISSING = new WonderModel();
    private static final Map<String, WonderModel> CACHE = new ConcurrentHashMap<>();

    final int width;
    final int height;
    final int depth;
    /** The model layer that lies level with the ground block, for wonders that stand on a planet. */
    final int ground;
    /** How far down below a footprint the terrain is filled up. */
    final int footing;
    /** Distance of every column (with a border of 16) from the footprint, or null for wonders that touch no terrain. */
    final byte[] skirt;
    private final Map<Long, Tile> tiles;
    /** The palette for each of the four rotations; index 0 is null. */
    private final BlockState[][] palette;

    private WonderModel() {
        this.width = this.height = this.depth = this.ground = this.footing = 0;
        this.skirt = null;
        this.tiles = Map.of();
        this.palette = new BlockState[4][1];
    }

    private WonderModel(CompoundTag root, String id) {
        ListTag size = root.m_128437_("size", 3);
        this.width = size.m_128763_(0);
        this.height = size.m_128763_(1);
        this.depth = size.m_128763_(2);
        this.ground = root.m_128451_("ground");
        this.footing = root.m_128451_("footing");
        this.skirt = root.m_128441_("skirt") ? root.m_128463_("skirt") : null;
        ListTag pal = root.m_128437_("palette", 10);
        this.palette = new BlockState[4][pal.size() + 1];
        List<String> unknown = new ArrayList<>();
        for (int i = 0; i < pal.size(); i++) {
            CompoundTag entry = pal.m_128728_(i);
            String name = entry.m_128461_("Name");
            BlockState state;
            if (BuiltInRegistries.f_256975_.m_7804_(new ResourceLocation(name))) {
                state = NbtUtils.m_247651_(BuiltInRegistries.f_256975_.m_255303_(), entry);
            } else {                                  // a block another mod no longer has: a hole, never a crash
                state = Blocks.f_50016_.m_49966_();
                unknown.add(name);
            }
            for (Rotation r : Rotation.values()) {
                this.palette[r.ordinal()][i + 1] = state.m_60717_(r);
            }
        }
        if (!unknown.isEmpty()) {
            BonsSpaceProgram.LOG.warn("Bons Space Program [wonders]: {} uses blocks this game does not have, left out: {}", id, unknown);
        }
        Map<Long, List<CompoundTag>> be = byTile(root.m_128437_("be", 10));
        Map<Long, List<CompoundTag>> ents = byTile(root.m_128437_("entities", 10));
        Map<Long, Tile> out = new HashMap<>();
        ListTag list = root.m_128437_("tiles", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.m_128728_(i);
            int x = t.m_128451_("x");
            int z = t.m_128451_("z");
            out.put(key(x, z), new Tile(x, z, t.m_128451_("y0"), t.m_128451_("y1"), t.m_128463_("d"),
                    be.getOrDefault(key(x, z), List.of()), ents.getOrDefault(key(x, z), List.of())));
        }
        this.tiles = Map.copyOf(out);
    }

    private static Map<Long, List<CompoundTag>> byTile(ListTag list) {
        Map<Long, List<CompoundTag>> out = new HashMap<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.m_128728_(i);
            int x = (int) Math.floor(t.m_128459_("x")) >> 4;
            int z = (int) Math.floor(t.m_128459_("z")) >> 4;
            out.computeIfAbsent(key(x, z), k -> new ArrayList<>()).add(t);
        }
        return out;
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    Tile tile(int x, int z) {
        return tiles.get(key(x, z));
    }

    BlockState state(Rotation rotation, int index) {
        return palette[rotation.ordinal()][index];
    }

    /** The tile's cells as palette indices, [(y - y0) * 256 + z * 16 + x]. */
    static short[] unpack(Tile tile) {
        short[] out = new short[(tile.y1() - tile.y0() + 1) * 256];
        byte[] in = tile.cells();
        int p = 0;
        int at = 0;
        while (p < in.length && at < out.length) {
            int run = 0;
            int value = 0;
            for (int shift = 0; ; shift += 7) {
                byte b = in[p++];
                run |= (b & 127) << shift;
                if (b >= 0) {
                    break;
                }
            }
            for (int shift = 0; ; shift += 7) {
                byte b = in[p++];
                value |= (b & 127) << shift;
                if (b >= 0) {
                    break;
                }
            }
            int end = Math.min(out.length, at + run);
            if (value != 0) {
                java.util.Arrays.fill(out, at, end, (short) value);
            }
            at = end;
        }
        return out;
    }

    boolean missing() {
        return this == MISSING;
    }

    static WonderModel of(ResourceManager manager, String id) {
        WonderModel m = CACHE.get(id);
        return m != null ? m : CACHE.computeIfAbsent(id, k -> load(manager, k));
    }

    /** The model if this game has read it already. */
    static WonderModel cached(String id) {
        return CACHE.get(id);
    }

    static void clear() {
        CACHE.clear();
    }

    private static WonderModel load(ResourceManager manager, String id) {
        ResourceLocation file = new ResourceLocation(BonsSpaceProgram.MOD_ID, BonsSpaceProgram.MOD_ID + "/wonder/" + id + ".nbt");
        Optional<Resource> resource = manager.m_213713_(file);
        if (resource.isPresent()) {
            try (InputStream in = resource.get().m_215507_()) {
                return new WonderModel(NbtIo.m_128939_(in), id);
            } catch (Exception e) {
                BonsSpaceProgram.LOG.error("Bons Space Program [wonders]: could not read {}: {}", file, e.toString());
            }
        } else {
            BonsSpaceProgram.LOG.error("Bons Space Program [wonders]: {} is missing, that wonder stays empty", file);
        }
        return MISSING;
    }
}
