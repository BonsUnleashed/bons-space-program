package bons.spaceprogram.worlds;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.6.12 (space sweep 6 L3-02, L3-03, L3-05): what the havens and the Gaia observatory need to keep their records and their
 * blocks consistent.
 * <ul>
 * <li><b>Parts</b>: a template's box cut into its chunk columns. A part counts as missing when fewer than a tenth
 * ({@link #MISSING_SHARE}) of the template's non-air blocks in it are in the world (a regenerated chunk, a chunk a hard
 * crash never wrote); a part that is there is never placed again, so nothing stored in it is reset.</li>
 * <li><b>Placement</b> of a whole template or of one part: with the template's own block shapes (knownShape, as world
 * generation places jigsaw pieces) and, for a part, a bounding box of that part. Without knownShape the shape pass read
 * and rewrote blocks one outside the placed ones: at a chunk edge that loaded or generated the next chunk on the server
 * thread (L3-03), and a part placement would have touched the parts beside it.</li>
 * <li><b>One record to disk</b>: DimensionDataStorage.save() writes every dirty file of the dimension (Ad Astra's planet
 * data is always dirty) on the server thread; a record that must be on disk now writes only its own file.</li>
 * </ul>
 * Server thread only. Reads only blocks of chunks the caller has checked are loaded.
 */
public final class SiteParts {
    /** A part with fewer than this share of its template blocks in place is missing. */
    public static final double MISSING_SHARE = 0.1;

    /** A template's non-air blocks: template-relative positions (BlockPos longs) and blocks. */
    private record Cells(long[] pos, Block[] block) {
    }

    private static final Map<StructureTemplate, Cells> CELLS = new WeakHashMap<>();

    private SiteParts() {
    }

    private static Cells cells(StructureTemplate template) {
        synchronized (CELLS) {
            Cells c = CELLS.get(template);
            if (c != null) {
                return c;
            }
            // the template's own saved form (StructureTemplate keeps its block list private): palette + blocks
            CompoundTag nbt = template.m_74618_(new CompoundTag());
            ListTag palette = nbt.m_128425_("palette", 9) ? nbt.m_128437_("palette", 10)
                    : nbt.m_128425_("palettes", 9) && !nbt.m_128437_("palettes", 9).isEmpty() ? nbt.m_128437_("palettes", 9).m_128744_(0)
                    : new ListTag();
            ListTag blocks = nbt.m_128437_("blocks", 10);
            List<Long> pos = new ArrayList<>(blocks.size());
            List<Block> kind = new ArrayList<>(blocks.size());
            for (int i = 0; i < blocks.size(); i++) {
                CompoundTag b = blocks.m_128728_(i);
                int state = b.m_128451_("state");
                if (state < 0 || state >= palette.size()) {
                    continue;
                }
                ResourceLocation name = ResourceLocation.m_135820_(palette.m_128728_(state).m_128461_("Name"));
                Block block = name == null ? null : ForgeRegistries.BLOCKS.getValue(name);
                if (block == null || block == Blocks.f_50016_ || block == Blocks.f_50627_ || block == Blocks.f_50626_
                        || block == Blocks.f_50454_) {
                    continue;   // air, cave air, void air, structure void: nothing to find in the world
                }
                ListTag p = b.m_128437_("pos", 3);
                if (p.size() != 3) {
                    continue;
                }
                pos.add(BlockPos.m_121882_(p.m_128763_(0), p.m_128763_(1), p.m_128763_(2)));
                kind.add(block);
            }
            long[] packed = new long[pos.size()];
            for (int i = 0; i < packed.length; i++) {
                packed[i] = pos.get(i);
            }
            c = new Cells(packed, kind.toArray(new Block[0]));
            CELLS.put(template, c);
            return c;
        }
    }

    /** The template's box at origin, rotated as it is placed (no mirror, pivot 0 0 0). */
    public static BoundingBox box(StructureTemplate template, BlockPos origin, Rotation rotation) {
        return template.m_74598_(origin, rotation, BlockPos.f_121853_, Mirror.NONE);
    }

    /** The box cut into its chunk columns (every part of a placement). */
    public static List<BoundingBox> parts(BoundingBox box) {
        List<BoundingBox> out = new ArrayList<>();
        for (int cx = box.m_162395_() >> 4; cx <= box.m_162399_() >> 4; cx++) {
            for (int cz = box.m_162398_() >> 4; cz <= box.m_162401_() >> 4; cz++) {
                out.add(part(box, cx, cz));
            }
        }
        return out;
    }

