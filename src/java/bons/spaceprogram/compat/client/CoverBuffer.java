package bons.spaceprogram.compat.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexBuffer;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;

/**
 * 2.8.10 (B1): draws the engines' flames, light and smoke through a shader pack's eyes program without two things that
 * program does behind our back.
 *
 * <p>Its blend. Iris and Oculus give a pack's gbuffers_spidereyes program (Minecraft's eyes shader, the only one that takes
 * our soft unlit puffs without cutting everything under alpha 0.1) a blend of their own, SRC_ALPHA + ONE, whenever the pack
 * does not name one, and they lock it while the program is bound: whatever RenderSystem.blendFunc was told is put off until
 * afterwards. So the engines' puffs only ever added light: white steam burned out over Jupiter's bright ground, the dark
 * smoke in the giants' gas was not there at all, and steam at night was gone. {@link #cover} draws really alpha-blended.
 *
 * <p>Its other outputs. The program was written for eyes, which are solid: besides the picture it overwrites the pack's
 * record of the surface behind (Complementary: smoothness, material, sky light), whatever the alpha. A see-through flame or
 * its light on the ground so wiped the floor's shine: the sky's reflection was missing in soft-edged brown patches around
 * every engine. Here only the picture is written; the pack's records stay those of the surface behind.
 *
 * <p>2.14.0 (bug sweep T20): its particle program's cut. A shader mod drops every fragment of a particle under alpha 0.1, as
 * Minecraft's own shader does, unless the pack says otherwise, so haze, dust clouds and the glow over the Moon's horizon had
 * hard edges. The number is a uniform of the program: {@link #soft} draws with a lower one, in the pack's own light. The
 * pack's records of the surface behind stay as they are here too: a hardly visible fringe would count as a surface.
 *
 * <p>2.14.0 (bug sweep T23): Bons Space Sky, our addition to the owner's pack, draws the planets' skies itself and throws away
 * what Cosmic Horizons draws of its own: every fragment of the particle program further away than 0.97 render distances, and
 * those round a sun from a quarter of it on. It took a storm's front for that too: a circle was cut out of the wall, growing
 * with it as it came. A soft batch is told to the program {@link #CLOSE} times as far away as it is, and as much larger by the
 * projection: every pixel and every depth comes out the same, and only that filter, which asks for the place itself, sees it
 * close by. Other packs take the place for their fog, so theirs is left alone.
 *
 * <p>{@link VertexBuffer#drawWithShader} binds the program, calls {@link #draw} and unbinds it, so both are set here,
 * inside, directly on OpenGL, and put back to what they were before the program is left: neither Minecraft's nor the shader
 * mod's own record of the state is touched. What they were is asked once per program (asking makes the driver wait).
 */
public final class CoverBuffer extends VertexBuffer {
    // what OpenGL calls them (Minecraft names no constants for asking)
    private static final int BLEND_DST_RGB = 0x80C8;
    private static final int BLEND_SRC_RGB = 0x80C9;
    private static final int BLEND_DST_ALPHA = 0x80CA;
    private static final int BLEND_SRC_ALPHA = 0x80CB;
    private static CoverBuffer it;
    private static boolean covering;
    /** What Iris and Oculus call the cut, and how little alpha still shows in a soft batch (one step of 255). */
    private static final String CUT = "iris_currentAlphaTest";
    private static final float LEAST = 0.004F;
    private static boolean softly;
    /** How far away a soft batch says it is, of what it is, where the pack holds our sky's filter (T23): 1 / 64. */
    private static final float CLOSE = 1F / 64F;

    /** What a program came with. */
    private static final class Before {
        private final int srcRgb = GlStateManager._getInteger(BLEND_SRC_RGB);
        private final int dstRgb = GlStateManager._getInteger(BLEND_DST_RGB);
        private final int srcAlpha = GlStateManager._getInteger(BLEND_SRC_ALPHA);
        private final int dstAlpha = GlStateManager._getInteger(BLEND_DST_ALPHA);
        /** The pack switches blending off for its eyes program (Photon does): switched on here, or a flame is a solid shape. */
        private final boolean blendOff = !GL30C.glIsEnabledi(GL11C.GL_BLEND, 0);   // every batch switches blending on before it draws
        private final int outputs = Math.min(8, GlStateManager._getInteger(GL20C.GL_MAX_DRAW_BUFFERS));
        /** Whether red, green, blue, alpha are written to the outputs after the first. */
        private final boolean[] writes = new boolean[4];
        /** The cut's place in the program and what the shader mod has set there; -1 = this program has none. */
        private final int cutAt;
        private final float cut;

