package bons.spaceprogram.giants;

import bons.spaceprogram.compat.PlanetWeather;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * UR2 "Diamond rain that leaves something" (2.6.18, space sweep 7, lane giants_deep; the owner 2026-11-22 "DO IT ALL!";
 * the page's call answered by default: the dust is decorative, it yields nothing of value).
 *
 * <p>On Uranus and Neptune the diamond rain (PlanetWeather's STORM kind: the level's rain follows the planet's storm)
 * leaves drifts of bons_space_program:diamond_dust (the flora lane's snow-like layers that never tick) in the hollows of
 * the top deck, and the next clear spell thins them out again: the way vanilla's ServerLevel.tickChunk lays snow, one
 * random column of a ticking chunk with a chance of 1 in 16 per tick ("iceandsnow"), here 1 in 16 in storm and in clear
 * weather alike (rig 2026-11-23: at 1 in 32 a 10-minute clear spell left 28 % of a 5-minute storm's dust; at 1 in 16 a
 * column is visited every ~4,100 ticks, so the drifts are gone within a typical clear spell of 8-25 minutes). The
 * chunks are those vanilla ticks: within 8 chunks of a player who is not a spectator, and ticking
 * (ServerLevel.shouldTickBlocksAt). Nothing happens without a player in the dimension.
 *
 * <p>A column is visited at its highest block (the WORLD_SURFACE heightmap), so whatever it touches lies under open sky:
 * <ul>
 *   <li>storm, the top is a block of the tag bons_space_program:diamond_dust_hosts (the two giants' top-deck gases)
 *       at y 160 or more: one layer of dust above it. On level ground only one visit in five lays it (a sparse glitter);
 *       a column with higher ground on some of its four sides (a hollow, the foot of a step) takes it every time.</li>
 *   <li>storm, the top is dust lying on a host block: one layer more, up to 1 + the number of higher neighbours, at most
 *       {@value #MAX_LAYERS} (a drift is deepest in a hollow).</li>
 *   <li>clear, the top is dust lying on a host block: one layer less (the last one goes).</li>
 * </ul>
 * Dust that does not lie directly on a host block (a player's, on anything else) is never touched, and nothing is laid
 * on any block outside the tag, so no build, structure or landing is covered or changed. The off switch is the one of
 * the storms themselves: [compat] planet_weather (no managed weather, no dust).
 *
 * <p>Work per visited chunk and tick: one random draw; one chunk in 16 reads one heightmap, one or two block states and
 * the heights of its four neighbour columns, and changes at most one block (rig: about 1.1 microseconds per chunk and
 * tick on average while a fresh deck is being dusted, under 0.1 once it is not changing).
 */
@Mod.EventBusSubscriber(modid = "bons_space_program", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DiamondDust {
    public static final ResourceLocation URANUS = new ResourceLocation("cosmos", "uranus_lands");
    public static final ResourceLocation NEPTUNE = new ResourceLocation("cosmos", "neptune_lands");
    public static final TagKey<Block> HOSTS = TagKey.m_203882_(Registries.f_256747_, new ResourceLocation("bons_space_program", "diamond_dust_hosts"));
    public static final ResourceLocation DUST = new ResourceLocation("bons_space_program", "diamond_dust");
    public static final int STORM_RATE = 16;
    public static final int CLEAR_RATE = 16;
    /** On level ground one storm visit in LEVEL_CHANCE lays dust (a glitter); hollows take it every time (drifts). */
    public static final int LEVEL_CHANCE = 5;
    public static final int RADIUS = 8;
    public static final int MIN_Y = 160;
    public static final int MAX_LAYERS = 3;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final LongOpenHashSet SEEN = new LongOpenHashSet();
    private static Block dust;
    // counters of this server run (the rig reads them through report())
    private static long ticks;
    private static long chunkVisits;
    private static long columns;
    private static long laid;
    private static long grown;
    private static long thinned;
    private static long nanos;

    private DiamondDust() {
    }

    public static boolean isDustWorld(ServerLevel level) {
        ResourceLocation id = level.m_46472_().m_135782_();
        return URANUS.equals(id) || NEPTUNE.equals(id);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER || !(event.level instanceof ServerLevel level)) {
            return;
        }
        if (!isDustWorld(level)) {
            return;
        }
        List<ServerPlayer> players = level.m_6907_();
        if (players.isEmpty() || !PlanetWeather.manages(level)) {
            return;
        }
        long start = System.nanoTime();
        boolean storm = level.m_46471_();
        int rate = storm ? STORM_RATE : CLEAR_RATE;
        RandomSource random = level.f_46441_;
        ServerChunkCache cache = level.m_7726_();
        SEEN.clear();
        for (ServerPlayer player : players) {
            if (player.m_5833_()) {
                continue;
            }
            BlockPos at = player.m_20183_();
            int pcx = at.m_123341_() >> 4;
            int pcz = at.m_123343_() >> 4;
            for (int dx = -RADIUS; dx <= RADIUS; dx++) {
                for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                    long key = ChunkPos.m_45589_(pcx + dx, pcz + dz);
                    if (!SEEN.add(key)) {
                        continue;
                    }
                    chunkVisits++;
                    if (random.m_188503_(rate) != 0 || !level.m_183438_(key)) {
                        continue;
                    }
                    LevelChunk chunk = cache.m_7131_(pcx + dx, pcz + dz);
                    if (chunk != null) {
                        column(level, chunk, random, storm);
                    }
                }
            }
        }
        ticks++;
        nanos += System.nanoTime() - start;
    }

    private static Block dust() {
        Block b = dust;
        if (b == null) {
            b = ForgeRegistries.BLOCKS.getValue(DUST);
            dust = b == null ? Blocks.f_50016_ : b;
        }
        return dust;
    }

    /**
     * One random column of a ticking chunk (public for the rig). Returns +1 when a layer was laid or added, -1 when one
     * was taken, 0 when nothing changed.
     */
    public static int column(ServerLevel level, LevelChunk chunk, RandomSource random, boolean storm) {
        columns++;
        Block d = dust();
        if (d == Blocks.f_50016_) {
            return 0;
        }
        ChunkPos cp = chunk.m_7697_();
        int x = cp.m_45604_() + random.m_188503_(16);
        int z = cp.m_45605_() + random.m_188503_(16);
        int top = chunk.m_5885_(Heightmap.Types.WORLD_SURFACE, x, z);
        if (top < MIN_Y) {
            return 0;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
        BlockState state = chunk.m_8055_(pos);
        if (state.m_60713_(d)) {
            if (!chunk.m_8055_(pos.m_7495_()).m_204336_(HOSTS)) {
                return 0;                                       // dust that is not lying on a deck: a player's, never touched
            }
            int layers = state.m_61143_(SnowLayerBlock.f_56581_);
            if (storm) {
                int cap = Math.min(MAX_LAYERS, 1 + higherSides(level, chunk, x, top - 1, z, d));
                if (layers >= cap) {
                    return 0;
                }
                BlockState next = state.m_61124_(SnowLayerBlock.f_56581_, layers + 1);
                Block.m_49897_(state, next, level, pos);
                level.m_7731_(pos, next, 3);
                grown++;
                return 1;
            }
            level.m_7731_(pos, layers > 1 ? state.m_61124_(SnowLayerBlock.f_56581_, layers - 1) : Blocks.f_50016_.m_49966_(), 3);
            thinned++;
            return -1;
        }
        if (!storm || !state.m_204336_(HOSTS)) {
            return 0;
        }
        int higher = higherSides(level, chunk, x, top, z, d);
        if (higher == 0 && random.m_188503_(LEVEL_CHANCE) != 0) {
            return 0;                                           // level ground: a sparse glitter only
        }
        BlockPos above = pos.m_7494_();
        BlockState first = d.m_49966_();
        if (!first.m_60710_(level, above)) {
            return 0;
        }
        level.m_7731_(above, first, 3);
        laid++;
        return 1;
    }

    /** How many of the four neighbour columns stand higher than the host block at y (their own dust not counted). */
    private static int higherSides(ServerLevel level, LevelChunk chunk, int x, int hostY, int z, Block d) {
        int n = 0;
        ChunkPos cp = chunk.m_7697_();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int[] s : SIDES) {
            int nx = x + s[0];
            int nz = z + s[1];
            LevelChunk nc = (nx >> 4) == cp.f_45578_ && (nz >> 4) == cp.f_45579_ ? chunk : level.m_7726_().m_7131_(nx >> 4, nz >> 4);
            if (nc == null) {
                continue;
            }
            int ny = nc.m_5885_(Heightmap.Types.WORLD_SURFACE, nx, nz);
            if (ny > hostY && nc.m_8055_(p.m_122178_(nx, ny, nz)).m_60713_(d)) {
                ny--;
            }
            if (ny > hostY) {
                n++;
            }
        }
        return n;
    }

    /** One line for the rig and /spaceprogram-style reports: what this server run did. */
    public static String report() {
        return String.format(Locale.ROOT, "diamond_dust ticks=%d chunk_visits=%d columns=%d laid=%d grown=%d thinned=%d ms=%.3f us_per_tick=%.2f",
                ticks, chunkVisits, columns, laid, grown, thinned, nanos / 1.0e6, ticks == 0 ? 0.0 : nanos / 1.0e3 / ticks);
    }

    /** The counters as numbers: {ticks, chunk visits, columns, laid, grown, thinned, nanoseconds}. */
    public static long[] counters() {
        return new long[] {ticks, chunkVisits, columns, laid, grown, thinned, nanos};
    }
}
