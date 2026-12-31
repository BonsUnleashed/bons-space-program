package bons.spaceprogram.wonders;

import bons.spaceprogram.worlds.MeteorFields;
import bons.spaceprogram.worlds.WorldsConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * The wonders adrift in the star systems (2.11.0). Where one is follows from the world seed and its start chunk alone,
 * whichever wonder the set draws there, so a player close by can be told that something is out there before any of it has
 * been generated: "Unidentified echo: 640 m" on the action bar, as for a meteor field but without saying what it is.
 *
 * <p>2.16.0: several structure sets share deep space (the quiet places, the derelict ships). All of them are asked, and the
 * distance is that to the edge of what is really there: a lifeboat is heard until one is almost beside it.
 */
public final class WonderEcho {
    private static final int Y_MIN = 200;
    private static final int Y_MAX = 480;
    /** Half the largest wonder, and what planets, stars and arrival points are kept clear by. */
    private static final int HALF = 128;
    private static final int HALF_HEIGHT = 90;
    /** The ball a ship keeps out of, at most: the largest wonder with a little of its corners. */
    private static final double REACH = 160.0;
    private static final long SALT = 0x5BD1E995L;
    private static final int HINT_REFRESH = 50;

    record Plan(int x, int y, int z) {
    }

    /** One wonder placement of a star system. */
    private record Source(RandomSpreadStructurePlacement placement, ChunkGeneratorStructureState state, long seed) {
    }

    private record Hint(String text, long tick) {
    }

    private static final Map<ServerLevel, List<Source>> SOURCES = new ConcurrentHashMap<>();
    private static final Map<ServerPlayer, Hint> HINTS = new WeakHashMap<>();

    private WonderEcho() {
    }

    static Plan plan(ChunkGenerator generator, long seed, int chunkX, int chunkZ) {
        ResourceKey<Level> dimension = MeteorFields.dimensionOf(generator);
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = dimension == null || server == null ? null : server.m_129880_(dimension);
        return level == null ? null : plan(level, seed, chunkX, chunkZ);
    }

