package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.6.18 (space sweep 7 X13, "Small life that costs nothing"): the emitter of CritterParticle's small animals, once per
 * client tick. Only where there is life (the owner's standing calls: never Mars' surface, Pluto or the Moon; no life in open
 * space), each tied to its biome, its block, the light and the weather:
 * <ul>
 *   <li>glow gnats: Mars' aeronos cathedral (a Martian Hollow), from the sporelings themselves, any light;</li>
 *   <li>ash mites: Venus' four living biomes, from the floor around the player's boots while the player walks on solid
 *       ground; not while the acid storm rains (they hide);</li>
 *   <li>frost midges: Glacio's three biomes, from the aurora bells, mostly by night; not in the ice storm;</li>
 *   <li>deck fleas: the five gas giants, on cloud tops (a cloud block with air above), by day; not in Uranus' or Neptune's
 *       diamond rain.</li>
 * </ul>
 * Blocks are found the way Minecraft finds its ambient particle spots: 48 random cells a tick, clustered around the camera
 * (12 blocks across, 6 or 8 up and down); a hit spawns one small group, and the same block spawns again only after six
 * seconds. At most 40 alive (20 at Decreased particles), none at Minimal. Cost: 48 getBlockState a tick in those biomes,
 * the particles' own ticks, and a mite's two block reads per step.
 */
public final class SmallLife {
    private static final int CAP = 40;
    private static final int TRIES = 48;
    private static final ResourceLocation MARS = new ResourceLocation("cosmos", "marslands");
    private static final ResourceLocation VENUS = new ResourceLocation("cosmos", "venuslands");
    private static final ResourceLocation GLACIO = new ResourceLocation("cosmos", "glacio_lands");
    private static final ResourceLocation CATHEDRAL = new ResourceLocation("bons_space_program", "mars_aeronos_cathedral");
    /** The owner's lifeless worlds, never touched whatever their biomes say. */
    private static final Set<ResourceLocation> NEVER = Set.of(new ResourceLocation("cosmos", "earth_moon"),
            new ResourceLocation("cosmos", "plutowastelands"));
    private static final Set<ResourceLocation> VENUS_BIOMES = Set.of(new ResourceLocation("cosmos", "ashed_lands"),
            new ResourceLocation("cosmos", "scorching_lands"), new ResourceLocation("ad_astra", "infernal_venus_barrens"),
            new ResourceLocation("ad_astra", "venus_wastelands"));
    private static final Set<ResourceLocation> GLACIO_BIOMES = Set.of(new ResourceLocation("cosmos", "snowywastelands"),
            new ResourceLocation("ad_astra", "glacio_snowy_barrens"), new ResourceLocation("ad_astra", "glacio_ice_peaks"));
    /** Gas giant -> its two cloud blocks' name stem (art/gas.py) and the fleas' tint. */
    private static final Map<ResourceLocation, String> GIANTS = Map.of(new ResourceLocation("cosmos", "jupiterlands"), "jupiter",
            new ResourceLocation("cosmos", "saturn_lands"), "saturn", new ResourceLocation("cosmos", "uranus_lands"), "uranus",
            new ResourceLocation("cosmos", "neptune_lands"), "neptune", new ResourceLocation("cosmos", "j_1407blands"), "j1407b");
    private static final Map<String, float[]> FLEA_TINT = Map.of("jupiter", new float[] {1.0F, 0.94F, 0.84F},
            "saturn", new float[] {1.0F, 0.95F, 0.82F}, "uranus", new float[] {0.88F, 1.0F, 1.0F},
            "neptune", new float[] {0.86F, 0.91F, 1.0F}, "j1407b", new float[] {1.0F, 0.88F, 0.9F});
    private static final List<CritterParticle> ALIVE = new ArrayList<>();
    private static final Map<Long, Long> RECENT = new HashMap<>();
    private static final Map<String, Block[]> CLOUDS = new HashMap<>();
    private static Block sporeling;
    private static Block auroraBell;
    private static boolean resolved;
    private static final long[] GROUPS = new long[4];

    private SmallLife() {
    }

    static void reset() {
        ALIVE.clear();
        RECENT.clear();
    }

