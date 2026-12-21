package bons.spaceprogram.worlds;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.6.0 (space sweep 4, C3): what a meteor field's rocks are made of and how they are shaped. A rock is a noisy
 * ellipsoid; everything about it (axes, surface, which block goes where) is a hash of its seed and the block position, so
 * a rock cut by chunk borders is the same rock whichever chunk is generated first.
 *
 * <p>The three Third Kind kinds use the rock of its Earth meteors (aetheric: polished basalt + calcite, cinder: basalt +
 * polished basalt, pelagic: polished basalt + tuff) with their nodules inside; IRON rocks are plain ore-bearing deepslate
 * and tuff. A block id that is missing falls back to the kind's first crust block.
 */
final class MeteorRocks {
    private MeteorRocks() {
    }

    /** A rock's centre, size, kind and seed (all its shape and blocks follow from these). */
    record Rock(int x, int y, int z, float radius, Kind kind, long seed) {
    }

    enum Kind {
        AETHERIC("aetheric",
                new String[] {"minecraft:polished_basalt", "minecraft:calcite"}, new int[] {70, 30},
                new String[] {"minecraft:calcite", "minecraft:polished_basalt", "minecraft:smooth_basalt", "minecraft:amethyst_block",
                        "minecraft:deepslate_iron_ore", "minecraft:deepslate_diamond_ore", "bons_space_program:aetheric_nodule"},
                new int[] {5170, 2000, 1000, 800, 1000, 20, 80}),
        CINDER("cinder",
                new String[] {"minecraft:basalt", "minecraft:polished_basalt"}, new int[] {60, 40},
                new String[] {"minecraft:blackstone", "minecraft:basalt", "minecraft:magma_block", "minecraft:polished_blackstone",
                        "minecraft:deepslate_gold_ore", "minecraft:deepslate_redstone_ore", "minecraft:gilded_blackstone",
                        "bons_space_program:cinder_nodule"},
                new int[] {3600, 2600, 1200, 900, 600, 600, 220, 80}),
        PELAGIC("pelagic",
                new String[] {"minecraft:polished_basalt", "minecraft:tuff"}, new int[] {60, 40},
                new String[] {"minecraft:tuff", "minecraft:packed_ice", "minecraft:polished_basalt", "minecraft:deepslate_copper_ore",
                        "minecraft:blue_ice", "minecraft:deepslate_lapis_ore", "minecraft:prismarine", "bons_space_program:pelagic_nodule"},
                new int[] {4120, 1800, 1000, 900, 600, 600, 400, 80}),
        IRON("iron",
                new String[] {"minecraft:tuff", "minecraft:deepslate", "minecraft:cobbled_deepslate"}, new int[] {45, 35, 20},
                new String[] {"minecraft:deepslate", "minecraft:tuff", "minecraft:deepslate_iron_ore", "minecraft:deepslate_copper_ore",
                        "minecraft:deepslate_gold_ore", "minecraft:raw_iron_block", "minecraft:deepslate_diamond_ore"},
                new int[] {4500, 1590, 2400, 1200, 250, 40, 20});

        final String id;
        private final String[] crustIds;
        private final int[] crustWeights;
        private final String[] coreIds;
        private final int[] coreWeights;
        private volatile Palette crust;
        private volatile Palette core;

        Kind(String id, String[] crustIds, int[] crustWeights, String[] coreIds, int[] coreWeights) {
            this.id = id;
            this.crustIds = crustIds;
            this.crustWeights = crustWeights;
            this.coreIds = coreIds;
            this.coreWeights = coreWeights;
        }

        /** The kinds a field can be built around (each field also holds IRON rocks). */
        static final Kind[] MAIN = {AETHERIC, CINDER, PELAGIC};

        BlockState block(double depth, long hash) {
            Palette p = depth < CRUST ? crust() : core();
            return p.pick(hash);
        }

        private Palette crust() {
            Palette p = crust;
            if (p == null) {
                p = new Palette(crustIds, crustWeights, null);
                crust = p;
            }
            return p;
        }

        private Palette core() {
            Palette p = core;
            if (p == null) {
                p = new Palette(coreIds, coreWeights, crust().states[0]);
                core = p;
            }
            return p;
        }
    }

    /** Depth below the surface (blocks) above which a block is crust. */
    static final double CRUST = 1.4;
    /** Surface relief: the surface lies between (1 - RELIEF) and (1 + RELIEF) times the radius. */
    static final double RELIEF = 0.30;