    /** The middle of the wonder that starts in this chunk, null where it would be too near a planet, star or arrival point. */
    private static Plan plan(ServerLevel level, long seed, int chunkX, int chunkZ) {
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0L));
        r.m_190068_(seed ^ SALT, chunkX, chunkZ);
        int x = chunkX * 16 + 8;
        int z = chunkZ * 16 + 8;
        int y = MeteorFields.clearHeight(level, x, Y_MIN + r.m_188503_(Y_MAX - Y_MIN + 1), z, HALF, HALF_HEIGHT);
        return MeteorFields.blocked(level.m_46472_().m_135782_(), x, y, z, HALF + 16) ? null : new Plan(x, y, z);
    }

    private static List<Source> sources(ServerLevel level) {
        return SOURCES.computeIfAbsent(level, l -> {
            ChunkGeneratorStructureState state = l.m_7726_().m_255415_();
            List<Source> out = new ArrayList<>();
            for (Holder<StructureSet> set : state.m_255252_()) {
                if (set.m_203334_().f_210004_() instanceof RandomSpreadStructurePlacement spread && set.m_203334_().f_210003_().stream()
                        .anyMatch(e -> e.f_210026_().m_203334_() instanceof WonderStructure w && w.inSpace())) {
                    out.add(new Source(spread, state, state.m_254887_()));
                }
            }
            return List.copyOf(out);
        });
    }

    static void clear() {
        SOURCES.clear();
        HINTS.clear();
    }

    /** With enable_empty_space_chunk on: may a wonder reach this chunk? Such chunks stay real ones. */
    public static boolean mayTouch(Level level, int chunkX, int chunkZ) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        for (Source src : sources(server)) {
            int spacing = Math.max(1, src.placement().m_205003_());
            for (int rx = Math.floorDiv(chunkX - 8, spacing); rx <= Math.floorDiv(chunkX + 8, spacing); rx++) {
                for (int rz = Math.floorDiv(chunkZ - 8, spacing); rz <= Math.floorDiv(chunkZ + 8, spacing); rz++) {
                    ChunkPos start = src.placement().m_227008_(src.seed(), rx * spacing, rz * spacing);
                    if (Math.abs(start.f_45578_ - chunkX) <= 8 && Math.abs(start.f_45579_ - chunkZ) <= 8) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The nearest wonder adrift within {@code range} blocks (horizontally), as {x, y, z, distance, half its length}, or null. */
    static double[] nearest(ServerLevel level, double x, double y, double z, double range) {
        double[] best = null;
        for (double[] w : within(level, x, y, z, range)) {
            if (best == null || w[3] < best[3]) {
                best = w;
            }
        }
        return best;
    }

    /** Every wonder adrift within {@code range} blocks (horizontally), as {x, y, z, radius over all}: what a ship flies round. */
    public static List<double[]> adrift(ServerLevel level, double x, double y, double z, double range) {
        List<double[]> out = new ArrayList<>();
        for (double[] w : within(level, x, y, z, range)) {
            out.add(new double[]{w[0], w[1], w[2], Math.min(REACH, w[4] * 1.5 + 16.0)});
        }
        return out;
    }

    private static List<double[]> within(ServerLevel level, double x, double y, double z, double range) {
        List<double[]> out = new ArrayList<>();
        for (Source src : sources(level)) {
            within(level, src, x, y, z, range, out);
        }
        return out;
    }

    private static void within(ServerLevel level, Source src, double x, double y, double z, double range, List<double[]> out) {
        int spacing = Math.max(1, src.placement().m_205003_());
        int k = (int) Math.ceil(range / (16.0 * spacing)) + 1;
        int rx0 = Math.floorDiv((int) Math.floor(x) >> 4, spacing);
        int rz0 = Math.floorDiv((int) Math.floor(z) >> 4, spacing);
        for (int dx = -k; dx <= k; dx++) {
            for (int dz = -k; dz <= k; dz++) {
                ChunkPos start = src.placement().m_227008_(src.seed(), (rx0 + dx) * spacing, (rz0 + dz) * spacing);
                double hx = start.f_45578_ * 16 + 8 - x;
                double hz = start.f_45579_ * 16 + 8 - z;
                if (hx * hx + hz * hz > range * range || !src.placement().m_255071_(src.state(), start.f_45578_, start.f_45579_)) {
                    continue;
                }
                Plan plan = plan(level, src.seed(), start.f_45578_, start.f_45579_);
                if (plan == null || absent(level, start)) {
                    continue;
                }
                WonderGround.Stand there = WonderGround.place(level, start);
                double half = there == null ? HALF : Math.max(there.wonder().width(), there.wonder().depth()) / 2.0;
                double dy = plan.y() - y;
                out.add(new double[]{plan.x(), plan.y(), plan.z(), Math.sqrt(hx * hx + dy * dy + hz * hz), half});
            }
        }
    }

    /** The start chunk is loaded and holds no wonder (something else refused it there): nothing to announce. */
    private static boolean absent(ServerLevel level, ChunkPos start) {
        LevelChunk chunk = level.m_7726_().m_7131_(start.f_45578_, start.f_45579_);
        if (chunk == null) {
            return false;
        }
        for (Map.Entry<Structure, StructureStart> e : chunk.m_6633_().entrySet()) {
            if (e.getKey() instanceof WonderStructure && e.getValue().m_73603_()) {
                return false;
            }
        }
        return true;
    }

    /**
     * MeteorFields' once-a-second hint pass asks first: true = this player's action bar speaks of a wonder, which is nearer
     * than any meteor field ({@code meteor} = the distance of the nearest one).
     */
    public static boolean speaks(ServerPlayer player, ServerLevel level, double meteor, long now) {
        int range = Wonders.enabled() ? WorldsConfig.wonderHintRange() : 0;
        double[] near = range <= 0 ? null : nearest(level, player.m_20185_(), player.m_20186_(), player.m_20189_(), range);
        if (near == null || near[3] > range || near[3] >= meteor) {
            HINTS.remove(player);
            return false;
        }
        double edge = near[3] - near[4];
        if (edge <= 32.0) {                               // it can speak for itself now
            HINTS.remove(player);
            return true;
        }
        String metres = String.valueOf(Math.max(10, Math.round(edge / 10.0) * 10));
        Hint last = HINTS.get(player);
        if (last == null || !last.text().equals(metres) || now - last.tick() >= HINT_REFRESH) {
            HINTS.put(player, new Hint(metres, now));
            player.m_5661_(Component.m_237110_("text.bons_space_program.wonders.echo", new Object[]{metres})
                    .m_130940_(ChatFormatting.AQUA), true);
        }
        return true;
    }
}
