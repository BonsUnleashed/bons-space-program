package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.6.18 (space sweep 7, lane air_big; hooks handed over by lane outer_engine, A4 and A10): the fountain at the foot of
 * Europa's plumes and the steam over Glacio's warm springs. Client emitters keyed on the block pairs the terrain lane's
 * features leave (no block of ours, nothing placed, nothing lifted: Q11 a):
 * <ul>
 *   <li>Europa (A4, `bons_space_program:s7/europa_plume`): `bons_space_program:ice_spray` standing directly on water at
 *       the leads' sea level (y 36): the feet of the plume's stems and of its low boil. There ice grains are thrown up 4 to
 *       8 blocks and fall back glittering (within 48 blocks), and white vapour rises and spreads (from 48 to 192 blocks:
 *       bigger, fewer puffs, so the foot still reads from the ice's edge);</li>
 *   <li>Glacio (A10, `bons_space_program:s7/glacio_warm_spring`): water directly above `minecraft:ochre_froglight` (the
 *       lamp under the pool; unique on Glacio) with open air over the water. A slow white plume of steam rises 2 to 4
 *       blocks over the pool and leans with the wind (to 160 blocks).</li>
 * </ul>
 * Finding them (LightningBlooms' way): every tick 16 loaded chunks of the square within the render distance (at most 12
 * chunks out) are looked at in turn (a full sweep of 625 chunks in about 2 s); a section whose palette cannot hold the
 * marker block is skipped at once (Europa: only the section of y 36; Glacio: every section that is not only air), a
 * section that may hold it is read cell by cell. Each chunk keeps one site: how many marker cells it holds and up to 24
 * of them (a fair sample), which emit; a chunk that unloads or loses them drops its site. The nearest 8 sites emit,
 * within a budget per tick for all of them (grains 10, plume puffs 6, steam 6: a spring sends one puff a tick per six of
 * its cells, 3 for the mean pool, however chunk borders cut it). Particles go to the particle engine
 * directly (the vanilla 32-block range would hide a plume's foot seen from the ice), with the Particles setting applied
 * here: a third of the ticks at Decreased, none at Minimal. Only on Europa and Glacio (never on Pluto). Switches:
 * europa_plume_fountain, glacio_spring_steam.
 *
 * <p>2.6.18 photo review (session C6: 9162 steam puffs logged at the springs, read as faint brown smudges over the frost
 * caps and against the sky; the plume feet's vapour did not read in C4 either): the steam and the vapour are SoftPuffs
 * now (no depth written, so the owner's pack does not darken the haze behind them; the 128 x 128 grain; a dense core).
 * A spring's steam rises 5 to 12 blocks, above the frost caps round its pool, widening to 3 to 5 blocks and leaning with
 * the wind, white by day and lit by the pool's lamp only at dusk (session C8: the lamp's ochre had made it brown by day;
 * since round 7 it is drawn unlit, see SoftPuffs.draw);
 * a plume foot's vapour is thrown up 6 to 9 blocks and spreads. The ice grains stay particles (glints).
 */
public final class PlumesAndSprings {
    private static final int SEA_Y = 36;
    private static final int CHUNKS_PER_TICK = 16;
    private static final int MAX_CELLS = 24;
    private static final int MAX_EMITTING = 8;
    private static final int GRAINS_PER_TICK = 10;
    // 2.6.18 photo review (session C6): SoftPuffs, fewer and longer-lived (8 -> 6 and 8 -> 3 a tick)
    private static final int PLUME_PUFFS_PER_TICK = 6;
    // round 7: a spring's steam follows its size, not the chunks it lies in (a site is one chunk's part of a pool: a pool
    // across a chunk border was 2-4 sites of 1 puff a tick, one inside a chunk 1-2): STEAM_PER_CELL puffs a tick per
    // emitting cell, the fraction by chance, so the feature's mean pool (18 cells; p10 16) sends 3 a tick wherever it lies;
    // far (64-160 blocks) a ninth of that in bigger puffs. The budget for all springs: two springs at the full rate.
    private static final float STEAM_PER_CELL = 1F / 6F;
    private static final int STEAM_PER_TICK = 6;
    private static final double PLUME_NEAR = 48.0;
    private static final double PLUME_FAR = 192.0;
    private static final double SPRING_NEAR = 64.0;
    private static final double SPRING_FAR = 160.0;
    private static final Map<Long, Site> SITES = new HashMap<>();
    private static final int[] BUF = new int[MAX_CELLS * 3];
    private static Block iceSpray;
    private static Block froglight;
    private static boolean resolved;
    private static ClientLevel world;
    private static int cursor;
    private static int sweeps;
    private static long chunksLooked;
    private static long sectionsRead;
    private static long plumeSites;
    private static long springSites;
    private static long plumePuffs;
    private static long plumeGrains;
    private static long springPuffs;

    /**
     * One chunk's share of a plume's foot or of a spring: the centre of its marker cells (y = the highest emitting cell),
     * how many there are, and up to MAX_CELLS of the emitting cells (x, y, z: a plume's foot cell, a pool's water cell).
     */
    private record Site(double x, double y, double z, int n, int[] cells, int kept, boolean plume) {
    }

    private PlumesAndSprings() {
    }

    static void reset() {
        SITES.clear();
        cursor = 0;
        world = null;
    }

    static String report() {
        if (chunksLooked == 0) {
            return "";
        }
        return "plumes and springs: " + chunksLooked + " chunks looked at, " + sectionsRead + " sections read cell by cell, plume feet "
                + plumeSites + " (grains " + plumeGrains + ", puffs " + plumePuffs + "), warm springs " + springSites + " (steam " + springPuffs + ")";
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        iceSpray = block(new ResourceLocation("bons_space_program", "ice_spray"));
        froglight = block(new ResourceLocation("minecraft", "ochre_froglight"));
    }

    private static Block block(ResourceLocation id) {
        Block b = ForgeRegistries.BLOCKS.getValue(id);
        return b == null || b == Blocks.f_50016_ ? null : b;
    }

    static void tick(Minecraft mc, ClientLevel level) {
        resolve();
        boolean europa = iceSpray != null && CompatConfig.europaPlumeFountain() && SkyClient.is(level, SkyClient.EUROPA);
        boolean glacio = froglight != null && CompatConfig.glacioSpringSteam() && SkyClient.is(level, SkyClient.GLACIO);
        if (!europa && !glacio) {
            if (!SITES.isEmpty()) {
                SITES.clear();
            }
            return;
        }
        if (level != world) {
            SITES.clear();
            cursor = 0;
            world = level;
        }
        if (mc.m_91104_()) {
            return;
        }
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        int r = Mth.m_14045_((int) (mc.f_91063_.m_109152_() / 16F), 2, 12);   // getRenderDistance (blocks) -> chunks
        sweep(level, cam, r, europa);
        if (SITES.isEmpty()) {
            return;
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL || status == ParticleStatus.DECREASED && level.m_46467_() % 3L != 0L) {
            return;
        }
        emit(mc, level, cam);
    }

    /** CHUNKS_PER_TICK chunks of the (2r + 1)^2 square round the camera's chunk, in turn. */
    private static void sweep(ClientLevel level, Vec3 cam, int r, boolean europa) {
        int side = 2 * r + 1;
        int total = side * side;
        int ccx = Mth.m_14107_(cam.f_82479_) >> 4;
        int ccz = Mth.m_14107_(cam.f_82481_) >> 4;
        for (int k = 0; k < CHUNKS_PER_TICK; k++) {
            if (cursor >= total) {
                cursor = 0;
            }
            int idx = cursor++;
            look(level, ccx - r + idx % side, ccz - r + idx / side, europa);
        }
        if (++sweeps % 20 == 0 && !SITES.isEmpty()) {
            // sites the camera has left behind (outside the square) go
            double max = (r + 1) * 16.0 + 8.0;
            SITES.values().removeIf(s -> Math.abs(s.x() - cam.f_82479_) > max || Math.abs(s.z() - cam.f_82481_) > max);
        }
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private static boolean water(BlockState s) {
        return s.m_60819_().m_205070_(FluidTags.f_13131_);
    }

    /** The block at local (lx, ly, lz) of the section, or through the level when ly leaves it. */
    private static BlockState cell(ClientLevel level, LevelChunkSection sec, int lx, int ly, int lz, int wx, int wy, int wz, BlockPos.MutableBlockPos pos) {
        return ly >= 0 && ly < 16 ? sec.m_62982_(lx, ly, lz) : level.m_8055_(pos.m_122178_(wx, wy, wz));
    }

    private static void look(ClientLevel level, int cx, int cz, boolean europa) {
        long key = key(cx, cz);
        LevelChunk chunk = level.m_7726_().m_7587_(cx, cz, ChunkStatus.f_62326_, false);   // a loaded chunk or null
        if (chunk == null) {
            SITES.remove(key);
            return;
        }
        chunksLooked++;
        LevelChunkSection[] secs = chunk.m_7103_();
        Block target = europa ? iceSpray : froglight;
        int sy0 = europa ? SEA_Y >> 4 : level.m_151560_();
        int sy1 = europa ? SEA_Y >> 4 : level.m_151561_() - 1;   // getMaxSection is exclusive
        RandomSource rnd = level.f_46441_;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double sx = 0.0;
        double sz = 0.0;
        int top = Integer.MIN_VALUE;
        int n = 0;
        int kept = 0;
        for (int sy = sy0; sy <= sy1; sy++) {
            int idx = level.m_151566_(sy);
            LevelChunkSection sec = idx >= 0 && idx < secs.length ? secs[idx] : null;
            if (sec == null || sec.m_188008_() || !sec.m_63002_(s -> s.m_60713_(target))) {
                continue;   // only air, or a palette without the marker block
            }
            sectionsRead++;
            for (int ly = 0; ly < 16; ly++) {
                int wy = (sy << 4) + ly;
                if (europa && (wy < SEA_Y - 4 || wy > SEA_Y + 6)) {
                    continue;   // a plume's foot stands on the leads' water
                }
                for (int lz = 0; lz < 16; lz++) {
                    int wz = (cz << 4) + lz;
                    for (int lx = 0; lx < 16; lx++) {
                        if (!sec.m_62982_(lx, ly, lz).m_60713_(target)) {
                            continue;
                        }
                        int wx = (cx << 4) + lx;
                        int ey;
                        if (europa) {
                            // the foot of a stem or of the boil: ice spray on water (crown columns hang in the air: no)
                            if (!water(cell(level, sec, lx, ly - 1, lz, wx, wy - 1, wz, pos))) {
                                continue;
                            }
                            ey = wy;
                        } else {
                            // the spring's lamp: water on it and open air over the water (not a lamp under a roofed pool)
                            if (!water(cell(level, sec, lx, ly + 1, lz, wx, wy + 1, wz, pos))
                                    || !cell(level, sec, lx, ly + 2, lz, wx, wy + 2, wz, pos).m_60795_()) {
                                continue;
                            }
                            ey = wy + 1;
                        }
                        n++;
                        sx += wx + 0.5;
                        sz += wz + 0.5;
                        top = Math.max(top, ey);
                        // a fair sample of the cells (reservoir): every cell has the same chance to be kept
                        int slot = kept < MAX_CELLS ? kept++ : rnd.m_188503_(n);
                        if (slot < MAX_CELLS) {
                            BUF[slot * 3] = wx;
                            BUF[slot * 3 + 1] = ey;
                            BUF[slot * 3 + 2] = wz;
                        }
                    }
                }
            }
        }
        if (n == 0) {
            SITES.remove(key);
            return;
        }
        Site old = SITES.put(key, new Site(sx / n, top, sz / n, n, Arrays.copyOf(BUF, kept * 3), kept, europa));
        if (old == null) {
            if (europa) {
                plumeSites++;
            } else {
                springSites++;
            }
        }
    }

    private static void emit(Minecraft mc, ClientLevel level, Vec3 cam) {
        List<Site> near = new ArrayList<>(SITES.values());
        if (near.size() > 1) {
            near.sort((a, b) -> Double.compare(d2(a, cam), d2(b, cam)));
        }
        RandomSource r = level.f_46441_;
        double wind = SkyClient.windAngle(level);
        double wx = Math.cos(wind);
        double wz = Math.sin(wind);
        boolean even = (level.m_46467_() & 1L) == 0L;
        int grains = GRAINS_PER_TICK;
        int puffs = PLUME_PUFFS_PER_TICK;
        int steamLeft = STEAM_PER_TICK;
        for (int i = 0; i < Math.min(MAX_EMITTING, near.size()); i++) {
            Site s = near.get(i);
            double d = Math.sqrt(d2(s, cam));
            if (s.plume()) {
                if (d < PLUME_NEAR) {
                    int g = Math.min(grains, 2 + Math.min(4, s.n() / 8));
                    for (int k = 0; k < g; k++) {
                        grain(mc, level, s, r);
                    }
                    grains -= g;
                    int p = Math.min(puffs, 2);
                    for (int k = 0; k < p; k++) {
                        plumePuff(level, s, r, false);
                    }
                    puffs -= p;
                } else if (d < PLUME_FAR && puffs > 0 && even) {
                    plumePuff(level, s, r, true);
                    puffs--;
                }
            } else if (d < SPRING_FAR && steamLeft > 0) {
                boolean far = d >= SPRING_NEAR;
                int p = Math.min(steamLeft, count(s.n() * STEAM_PER_CELL / (far ? 9F : 1F), r));
                for (int k = 0; k < p; k++) {
                    steam(level, s, r, wx, wz, far);
                }
                steamLeft -= p;
            }
        }
    }

    /** want rounded by chance (2.4 = 2 or, four times in ten, 3): its mean is want. */
    private static int count(float want, RandomSource r) {
        int k = (int) want;
        return k + (r.m_188501_() < want - k ? 1 : 0);
    }

    private static double d2(Site s, Vec3 cam) {
        double dx = s.x() - cam.f_82479_;
        double dy = s.y() - cam.f_82480_;
        double dz = s.z() - cam.f_82481_;
        return dx * dx + dy * dy + dz * dz;
    }

    private static boolean add(Minecraft mc, ClientLevel level, double x, double y, double z, double dx, double dy, double dz, AirParticle.Style style,
                               int kind) {
        AirParticle p = AirParticle.make(level, x, y, z, dx, dy, dz, style, kind);
        if (p == null) {
            return false;
        }
        mc.f_91061_.m_107344_(p);   // particleEngine.add: past the 32-block range on purpose
        return true;
    }

    /** Europa: one ice grain thrown up from a foot cell (4 to 8 blocks), slowing and falling back, glittering. */
    private static void grain(Minecraft mc, ClientLevel level, Site s, RandomSource r) {
        int c = r.m_188503_(s.kept()) * 3;
        if (add(mc, level, s.cells()[c] + 0.2 + r.m_188500_() * 0.6, s.cells()[c + 1] + 0.1, s.cells()[c + 2] + 0.2 + r.m_188500_() * 0.6,
                (r.m_188500_() - 0.5) * 0.12, 0.45 + r.m_188500_() * 0.30, (r.m_188500_() - 0.5) * 0.12, AirStyles.PLUME_GRAIN, AirParticle.KIND_GLINT)) {
            plumeGrains++;
        }
    }

    /**
     * Europa: one puff of vapour thrown up from a foot cell and spreading (no wind: Europa has no air to speak of); far:
     * a bigger one, so the foot reads from the ice's edge. SoftPuffs (2.6.18 photo review, session C6).
     */
    private static void plumePuff(ClientLevel level, Site s, RandomSource r, boolean far) {
        int c = r.m_188503_(s.kept()) * 3;
        double a = r.m_188500_() * Math.PI * 2.0;
        float shade = 0.96F + r.m_188501_() * 0.04F;
        if (SoftPuffs.add(level, s.cells()[c] + r.m_188500_(), s.cells()[c + 1] + r.m_188500_() * 1.5, s.cells()[c + 2] + r.m_188500_(),
                Math.cos(a) * 0.03, 0.26 + r.m_188500_() * 0.14, Math.sin(a) * 0.03, far ? 1.3F + r.m_188501_() * 0.6F : 0.5F + r.m_188501_() * 0.3F,
                far ? 2.2F : 3.2F, 70 + r.m_188503_(40), 0.95F * shade, 0.97F * shade, shade, far ? 0.5F + r.m_188501_() * 0.15F : 0.55F + r.m_188501_() * 0.2F,
                SoftPuffs.JET)) {
            plumePuffs++;
        }
    }

    /**
     * Glacio: one puff of steam off a pool's water, rising 5 to 12 blocks (most 8-12: well over the frost caps round the
     * pool; the spread of speeds fills the column's middle), widening and leaning with the wind, or (a third of the near
     * ones) lying low and wide over the water; far: bigger and fewer, so a spring shows from afar. SoftPuffs, drawn unlit
     * and alpha-blended since round 7 in a cool pale white (SoftPuffs.draw), the pool's ochre lamp adding amber only as the
     * sky darkens (SoftPuffs.addLamp). Round 7's contrast table (work/r7_contrast.py) models exactly these numbers.
     */
    private static void steam(ClientLevel level, Site s, RandomSource r, double wx, double wz, boolean far) {
        int c = r.m_188503_(s.kept()) * 3;
        // session C8: a pool roofed by its frost cap sent its steam up through the cap's blocks (hidden there): prefer a
        // water cell open to the sky (three tries; else the last one drawn)
        for (int t = 0; t < 3; t++) {
            if (level.m_45527_(new BlockPos(s.cells()[c], s.cells()[c + 1] + 1, s.cells()[c + 2]))) {   // canSeeSky
                break;
            }
            c = r.m_188503_(s.kept()) * 3;
        }
        float shade = 0.96F + r.m_188501_() * 0.04F;
        double x = s.cells()[c] + 0.15 + r.m_188500_() * 0.7;
        double y = s.cells()[c + 1] + 0.9;
        double z = s.cells()[c + 2] + 0.15 + r.m_188500_() * 0.7;
        boolean added;
        if (!far && r.m_188503_(3) == 0) {
            // round 7: a third of the near puffs lie low over the water, wide and dense (the steam is thickest on the pool;
            // it is what covers the snow behind the pool)
            added = SoftPuffs.addLamp(level, x, y, z, wx * 0.01 + (r.m_188500_() - 0.5) * 0.01, 0.015 + r.m_188500_() * 0.025,
                    wz * 0.01 + (r.m_188500_() - 0.5) * 0.01, 1.0F + r.m_188501_() * 0.5F, 3.0F, 90 + r.m_188503_(50), 0.95F * shade, 0.97F * shade, shade,
                    0.36F + r.m_188501_() * 0.12F, SoftPuffs.STEAM);
        } else {
            // the column: rising 0.08-0.20 a tick (drag 0.985: 5-12 blocks), widening four times, leaning with the wind
            added = SoftPuffs.addLamp(level, x, y, z, wx * 0.03 + (r.m_188500_() - 0.5) * 0.012, 0.08 + r.m_188500_() * 0.12,
                    wz * 0.03 + (r.m_188500_() - 0.5) * 0.012, far ? 1.1F + r.m_188501_() * 0.5F : 0.7F + r.m_188501_() * 0.4F, far ? 2.4F : 3.0F,
                    150 + r.m_188503_(60), 0.95F * shade, 0.97F * shade, shade, far ? 0.25F + r.m_188501_() * 0.10F : 0.28F + r.m_188501_() * 0.12F,
                    SoftPuffs.STEAM);
        }
        if (added) {
            springPuffs++;
        }
    }
}