    /** The part of the box in chunk cx cz (the box itself when it lies inside that chunk). */
    public static BoundingBox part(BoundingBox box, int cx, int cz) {
        return new BoundingBox(Math.max(box.m_162395_(), cx << 4), box.m_162396_(), Math.max(box.m_162398_(), cz << 4),
                Math.min(box.m_162399_(), (cx << 4) + 15), box.m_162400_(), Math.min(box.m_162401_(), (cz << 4) + 15));
    }

    /** Every chunk of the box is loaded and full (getChunkNow: never loads, never adds a ticket). */
    public static boolean loaded(ServerLevel level, BoundingBox box) {
        for (int cx = box.m_162395_() >> 4; cx <= box.m_162399_() >> 4; cx++) {
            for (int cz = box.m_162398_() >> 4; cz <= box.m_162401_() >> 4; cz++) {
                if (level.m_7726_().m_7131_(cx, cz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /** {present, total}: the template's non-air blocks inside area (null = the whole template) and how many are there. */
    public static int[] count(ServerLevel level, StructureTemplate template, BlockPos origin, Rotation rotation, BoundingBox area) {
        Cells c = cells(template);
        int present = 0;
        int total = 0;
        for (int i = 0; i < c.pos().length; i++) {
            BlockPos at = StructureTemplate.m_74593_(BlockPos.m_122022_(c.pos()[i]), Mirror.NONE, rotation, BlockPos.f_121853_).m_121955_(origin);
            if (area != null && !area.m_71051_(at)) {
                continue;
            }
            total++;
            if (level.m_8055_(at).m_60713_(c.block()[i])) {
                present++;
            }
        }
        return new int[] {present, total};
    }

    /** The share of the template's blocks inside area that are in place (1 when the area holds none of them). */
    public static double share(ServerLevel level, StructureTemplate template, BlockPos origin, Rotation rotation, BoundingBox area) {
        int[] n = count(level, template, origin, rotation, area);
        return n[1] == 0 ? 1.0 : (double) n[0] / n[1];
    }

    /** The parts of the placement whose blocks are missing (see MISSING); the box's chunks must be loaded. */
    public static List<BoundingBox> missing(ServerLevel level, StructureTemplate template, BlockPos origin, Rotation rotation) {
        List<BoundingBox> out = new ArrayList<>();
        for (BoundingBox part : parts(box(template, origin, rotation))) {
            if (share(level, template, origin, rotation, part) < MISSING_SHARE) {
                out.add(part);
            }
        }
        return out;
    }

    /**
     * Places the template (area null) or the part of it inside area, with its own block shapes and block updates off
     * (flags 2: clients are told, neighbours are not updated), the way the havens were placed before, now without the
     * shape pass. Template entities are added only inside area (StructureTemplate's own check).
     */
    public static boolean place(ServerLevel level, StructureTemplate template, BlockPos origin, Rotation rotation, BoundingBox area) {
        return place(level, template, origin, rotation, area, true);
    }

    /**
     * 2.6.17 (bug sweep C3): {@code entities} false places the blocks only. A "verify" after a hard crash puts back the parts
     * whose BLOCKS never reached the disk; their entities (the rover, the armour stand) had, through the autosave's entity
     * pass, so placing them again doubled them.
     */
    public static boolean place(ServerLevel level, StructureTemplate template, BlockPos origin, Rotation rotation, BoundingBox area,
                                boolean entities) {
        StructurePlaceSettings settings = new StructurePlaceSettings().m_74379_(rotation).m_74402_(true);
        if (area != null) {
            settings.m_74381_(area);
        }
        if (!entities) {
            settings.m_74392_(true);
        }
        return template.m_230328_(level, origin, origin, settings, level.f_46441_, 2);
    }

    /**
     * L3-05 (c): writes only this record's file of the level's data folder (the file DimensionDataStorage itself writes:
     * the dimension's folder, data/, name.dat), now.
     */
    public static void saveNow(ServerLevel level, SavedData data, String name) {
        data.m_77762_();
        File file = DimensionType.m_196975_(level.m_46472_(), level.m_7654_().m_129843_(LevelResource.f_78182_)).normalize()
                .resolve("data").resolve(name + ".dat").toFile();
        File dir = file.getParentFile();
        if (dir != null && !dir.isDirectory()) {
            dir.mkdirs();
        }
        data.m_77757_(file);
    }
}
