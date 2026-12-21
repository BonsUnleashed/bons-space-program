package bons.spaceprogram.compat;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 2.6.8 (space sweep 5 T2; first written for 2.6.5, which was parked): the client keys of the title-screen shader build
 * (compat/client/ShaderWarmup), in bons_space_program-client.toml [shaders]. No client classes here: the config spec is
 * built on both sides.
 */
public final class ShaderWarmupConfig {
    /** One world per shader folder of the pack in use (dimension.properties: world_sol, world_space, world_planet, the
     *  three other star systems, world-1, world1); the Overworld's are built at the title screen by Oculus itself. */
    public static final List<String> DEFAULT_WORLDS = List.of("cosmos:solar_system", "cosmos:earth_moon", "cosmos:marslands",
            "cosmos:alpha_system", "cosmos:b_1400_centauri", "cosmos:gaia_bh_1", "minecraft:the_nether", "minecraft:the_end");
    private static ForgeConfigSpec.BooleanValue ENABLED;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> WORLDS;

    private ShaderWarmupConfig() {
    }

    public static void define(ForgeConfigSpec.Builder b) {
        ENABLED = b.comment("With a shader pack on (Oculus), build the shaders of the worlds below once at the title screen after the",
                        "shader configuration changed (pack, its options, the graphics driver, Distant Horizons on or off). The",
                        "graphics driver keeps what it compiled, so entering one of those worlds later takes seconds instead of",
                        "the 20-30 s a first visit took (the screen freezes while a world's shaders are built). Each world adds",
                        "that time once at the title screen, with a progress line. false = build each world on first entry.")
                .define("build_at_title_screen", true);
        WORLDS = b.comment("The worlds to build, one per shader folder of the pack (dimension ids).")
                .defineList("worlds", DEFAULT_WORLDS, o -> o instanceof String s && ResourceLocation.m_135820_(s) != null);
    }

    public static boolean enabled() {
        try {
            return ENABLED == null || ENABLED.get();
        } catch (IllegalStateException e) {
            return true;   // client config not loaded yet: the default
        }
    }

    public static List<String> worlds() {
        try {
            return WORLDS == null ? DEFAULT_WORLDS : List.copyOf(WORLDS.get());
        } catch (IllegalStateException e) {
            return DEFAULT_WORLDS;
        }
    }
}