        private Before() {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer four = stack.malloc(4);
                GL30C.glGetBooleani_v(GL11C.GL_COLOR_WRITEMASK, 1, four);
                for (int c = 0; c < 4; c++) {
                    writes[c] = four.get(c) != 0;
                }
            }
            int program = GlStateManager._getInteger(GL20C.GL_CURRENT_PROGRAM);
            cutAt = program == 0 ? -1 : GL20C.glGetUniformLocation(program, CUT);
            cut = cutAt < 0 ? 0F : GL20C.glGetUniformf(program, cutAt);
        }
    }

    /** Asked once per program; a program that is gone (another pack, F3 + T) takes its entry along. */
    private static final Map<ShaderInstance, Before> ASKED = new WeakHashMap<>();

    private CoverBuffer() {
        super(VertexBuffer.Usage.DYNAMIC);
    }

    /**
     * Draws the batch with the shader, textures and matrices RenderSystem holds, in the blend it has (light that adds);
     * without a shader pack simply as Minecraft does.
     */
    public static void glow(BufferBuilder batch) {
        if (AirEffects.shaderPackInUse()) {
            show(batch.m_231168_(), false);   // endOrDiscardIfEmpty
        } else {
            BufferUploader.m_231202_(batch.m_231175_());   // drawWithShader(end())
        }
    }

    /** Draws the batch so that it covers what is behind it by its alpha: it can darken too. */
    static void cover(BufferBuilder batch) {
        show(batch.m_231168_(), true);
        // what OpenGL had before was asked once, maybe during another blend: leave it as Minecraft's own record has it now
        // (every covering batch is begun with the default blend)
        GlStateManager.glBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA.value, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA.value,
                GlStateManager.SourceFactor.ONE.value, GlStateManager.DestFactor.ZERO.value);
    }

    /** Draws a batch of the particle program under a shader pack in the blend it has, soft to its edge. */
    static void soft(BufferBuilder batch) {
        softly = true;
        show(batch.m_231168_(), false);
        softly = false;
    }

    private static void show(BufferBuilder.RenderedBuffer batch, boolean cover) {
        if (batch == null) {
            return;   // nothing in it
        }
        if (it == null || it.m_231230_()) {   // isInvalid
            it = new CoverBuffer();
        }
        covering = cover;
        it.m_85921_();   // bind
        it.m_231221_(batch);   // upload
        Matrix4f view = RenderSystem.getModelViewMatrix();
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        if (softly && AirEffects.skyFilter()) {
            view = new Matrix4f().scaling(CLOSE).mul(view);
            projection = new Matrix4f(projection).scale(1F / CLOSE);
        }
        it.m_253207_(view, projection, RenderSystem.getShader());   // drawWithShader
        VertexBuffer.m_85931_();   // unbind
    }

    @Override
    public void m_166882_() {   // draw
        Before was = ASKED.computeIfAbsent(RenderSystem.getShader(), k -> new Before());
        for (int i = 1; i < was.outputs; i++) {
            GL30C.glColorMaski(i, false, false, false, false);
        }
        if (was.blendOff) {
            GL30C.glEnablei(GL11C.GL_BLEND, 0);
        }
        if (covering) {
            GlStateManager.glBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA.value, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA.value,
                    GlStateManager.SourceFactor.ONE.value, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA.value);
        }
        boolean lower = softly && was.cutAt >= 0 && was.cut > LEAST;
        if (lower) {
            GL20C.glUniform1f(was.cutAt, LEAST);
        }
        super.m_166882_();
        if (lower) {
            GL20C.glUniform1f(was.cutAt, was.cut);   // the shader mod remembers what it set and does not set it again
        }
        if (covering) {
            GlStateManager.glBlendFuncSeparate(was.srcRgb, was.dstRgb, was.srcAlpha, was.dstAlpha);
        }
        if (was.blendOff) {
            GL30C.glDisablei(GL11C.GL_BLEND, 0);
        }
        for (int i = 1; i < was.outputs; i++) {
            GL30C.glColorMaski(i, was.writes[0], was.writes[1], was.writes[2], was.writes[3]);
        }
    }
}
