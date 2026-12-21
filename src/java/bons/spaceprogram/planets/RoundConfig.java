package bons.spaceprogram.planets;

import net.minecraftforge.common.ForgeConfigSpec;

/** [planets] sections. Client: how the spheres are drawn. Common: whether entering a planet follows the sphere (both sides read it). */
public final class RoundConfig {
    private static ForgeConfigSpec.BooleanValue ROUND;
    private static ForgeConfigSpec.IntValue MAX_SEGMENTS;
    private static ForgeConfigSpec.IntValue RING_SEGMENTS;
    private static ForgeConfigSpec.IntValue STATIC_SEGMENTS;
    private static ForgeConfigSpec.BooleanValue TRUE_LIGHTING;
    private static ForgeConfigSpec.IntValue CACHE_VERTICES;
    private static ForgeConfigSpec.BooleanValue SPHERE_COLLISION;

    public static void defineClient(ForgeConfigSpec.Builder c) {
        ROUND = c.comment("Draw Cosmic Horizons planets, moons, suns, clouds and atmospheres as spheres instead of cubes.")
                .define("round_planets", true);
        MAX_SEGMENTS = c.comment("Most subdivisions per cube face edge for a planet that fills the screen (4 x this many edges around it).",
                        "The detail follows the planet's size on screen; far planets use 4 to 8. Shaders light every flat triangle on",
                        "its own, so a close planet needs fine triangles to look smooth.")
                .defineInRange("max_segments", 96, 8, 128);
        RING_SEGMENTS = c.comment("Subdivisions of each of the 4 sides of a planet ring (4 x this many edges around it).")
                .defineInRange("ring_segments", 48, 8, 128);
        STATIC_SEGMENTS = c.comment("Subdivisions for planets in the planet selector, the sky of a planet and projector holograms.")
                .defineInRange("menu_and_sky_segments", 24, 4, 64);
        TRUE_LIGHTING = c.comment("Light each point of a planet with Cosmic Horizons' own sun formula (a clean day/night line).",
                        "Off: blend Cosmic Horizons' eight corner values across the sphere instead.")
                .define("true_lighting", true);
        CACHE_VERTICES = c.comment("Video memory budget for finished spheres, in vertices (16 to 24 bytes each).")
                .defineInRange("cache_vertices", 4_000_000, 250_000, 32_000_000);
    }

    public static void defineCommon(ForgeConfigSpec.Builder s) {
        SPHERE_COLLISION = s.comment("Enter a planet when you touch the round planet, not its old cube (Cosmic Horizons on foot and in rockets;",
                        "ships follow [ships] sphere_planet_collision in the server file). Set the same value on the server and every client.")
                .define("sphere_collision", true);
    }

    private RoundConfig() {
    }

    public static boolean round() {
        return get(ROUND, true);
    }

    public static int maxSegments() {
        return get(MAX_SEGMENTS, 96);
    }

    public static int ringSegments() {
        return get(RING_SEGMENTS, 48);
    }

    public static int staticSegments() {
        return get(STATIC_SEGMENTS, 24);
    }

    public static boolean trueLighting() {
        return get(TRUE_LIGHTING, true);
    }

    public static int cacheVertices() {
        return get(CACHE_VERTICES, 4_000_000);
    }

    public static boolean sphereCollision() {
        return get(SPHERE_COLLISION, true);
    }

    private static <T> T get(ForgeConfigSpec.ConfigValue<T> value, T fallback) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return fallback;
        }
    }
}