    static String report() {
        long groups = GROUPS[0] + GROUPS[1] + GROUPS[2] + GROUPS[3];
        return groups == 0 ? "" : "small life: groups gnats " + GROUPS[0] + ", mites " + GROUPS[1] + ", midges " + GROUPS[2] + ", fleas "
                + GROUPS[3] + " (" + CritterParticle.made() + " animals)";
    }

    private static Block block(String path) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bons_space_program", path));
        return b == null || b == Blocks.f_50016_ ? null : b;
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        sporeling = block("sporeling");
        auroraBell = block("aurora_bell");
        for (String planet : GIANTS.values()) {
            CLOUDS.put(planet, new Block[] {block(planet + "_cloud"), block(planet + "_deep_cloud")});
        }
    }

    private static boolean is(BlockState s, Block[] blocks) {
        for (Block b : blocks) {
            if (b != null && s.m_60713_(b)) {
                return true;
            }
        }
        return false;
    }

    static void tick(Minecraft mc, ClientLevel level) {
        if (!CompatConfig.smallLife() || mc.m_91104_()) {
            return;
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL || CritterParticle.sprites == null) {
            return;
        }
        ALIVE.removeIf(p -> !p.m_107276_());
        int cap = status == ParticleStatus.DECREASED ? CAP / 2 : CAP;
        if (ALIVE.size() >= cap) {
            return;
        }
        ResourceLocation dim = level.m_46472_().m_135782_();
        if (NEVER.contains(dim)) {
            return;
        }
        resolve();
        long now = level.m_46467_();
        if ((now & 31) == 0) {
            RECENT.values().removeIf(t -> t < now);
        }
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        BlockPos at = BlockPos.m_274446_(cam);
        ResourceLocation biome = level.m_204166_(at).m_203543_().map(ResourceKey::m_135782_).orElse(null);
        boolean storm = level.m_46722_(1.0F) > 0.2F;
        float day = level.m_104805_(1.0F);   // 0.2 at night .. 1 at noon
        RandomSource r = level.f_46441_;
        String giant = GIANTS.get(dim);
        if (MARS.equals(dim)) {
            if (CATHEDRAL.equals(biome) && sporeling != null) {
                fromBlocks(level, at, r, new Block[] {sporeling}, 6, now, CritterParticle.GNAT, cap, 0.2F, null);
            }
        } else if (VENUS.equals(dim)) {
            if (biome != null && VENUS_BIOMES.contains(biome) && !storm) {
                mites(mc, level, r, cap);
            }
        } else if (GLACIO.equals(dim)) {
            if (biome != null && GLACIO_BIOMES.contains(biome) && !storm && auroraBell != null) {
                fromBlocks(level, at, r, new Block[] {auroraBell}, 6, now, CritterParticle.MIDGE, cap, day < 0.5F ? 0.5F : 0.15F, null);
            }
        } else if (giant != null && !storm && day > 0.35F) {
            fromBlocks(level, at, r, CLOUDS.get(giant), 8, now, CritterParticle.FLEA, cap, 0.12F, giant);
        }
    }

    /** Up to TRIES cells around the camera; the first one holding the block (a cloud top for fleas) spawns a group. */
    private static void fromBlocks(ClientLevel level, BlockPos at, RandomSource r, Block[] blocks, int up, long now, int kind, int cap,
                                   float chance, String giant) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < TRIES; i++) {
            pos.m_122178_(at.m_123341_() + r.m_188503_(12) - r.m_188503_(12), at.m_123342_() + r.m_188503_(up) - r.m_188503_(up),
                    at.m_123343_() + r.m_188503_(12) - r.m_188503_(12));
            if (!is(level.m_8055_(pos), blocks)) {
                continue;
            }
            if (kind == CritterParticle.FLEA && !level.m_8055_(pos.m_7494_()).m_60795_()) {
                continue;   // a cloud top only: air above
            }
            long key = pos.m_121878_();
            if (RECENT.containsKey(key) || r.m_188501_() > chance) {
                return;
            }
            RECENT.put(key, now + 120);
            spawn(level, pos.m_123341_(), pos.m_123342_(), pos.m_123343_(), kind, cap, r, giant, blocks);
            return;
        }
    }

    private static void add(CritterParticle p) {
        if (p != null) {
            Minecraft.m_91087_().f_91061_.m_107344_(p);   // particleEngine.add: within 12 blocks of the camera anyway
            ALIVE.add(p);
        }
    }

    private static void spawn(ClientLevel level, int x, int y, int z, int kind, int cap, RandomSource r, String giant, Block[] blocks) {
        int room = cap - ALIVE.size();
        switch (kind) {
            case CritterParticle.GNAT -> {
                int n = Math.min(room, 2 + r.m_188503_(2));
                for (int i = 0; i < n; i++) {
                    add(CritterParticle.gnat(level, x + 0.5, y + 0.55 + r.m_188500_() * 0.6, z + 0.5));
                }
            }
            case CritterParticle.MIDGE -> {
                int n = Math.min(room, 3 + r.m_188503_(3));
                double ay = y + 1.1 + r.m_188500_() * 0.6;
                for (int i = 0; i < n; i++) {
                    add(CritterParticle.midge(level, x + 0.5, ay, z + 0.5));
                }
            }
            default -> {   // FLEA, on the cloud's top face
                int n = Math.min(room, 1 + r.m_188503_(2));
                for (int i = 0; i < n; i++) {
                    add(CritterParticle.flea(level, x + 0.15 + r.m_188500_() * 0.7, y + 1.0, z + 0.15 + r.m_188500_() * 0.7,
                            FLEA_TINT.get(giant), blocks));
                }
            }
        }
        GROUPS[kind == CritterParticle.GNAT ? 0 : kind == CritterParticle.MIDGE ? 2 : 3]++;
    }

    /** Ash mites: a walking player's boots startle one or two on the floor ahead and to the sides; they run away from the player. */
    private static void mites(Minecraft mc, ClientLevel level, RandomSource r, int cap) {
        LocalPlayer player = mc.f_91074_;
        if (player == null || !player.m_20096_()) {   // onGround
            return;
        }
        double mx = player.m_20185_() - player.f_19854_;
        double mz = player.m_20189_() - player.f_19856_;
        double moved = Math.sqrt(mx * mx + mz * mz);
        if (moved < 0.03 ? r.m_188503_(60) != 0 : r.m_188501_() > 0.3F) {
            return;   // mostly while walking
        }
        double heading = moved < 0.03 ? r.m_188500_() * Math.PI * 2.0 : Math.atan2(mz, mx);
        int n = Math.min(cap - ALIVE.size(), 1 + r.m_188503_(2));
        int feet = (int) Math.floor(player.m_20186_() + 0.01);
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        int made = 0;
        for (int i = 0; i < n * 3 && made < n; i++) {
            double a = heading + (r.m_188500_() - 0.5) * 2.6;   // ahead and to the sides (about 75 degrees either way)
            double d = 0.8 + r.m_188500_() * 1.7;
            double x = player.m_20185_() + Math.cos(a) * d;
            double z = player.m_20189_() + Math.sin(a) * d;
            cell.m_122169_(x, feet + 0.05, z);
            BlockState in = level.m_8055_(cell);
            if (in.m_280555_()) {   // blocksMotion: not a floor cell
                continue;
            }
            BlockPos below = cell.m_7495_();
            if (!level.m_8055_(below).m_60783_(level, below, Direction.UP)) {   // isFaceSturdy
                continue;
            }
            ResourceLocation b = level.m_204166_(cell).m_203543_().map(ResourceKey::m_135782_).orElse(null);
            if (b == null || !VENUS_BIOMES.contains(b)) {
                continue;
            }
            double ax = x - player.m_20185_();
            double az = z - player.m_20189_();
            double turn = (r.m_188500_() - 0.5) * 0.9;   // away from the boots, give or take 25 degrees
            double c = Math.cos(turn);
            double s = Math.sin(turn);
            add(CritterParticle.mite(level, x, feet, z, ax * c - az * s, ax * s + az * c));
            made++;
        }
        if (made > 0) {
            GROUPS[1]++;
        }
    }
}
