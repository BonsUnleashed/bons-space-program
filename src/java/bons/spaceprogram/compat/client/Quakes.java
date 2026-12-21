package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.compat.CompatNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 2.6.18 (space sweep 7 A17 d, lane air_big): quakes and rockfalls on the Moon and Mercury (planet_sky_events; the
 * server sends one SkyEvent QUAKE to every player of the world). On each client: a low thump felt through the suit and a
 * rumble of rocks, the view trembling for the quake's length (through Bons Shake Dial, PlanetShake), and dust and
 * pebbles pouring off the nearest rims and terrace edges: up to 16 places within 28 blocks where the ground drops 3 (was
 * 4 before the photo review) or more blocks within 2 (found once, from the heightmap, when the quake starts), and grey
 * puffs jumping off open ground near the camera (at most 6 a tick, fading with the quake), shed vanilla falling dust and block crumbs
 * of their own block, strongest at the start, with a few rockfall sounds. Nothing moves: no block falls or breaks.
 * Budget: 48 heightmap reads at the start, then at most 16 x 3 particles a tick for 2 to 4 s.
 */
public final class Quakes {
    private static final int MAX_EDGES = 16;
    private static final List<Edge> EDGES = new ArrayList<>();
    private static int left;
    private static int length;
    private static float power;
    private static int sounds;
    private static long quakes;
    private static long crumbs;

    private record Edge(int x, int y, int z, BlockState state, float ox, float oz) {
    }

    private Quakes() {
    }

    static void reset() {
        left = 0;
        EDGES.clear();
    }

    static String report() {
        return quakes == 0 ? "" : "quakes " + quakes + " (rim crumbs " + crumbs + ")";
    }

    /** SkyEvent QUAKE (SkyClient). */
    static void start(ClientLevel level, CompatNetwork.SkyEvent ev) {
        if (!CompatConfig.quakeEffects() || SkyClient.pluto(level)) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        length = Math.max(20, ev.length());
        left = length;
        power = Math.max(0.2F, Math.min(1F, ev.power()));
        sounds = 0;
        quakes++;
        RandomSource r = RandomSource.m_216335_(ev.seed());
        AirSounds.flat("ground.quake.thump", SoundSource.AMBIENT, 0.35F + 0.45F * power, 0.5F + 0.08F * r.m_188501_(), 0);
        AirSounds.flat("ground.quake.thump", SoundSource.AMBIENT, 0.2F + 0.25F * power, 0.55F + 0.08F * r.m_188501_(), 6 + r.m_188503_(8));
        AirSounds.flat("ground.quake.rumble", SoundSource.AMBIENT, 0.18F + 0.3F * power, 0.6F + 0.2F * r.m_188501_(), 2);
        PlanetShake.shake(0.5F + 0.7F * power, length / 20F);
        findEdges(level, mc.f_91063_.m_109153_().m_90583_(), r);
    }

