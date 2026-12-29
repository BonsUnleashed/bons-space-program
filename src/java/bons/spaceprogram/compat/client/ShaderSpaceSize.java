package bons.spaceprogram.compat.client;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.worlds.SpaceSize;
import java.util.function.DoubleSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.lointain.cosmos.network.CosmosModVariables;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.Level;

/**
 * 2.14.0: tells shader packs how far apart this world's planets stand. A shader that draws the star systems itself has their
 * positions built in at size 1 (Bons Space Sky: lib/bss/systems.glsl) and would leave every planet, the sun's light and the
 * shadows where they were. Under Oculus every shader program can now ask for {@code uniform float bonsSpaceSize}: 1 = the
 * positions of Cosmic Horizons' data files, 2 = twice as far from the middle of the system. Without this mod it is 0, so a
 * shader takes {@code max(1.0, bonsSpaceSize)}. A program that does not ask for it pays nothing.
 *
 * <p>The number comes from the planet data Cosmic Horizons sends to every player ({@link SpaceSize#MARK} in each document),
 * so it is right on a server too and follows a change of the size at once.
 */
public final class ShaderSpaceSize {
    /** Part of the agreement with shader packs: never rename. */
    public static final String UNIFORM = "bonsSpaceSize";
    private static final Pattern SIZE = Pattern.compile("\"" + SpaceSize.MARK + "\"\\s*:\\s*([0-9.]+)");
    private static ListTag seen;
    private static int seenCount;
    private static double size = 1.0;
    private static boolean failed;

    private ShaderSpaceSize() {
    }

    /** Called while Oculus lists what a shader program can ask for (its camera values); {@code uniforms} is its UniformHolder. */
    public static void offer(Object uniforms) {
        try {
            ClassLoader loader = uniforms.getClass().getClassLoader();
            Class<?> holder = Class.forName("net.irisshaders.iris.gl.uniform.UniformHolder", false, loader);
            Class<?> when = Class.forName("net.irisshaders.iris.gl.uniform.UniformUpdateFrequency", true, loader);
            holder.getMethod("uniform1f", when, String.class, DoubleSupplier.class)
                    .invoke(uniforms, when.getField("PER_TICK").get(null), UNIFORM, (DoubleSupplier) ShaderSpaceSize::now);
        } catch (ReflectiveOperationException | LinkageError e) {
            if (!failed) {
                failed = true;
                BonsSpaceProgram.LOG.warn("Bons Space Program [compat]: shaders cannot be told the size of space ({}); in a world whose space is "
                        + "larger than 1 a shader that draws the planets itself shows them in the wrong place", e.toString());
            }
        }
    }

    /** The size of space of the world on screen (render thread, at most once a tick per program). */
    static double now() {
        Level level = Minecraft.m_91087_().f_91073_;
        if (level == null) {
            return 1.0;
        }
        ListTag docs = CosmosModVariables.WorldVariables.get(level).datapack;
        if (docs != seen || docs.size() != seenCount) {
            double was = size;
            size = read(docs);
            seen = docs;
            seenCount = docs.size();
            if (size != was) {
                BonsSpaceProgram.LOG.info("Bons Space Program [compat]: shaders draw this world's planets at space size {}", size);
            }
        }
        return size;
    }

    private static double read(ListTag docs) {
        for (int i = 0; i < docs.size(); i++) {
            Matcher m = SIZE.matcher(docs.m_128778_(i));
            if (m.find()) {
                try {
                    return Math.max(1.0, Double.parseDouble(m.group(1)));
                } catch (NumberFormatException notANumber) {
                    return 1.0;
                }
            }
        }
        return 1.0;
    }
}
