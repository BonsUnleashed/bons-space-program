package bons.spaceprogram.wonders;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.worlds.MeteorFieldStructure;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The ground a wonder stands on is its own (2.11.0). Structures of different sets know nothing of each other, so an outpost
 * could be built into a wonder; and with a mod that lets no two structures touch (Structurify's prevent_structure_overlap)
 * the one that is generated first wins, so a hut of ten blocks on its edge made a whole wonder vanish (seen 2026-12-24 in the
 * full pack: three of thirty-six places were missing where the seed has them). Every other structure therefore asks here
 * first and is not started where a wonder will stand. Where one will stand is worked out as the game does it, the same draw
 * between the set's wonders and the same seat, so a wonder that finds no place keeps nothing free. Meteor fields are exempt:
 * they are announced before they exist and never move, wonders keep clear of them ({@link MeteorFieldStructure}).
 */
public final class WonderGround {
    /** Chunks around a wonder in which nothing else starts: about half the size of an outpost. */
    private static final int MARGIN = 4;
    /** A wonder's pieces stay this close to its start chunk. */
    private static final int REACH = 8;
    private static final int MANY = 4096;

    /** Chunks, both ends included, margin included. */
    private record Area(WonderStructure wonder, WonderStructure.Spot spot, int x0, int z0, int x1, int z1) {
        boolean holds(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    private record Grid(StructureSet set, RandomSpreadStructurePlacement placement) {
    }

    /** The wonders one generator can start, and what is known of their start chunks. */
    private static final class Yard {
        final Grid[] grids;
        final Map<Long, Area> areas = new ConcurrentHashMap<>();

        Yard(Grid[] grids) {
            this.grids = grids;
        }
    }

    private static final Area NOWHERE = new Area(null, null, 1, 1, 0, 0);
    private static final Map<ChunkGenerator, Yard> YARDS = new ConcurrentHashMap<>();
    private static final AtomicBoolean WARNED = new AtomicBoolean();
    /** The rig switches the rule off to measure what it does. */
    private static volatile boolean asleep;

    private WonderGround() {
    }

    static void clear() {
        YARDS.clear();
    }

    /** True when this structure may not start here because a wonder stands here. */
    public static boolean taken(Structure structure, ChunkGenerator generator, RegistryAccess registries, RandomState random,
                                StructureTemplateManager templates, long seed, LevelHeightAccessor height, ChunkPos chunk) {
        if (asleep || structure instanceof WonderStructure || structure instanceof MeteorFieldStructure) {
            return false;
        }
        Yard yard = yard(generator, registries);
        if (yard.grids.length == 0 || !Wonders.enabled()) {
            return false;
        }
        try {
            return find(yard, generator, registries, random, templates, seed, height, chunk.f_45578_, chunk.f_45579_, REACH + MARGIN) != null;
        } catch (RuntimeException e) {                    // never cost a world its structures
            if (WARNED.compareAndSet(false, true)) {
                BonsSpaceProgram.LOG.warn("Bons Space Program [wonders]: the place of a wonder near chunk {} could not be worked out", chunk, e);
            }
            return false;
        }
    }

    private static Yard yard(ChunkGenerator generator, RegistryAccess registries) {
        Yard yard = YARDS.get(generator);
        if (yard == null) {
            YARDS.put(generator, yard = new Yard(grids(generator, registries)));
        }
        return yard;
    }

    // ---------------------------------------------------------------- 2.13.0: for the far view (WonderSight)

    /** A wonder and where it stands. */
    record Stand(WonderStructure wonder, WonderStructure.Spot spot) {
    }

    /** A chunk in which a wonder may start, and how far from the asking point it is (blocks, horizontally). */
    record Try(ChunkPos start, double distance) {
    }

    /** Whether any wonder can start in this level. */
    static boolean any(ServerLevel level) {
        return yard(level.m_7726_().m_8481_(), level.m_9598_()).grids.length > 0;
    }

    /** Whether this level's wonders are adrift in space. */
    static boolean space(ServerLevel level) {
        for (Grid grid : yard(level.m_7726_().m_8481_(), level.m_9598_()).grids) {
            for (StructureSet.StructureSelectionEntry e : grid.set().f_210003_()) {
                if (e.f_210026_().m_203334_() instanceof WonderStructure w && w.inSpace()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Every chunk within {@code range} blocks in which the placement tries a wonder. */
    static List<Try> tries(ServerLevel level, double x, double z, double range) {
        ChunkGeneratorStructureState state = level.m_7726_().m_255415_();
        long seed = state.m_254887_();
        List<Try> out = new ArrayList<>();
        for (Grid grid : yard(level.m_7726_().m_8481_(), level.m_9598_()).grids) {
            int spacing = Math.max(1, grid.placement().m_205003_());
            int k = (int) Math.ceil(range / (16.0 * spacing)) + 1;
            int rx0 = Math.floorDiv((int) Math.floor(x) >> 4, spacing);
            int rz0 = Math.floorDiv((int) Math.floor(z) >> 4, spacing);
            for (int rx = rx0 - k; rx <= rx0 + k; rx++) {
                for (int rz = rz0 - k; rz <= rz0 + k; rz++) {
                    ChunkPos start = grid.placement().m_227008_(seed, rx * spacing, rz * spacing);
                    double d = Math.hypot(start.f_45578_ * 16 + 8 - x, start.f_45579_ * 16 + 8 - z);
                    if (d <= range && grid.placement().m_255071_(state, start.f_45578_, start.f_45579_)) {
                        out.add(new Try(start, d));
                    }
                }
            }
        }
        return out;
    }

    /** The wonder that starts in this chunk, or null (any thread; on a planet it asks the terrain noise, some milliseconds). */
    static Stand place(ServerLevel level, ChunkPos start) {
        ChunkGenerator generator = level.m_7726_().m_8481_();
        Area a = find(yard(generator, level.m_9598_()), generator, level.m_9598_(), level.m_7726_().m_214994_(), level.m_215082_(),
                level.m_7726_().m_255415_().m_254887_(), level, start.f_45578_, start.f_45579_, 0);
        return a == null ? null : new Stand(a.wonder(), a.spot());
    }

    /** The chunks its blocks are in, {@code margin} more around them. */
    static List<ChunkPos> chunks(Stand s, int margin) {
        WonderStructure w = s.wonder();
        Set<ChunkPos> out = new java.util.LinkedHashSet<>();
        for (List<Integer> t : w.shape.tiles()) {
            int x = (s.spot().origin().m_123341_() >> 4) + Turn.x(s.spot().rotation(), t.get(0), t.get(1), w.width() / 16, w.depth() / 16);
            int z = (s.spot().origin().m_123343_() >> 4) + Turn.z(s.spot().rotation(), t.get(0), t.get(1), w.width() / 16, w.depth() / 16);
            for (int dx = -margin; dx <= margin; dx++) {
                for (int dz = -margin; dz <= margin; dz++) {
                    out.add(new ChunkPos(x + dx, z + dz));
                }
            }
        }
        return List.copyOf(out);
    }

    /** For the rig: "wonder x0 z0 x1 z1" (chunks) of the wonder that starts in exactly this chunk, or null. */
    public static String at(ServerLevel level, int chunkX, int chunkZ) {
        ChunkGenerator generator = level.m_7726_().m_8481_();
        Yard yard = new Yard(grids(generator, level.m_9598_()));
        ChunkGeneratorStructureState state = level.m_7726_().m_255415_();
        if (java.util.Arrays.stream(yard.grids).noneMatch(g -> g.placement().m_255071_(state, chunkX, chunkZ))) {
            return null;                                  // no try here, or one that keeps clear of another set's
        }
        Area a = find(yard, generator, level.m_9598_(), level.m_7726_().m_214994_(), level.m_215082_(), level.m_7726_().m_255415_().m_254887_(),
                level, chunkX, chunkZ, 0);
        return a == null ? null : a.wonder().wonder + " " + a.x0() + " " + a.z0() + " " + a.x1() + " " + a.z1();
    }

    /** The wonder that starts at most {@code far} chunks from here and stands here ({@code far} 0: starts here). */
    private static Area find(Yard yard, ChunkGenerator generator, RegistryAccess registries, RandomState random, StructureTemplateManager templates,
                             long seed, LevelHeightAccessor height, int x, int z, int far) {
        for (Grid grid : yard.grids) {
            int spacing = Math.max(1, grid.placement().m_205003_());
            for (int rx = Math.floorDiv(x - far, spacing); rx <= Math.floorDiv(x + far, spacing); rx++) {
                for (int rz = Math.floorDiv(z - far, spacing); rz <= Math.floorDiv(z + far, spacing); rz++) {
                    ChunkPos start = grid.placement().m_227008_(seed, rx * spacing, rz * spacing);
                    if (Math.abs(start.f_45578_ - x) > far || Math.abs(start.f_45579_ - z) > far) {
                        continue;
                    }
                    long key = start.m_45588_();
                    Area area = yard.areas.get(key);
                    if (area == null) {
                        if (yard.areas.size() > MANY) {
                            yard.areas.clear();
                        }
                        area = draw(grid.set(), generator, registries, random, templates, seed, height, start);
                        yard.areas.put(key, area);
                    }
                    if (area != NOWHERE && (far == 0 || area.holds(x, z))) {
                        return area;
                    }
                }
            }
        }
        return null;
    }

    /** Which wonder the game starts in this chunk: ChunkGenerator's weighted draw, the next one when the first finds no place. */
    private static Area draw(StructureSet set, ChunkGenerator generator, RegistryAccess registries, RandomState random,
                             StructureTemplateManager templates, long seed, LevelHeightAccessor height, ChunkPos start) {
        List<StructureSet.StructureSelectionEntry> left = new ArrayList<>(set.f_210003_());
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.m_190068_(seed, start.f_45578_, start.f_45579_);
        int total = 0;
        for (StructureSet.StructureSelectionEntry e : left) {
            total += e.f_210027_();
        }
        while (!left.isEmpty()) {
            int k = 0;
            if (left.size() > 1 || set.f_210003_().size() > 1) {
                int j = r.m_188503_(total);
                for (StructureSet.StructureSelectionEntry e : left) {
                    j -= e.f_210027_();
                    if (j < 0) {
                        break;
                    }
                    k++;
                }
            }
            StructureSet.StructureSelectionEntry e = left.remove(k);
            total -= e.f_210027_();
            if (e.f_210026_().m_203334_() instanceof WonderStructure w) {
                Structure.GenerationContext context = new Structure.GenerationContext(registries, generator, generator.m_62218_(), random,
                        templates, seed, start, height, w.m_226559_()::m_203333_);
                WonderStructure.Spot spot = w.spot(context);
                if (spot != null && lives(w, generator, random, spot.centre())) {
                    return area(w, spot);
                }
            }
        }
        return NOWHERE;
    }

    private static boolean lives(WonderStructure w, ChunkGenerator generator, RandomState random, BlockPos centre) {
        return w.m_226559_().m_203333_(generator.m_62218_().m_203407_(QuartPos.m_175400_(centre.m_123341_()), QuartPos.m_175400_(centre.m_123342_()),
                QuartPos.m_175400_(centre.m_123343_()), random.m_224579_()));
    }

    private static Area area(WonderStructure w, WonderStructure.Spot spot) {
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (List<Integer> t : w.shape.tiles()) {
            int x = (spot.origin().m_123341_() >> 4) + Turn.x(spot.rotation(), t.get(0), t.get(1), w.width() / 16, w.depth() / 16);
            int z = (spot.origin().m_123343_() >> 4) + Turn.z(spot.rotation(), t.get(0), t.get(1), w.width() / 16, w.depth() / 16);
            x0 = Math.min(x0, x);
            z0 = Math.min(z0, z);
            x1 = Math.max(x1, x);
            z1 = Math.max(z1, z);
        }
        return new Area(w, spot, x0 - MARGIN, z0 - MARGIN, x1 + MARGIN, z1 + MARGIN);
    }

    private static Grid[] grids(ChunkGenerator generator, RegistryAccess registries) {
        Set<Holder<Biome>> biomes = generator.m_62218_().m_207840_();
        List<Grid> out = new ArrayList<>();
        for (StructureSet set : registries.m_175515_(Registries.f_256998_)) {
            if (set.f_210004_() instanceof RandomSpreadStructurePlacement spread && set.f_210003_().stream().anyMatch(
                    e -> e.f_210026_().m_203334_() instanceof WonderStructure w && biomes.stream().anyMatch(w.m_226559_()::m_203333_))) {
                out.add(new Grid(set, spread));
            }
        }
        return out.toArray(new Grid[0]);
    }
}
