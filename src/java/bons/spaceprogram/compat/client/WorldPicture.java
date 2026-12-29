package bons.spaceprogram.compat.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL30C;

/**
 * 2.14.0 (bug sweep T15): light under "Fabulous" graphics. There the particles and the weather each have a picture of their own,
 * which is laid over the world by its alpha when everything is drawn, and light has no alpha: with some it darkens what is
 * behind it, with next to none its faint rim is left out along a sharp line. So what only adds light goes straight onto the
 * world's own picture ({@link #in}, {@link #out}). After that last step the world's depth is gone: whatever is drawn then
 * needs it back ({@link #depth}), or, like the engines' flames, it is nowhere to be seen.
 */
public final class WorldPicture {
    private static int was = -1;

    private WorldPicture() {
    }

    private static boolean layers() {
        return Minecraft.m_91085_() && !AirEffects.shaderPackInUse();   // useShaderTransparency: "Fabulous"
    }

    /** From here on drawing goes onto the world's own picture, whichever the stage's is. */
    static void in() {
        if (was < 0 && layers()) {
            was = GlStateManager.getBoundFramebuffer();
            Minecraft.m_91087_().m_91385_().m_83947_(false);   // getMainRenderTarget().bindWrite
        }
    }

    static void out() {
        if (was >= 0) {
            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, was);
            was = -1;
        }
    }

    /** After the level: the depth of the world and its water, which their picture still has. Minecraft wipes it again for the hand. */
    public static void depth() {
        Minecraft mc = Minecraft.m_91087_();
        RenderTarget water = layers() ? mc.f_91060_.m_109828_() : null;   // levelRenderer.getTranslucentTarget
        if (water != null) {
            mc.m_91385_().m_83945_(water);    // copyDepthFrom, which leaves no picture bound
            mc.m_91385_().m_83947_(false);
        }
    }
}