    /** Weighted block states, resolved once from their ids (registries are frozen when worldgen runs). */
    private static final class Palette {
        final BlockState[] states;
        final int[] cumulative;
        final int total;

        Palette(String[] ids, int[] weights, BlockState fallback) {
            states = new BlockState[ids.length];
            cumulative = new int[ids.length];
            int sum = 0;
            for (int i = 0; i < ids.length; i++) {
                ResourceLocation id = new ResourceLocation(ids[i]);
                Block b = ForgeRegistries.BLOCKS.containsKey(id) ? ForgeRegistries.BLOCKS.getValue(id) : null;
                states[i] = b != null && b != Blocks.f_50016_ ? b.m_49966_()
                        : fallback != null ? fallback : Blocks.f_50069_.m_49966_();
                sum += weights[i];
                cumulative[i] = sum;
            }
            total = sum;
        }

        BlockState pick(long hash) {
            int u = (int) Long.remainderUnsigned(hash, total);
            for (int i = 0; i < cumulative.length; i++) {
                if (u < cumulative[i]) {
                    return states[i];
                }
            }
            return states[states.length - 1];
        }
    }

    /** One rock's shape: axis stretch and surface noise from its seed. */
    static final class Shape {
        final Rock rock;
        final double ax;
        final double ay;
        final double az;

        Shape(Rock rock) {
            this.rock = rock;
            this.ax = 0.78 + 0.44 * unit(mix(rock.seed() ^ 0x51L));
            this.ay = 0.70 + 0.40 * unit(mix(rock.seed() ^ 0x52L));
            this.az = 0.78 + 0.44 * unit(mix(rock.seed() ^ 0x53L));
        }

        /** Half size of the box that holds the whole rock, per axis. */
        int halfX() {
            return (int) Math.ceil(rock.radius() * ax * (1.0 + RELIEF)) + 1;
        }

        int halfY() {
            return (int) Math.ceil(rock.radius() * ay * (1.0 + RELIEF)) + 1;
        }

        int halfZ() {
            return (int) Math.ceil(rock.radius() * az * (1.0 + RELIEF)) + 1;
        }

        /** Positive inside the rock: about the depth below its surface in blocks. */
        double depth(int x, int y, int z) {
            double dx = (x - rock.x()) / ax;
            double dy = (y - rock.y()) / ay;
            double dz = (z - rock.z()) / az;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            long s = rock.seed();
            double n = 0.65 * noise(s, x * 0.21, y * 0.21, z * 0.21) + 0.35 * noise(s ^ 0x9E3779B97F4A7C15L, x * 0.47, y * 0.47, z * 0.47);
            return rock.radius() * (1.0 + RELIEF * n) - d;
        }

        /** The block hash at a position (picks the palette entry). */
        long blockHash(int x, int y, int z) {
            return mix(rock.seed() * 31L + (x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L));
        }
    }

    /** 3D value noise in [-1, 1] (smoothstep-interpolated lattice of hashed values). */
    static double noise(long seed, double x, double y, double z) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int z0 = (int) Math.floor(z);
        double fx = smooth(x - x0);
        double fy = smooth(y - y0);
        double fz = smooth(z - z0);
        double c000 = lattice(seed, x0, y0, z0);
        double c100 = lattice(seed, x0 + 1, y0, z0);
        double c010 = lattice(seed, x0, y0 + 1, z0);
        double c110 = lattice(seed, x0 + 1, y0 + 1, z0);
        double c001 = lattice(seed, x0, y0, z0 + 1);
        double c101 = lattice(seed, x0 + 1, y0, z0 + 1);
        double c011 = lattice(seed, x0, y0 + 1, z0 + 1);
        double c111 = lattice(seed, x0 + 1, y0 + 1, z0 + 1);
        double x00 = c000 + (c100 - c000) * fx;
        double x10 = c010 + (c110 - c010) * fx;
        double x01 = c001 + (c101 - c001) * fx;
        double x11 = c011 + (c111 - c011) * fx;
        double y0v = x00 + (x10 - x00) * fy;
        double y1v = x01 + (x11 - x01) * fy;
        return y0v + (y1v - y0v) * fz;
    }

    private static double smooth(double f) {
        return f * f * (3.0 - 2.0 * f);
    }

    private static double lattice(long seed, int x, int y, int z) {
        return unit(mix(seed ^ x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L)) * 2.0 - 1.0;
    }

    /** SplitMix64's finaliser. */
    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** [0, 1) from a hash. */
    static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }
}