    /** Where the ground drops near the camera (heightmap): rims and terrace edges, nearest first. */
    private static void findEdges(ClientLevel level, Vec3 cam, RandomSource r) {
        EDGES.clear();
        List<Edge> found = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 48; i++) {
            double a = r.m_188500_() * Math.PI * 2.0;
            double d = 6.0 + r.m_188500_() * 22.0;
            int x = Mth.m_14107_(cam.f_82479_ + Math.cos(a) * d);
            int z = Mth.m_14107_(cam.f_82481_ + Math.sin(a) * d);
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (top <= level.m_141937_() || Math.abs(top - cam.f_82480_) > 24.0) {
                continue;
            }
            int[][] around = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}};
            int best = 0;
            int bx = 0;
            int bz = 0;
            for (int[] o : around) {
                int t2 = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x + o[0], z + o[1]);
                if (top - t2 > best) {
                    best = top - t2;
                    bx = o[0];
                    bz = o[1];
                }
            }
            if (best < 3) {   // 2.6.18 photo review: 4 -> 3 (the Moon's terraces step 1-3 blocks; few rims dropped 4)
                continue;
            }
            pos.m_122178_(x, top - 1, z);
            BlockState s = level.m_8055_(pos);
            if (s.m_60795_() || !level.m_6425_(pos).m_76178_()) {
                continue;
            }
            found.add(new Edge(x, top, z, s, bx * 0.5F, bz * 0.5F));
        }
        found.sort((p, q) -> Double.compare(dist(p, cam), dist(q, cam)));
        for (int i = 0; i < Math.min(MAX_EDGES, found.size()); i++) {
            EDGES.add(found.get(i));
        }
    }

    private static double dist(Edge e, Vec3 cam) {
        double dx = e.x() + 0.5 - cam.f_82479_;
        double dz = e.z() + 0.5 - cam.f_82481_;
        return dx * dx + dz * dz;
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (left <= 0) {
            return;
        }
        left--;
        if (mc.m_91104_()) {
            return;
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        float k = (float) Math.pow(left / (float) length, 0.7) * (0.5F + 0.5F * power);
        RandomSource r = level.f_46441_;
        // 2.6.18 photo review (session B: a quake on flat terraces showed nothing): the loose regolith jumps too, little grey
        // puffs off open ground within 14 blocks, at most 6 a tick at the start (2 at Decreased particles)
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        // 2.6.18 photo review (session C4): 6 -> 10 a tick within 12 blocks, darker and bigger (AirStyles.ROCK_DUST)
        int puffs = Math.round((status == ParticleStatus.DECREASED ? 3F : 10F) * k);
        for (int i = 0; i < puffs; i++) {
            int x = Mth.m_14107_(cam.f_82479_) + r.m_188503_(25) - 12;
            int z = Mth.m_14107_(cam.f_82481_) + r.m_188503_(25) - 12;
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(top - cam.f_82480_) > 12.0) {
                continue;
            }
            AirParticle p = AirParticle.make(level, x + r.m_188500_(), top + 0.05, z + r.m_188500_(), (r.m_188500_() - 0.5) * 0.04,
                    0.05 + r.m_188500_() * 0.07, (r.m_188500_() - 0.5) * 0.04, AirStyles.ROCK_DUST, AirParticle.KIND_MOTE);
            if (p != null) {
                mc.f_91061_.m_107344_(p);
                crumbs++;
            }
        }
        if (EDGES.isEmpty()) {
            return;
        }
        int perEdge = status == ParticleStatus.DECREASED ? 1 : 3;
        for (Edge e : EDGES) {
            if (r.m_188501_() > 0.7F * k) {
                continue;
            }
            for (int i = 0; i < perEdge; i++) {
                double x = e.x() + 0.5 + e.ox() + (r.m_188500_() - 0.5) * 0.9;
                double z = e.z() + 0.5 + e.oz() + (r.m_188500_() - 0.5) * 0.9;
                double y = e.y() - 0.1 - r.m_188500_() * 1.2;
                level.m_7106_(new BlockParticleOption(ParticleTypes.f_123814_, e.state()), x, y, z, 0.0, 0.0, 0.0);   // falling dust
                if (r.m_188501_() < 0.5F) {
                    level.m_7106_(new BlockParticleOption(ParticleTypes.f_123794_, e.state()), x, e.y() + 0.05, z, e.ox() * 0.3, 0.05,
                            e.oz() * 0.3);   // a crumb of the rim, thrown over the edge
                }
                crumbs++;
            }
            if (sounds < 6 && r.m_188501_() < 0.05F * k) {
                sounds++;
                AirSounds.at("ground.rockfall", SoundSource.AMBIENT, 0.25F + 0.3F * k, 0.8F + 0.4F * r.m_188501_(), e.x() + 0.5, e.y(), e.z() + 0.5, 0);
            }
        }
    }
}
