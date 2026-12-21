package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.6.18 (space sweep 7 JU6, "Lightning blooms"): on all five gas giants, when a bolt lands (the private bolts of
 * GasGiantSkies, or any other bolt the client is sent there) every spore colony block within 32 blocks of it flares and
 * sheds sparks for a second. Nothing in the world changes: the flare and the sparks are particles (AirParticle
 * BLOOM_FLARE / BLOOM_SPARK, full-bright, the colony's amber).
 *
 * <p>The bolt is only noted in EntityJoinLevelEvent (never read the world there: memory note bons-dragon-horizon); the next
 * client tick looks through the loaded chunk sections within 32 blocks of it: a section that holds only air, or whose
 * palette cannot hold the colony block, is skipped at once; a section that may hold it is read cell by cell. The 40
 * colony blocks nearest the bolt (of up to 512 found) bloom: a flare at once, three to five sparks, and two smaller waves
 * of sparks 6 and 12 ticks later. Bolts land 48 to 104 blocks from the player, beyond the particles' 32-block range, so
 * these are added to the particle engine directly, up to 128 blocks from the camera, with the Particles setting applied
 * here: Decreased = every other block and fewer sparks, Minimal = none. At most two bolts are queued and four blooms live.
 */
public final class LightningBlooms {
    private static final int RADIUS = 32;
    private static final int MAX_BLOCKS = 40;
    private static final int MAX_FOUND = 512;
    private static final double MAX_VIEW = 128.0;
    private static final ArrayDeque<Vec3> PENDING = new ArrayDeque<>();
    private static final List<Bloom> BLOOMS = new ArrayList<>();
    private static Block colony;
    private static boolean resolved;
    private static long bolts;
    private static long sections;
    private static long scanned;
    private static long bloomed;

    /** One bolt's bloom: the chosen colony blocks (centres) and its age in ticks. */
    private static final class Bloom {
        final double[] at;
        final int n;
        int age;

        Bloom(double[] at, int n) {
            this.at = at;
            this.n = n;
        }
    }

    private LightningBlooms() {
    }

    static void reset() {
        PENDING.clear();
        BLOOMS.clear();
    }

    static String report() {
        return bolts == 0 ? "" : "lightning blooms: " + bolts + " bolts, " + sections + " sections read cell by cell, " + scanned
                + " colony blocks found, " + bloomed + " bloomed";
    }

    private static Block colony() {
        if (!resolved) {
            resolved = true;
            Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bons_space_program", "spore_colony"));
            colony = b == null || b == Blocks.f_50016_ ? null : b;
        }
        return colony;
    }

    /** EntityJoinLevelEvent: bookkeeping only. */
    static void joined(EntityJoinLevelEvent event) {
        if (event.getLevel().m_5776_() && event.getEntity() instanceof LightningBolt bolt && CompatConfig.lightningBlooms()
                && PENDING.size() < 2) {
            PENDING.add(bolt.m_20182_());
        }
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (!BLOOMS.isEmpty() && !mc.m_91104_()) {
            for (int i = BLOOMS.size() - 1; i >= 0; i--) {
                Bloom b = BLOOMS.get(i);
                b.age++;
                if (b.age == 6 || b.age == 12) {
                    burst(mc, level, b, false);
                }
                if (b.age > 20) {
                    BLOOMS.remove(i);
                }
            }
        }
        Vec3 bolt = PENDING.poll();
        if (bolt == null || !CompatConfig.lightningBlooms() || !GasGiantFog.isGiant(level) || colony() == null) {
            return;
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        bolts++;
        double[] found = scan(level, bolt);
        int n = found.length / 4;
        if (n == 0) {
            return;
        }
        // nearest first: sort the (x, y, z, d2) quads by d2, keep 40
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, b) -> Double.compare(found[a * 4 + 3], found[b * 4 + 3]));
        int keep = Math.min(MAX_BLOCKS, n);
        double[] at = new double[keep * 3];
        for (int i = 0; i < keep; i++) {
            at[i * 3] = found[order[i] * 4];
            at[i * 3 + 1] = found[order[i] * 4 + 1];
            at[i * 3 + 2] = found[order[i] * 4 + 2];
        }
        Bloom bloom = new Bloom(at, keep);
        if (BLOOMS.size() >= 4) {
            BLOOMS.remove(0);
        }
        BLOOMS.add(bloom);
        burst(mc, level, bloom, true);
    }

    /** Colony block centres within RADIUS of the bolt in loaded sections, as (x, y, z, distance squared) quads. */
    private static double[] scan(ClientLevel level, Vec3 bolt) {
        Block target = colony;
        double[] out = new double[MAX_FOUND * 4];
        int n = 0;
        int bx = (int) Math.floor(bolt.f_82479_);
        int by = (int) Math.floor(bolt.f_82480_);
        int bz = (int) Math.floor(bolt.f_82481_);
        int minSec = level.m_151560_();
        int maxSec = level.m_151561_();   // exclusive
        int sy0 = Math.max(minSec, (by - RADIUS) >> 4);
        int sy1 = Math.min(maxSec - 1, (by + RADIUS) >> 4);
        long r2 = (long) RADIUS * RADIUS;
        for (int cx = (bx - RADIUS) >> 4; cx <= (bx + RADIUS) >> 4; cx++) {
            for (int cz = (bz - RADIUS) >> 4; cz <= (bz + RADIUS) >> 4; cz++) {
                LevelChunk chunk = level.m_7726_().m_7587_(cx, cz, ChunkStatus.f_62326_, false);   // a loaded chunk or null
                if (chunk == null) {
                    continue;
                }
                LevelChunkSection[] secs = chunk.m_7103_();
                for (int sy = sy0; sy <= sy1; sy++) {
                    int idx = level.m_151566_(sy);
                    if (idx < 0 || idx >= secs.length) {
                        continue;
                    }
                    LevelChunkSection sec = secs[idx];
                    if (sec == null || sec.m_188008_() || !sec.m_63002_(s -> s.m_60713_(target))) {
                        continue;   // only air, or a palette without the colony
                    }
                    sections++;
                    for (int ly = 0; ly < 16; ly++) {
                        int wy = (sy << 4) + ly;
                        long dy = wy - by;
                        if (dy * dy > r2) {
                            continue;
                        }
                        for (int lz = 0; lz < 16; lz++) {
                            int wz = (cz << 4) + lz;
                            long dz = wz - bz;
                            for (int lx = 0; lx < 16; lx++) {
                                if (!sec.m_62982_(lx, ly, lz).m_60713_(target)) {
                                    continue;
                                }
                                int wx = (cx << 4) + lx;
                                long dx = wx - bx;
                                long d2 = dx * dx + dy * dy + dz * dz;
                                if (d2 > r2 || n >= MAX_FOUND) {
                                    continue;
                                }
                                out[n * 4] = wx + 0.5;
                                out[n * 4 + 1] = wy + 0.5;
                                out[n * 4 + 2] = wz + 0.5;
                                out[n * 4 + 3] = d2;
                                n++;
                                scanned++;
                            }
                        }
                    }
                }
            }
        }
        return java.util.Arrays.copyOf(out, n * 4);
    }

    /** One wave of a bloom: flares (first wave only) and sparks at the chosen blocks near enough to the camera. */
    private static void burst(Minecraft mc, ClientLevel level, Bloom bloom, boolean first) {
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        boolean decreased = status == ParticleStatus.DECREASED;
        ParticleEngine engine = mc.f_91061_;
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        RandomSource r = level.f_46441_;
        for (int i = 0; i < bloom.n; i++) {
            if (decreased && (i & 1) == 1) {
                continue;
            }
            double x = bloom.at[i * 3];
            double y = bloom.at[i * 3 + 1];
            double z = bloom.at[i * 3 + 2];
            if (cam.m_82531_(x, y, z) > MAX_VIEW * MAX_VIEW) {
                continue;
            }
            if (first) {
                AirParticle flare = AirParticle.make(level, x, y, z, 0, 0, 0, AirStyles.BLOOM_FLARE, AirParticle.KIND_MOTE);
                if (flare != null) {
                    engine.m_107344_(flare);
                    bloomed++;
                }
            }
            int sparks = first ? (decreased ? 2 : 3 + r.m_188503_(3)) : (decreased ? (r.m_188503_(2)) : 1 + r.m_188503_(2));
            for (int k = 0; k < sparks; k++) {
                double vx = r.m_188583_() * 0.08;
                double vy = r.m_188583_() * 0.08 + 0.03;
                double vz = r.m_188583_() * 0.08;
                AirParticle spark = AirParticle.make(level, x + (r.m_188500_() - 0.5) * 0.9, y + (r.m_188500_() - 0.5) * 0.9,
                        z + (r.m_188500_() - 0.5) * 0.9, vx, vy, vz, AirStyles.BLOOM_SPARK, AirParticle.KIND_GLINT);
                if (spark != null) {
                    engine.m_107344_(spark);
                }
            }
        }
    }
}
