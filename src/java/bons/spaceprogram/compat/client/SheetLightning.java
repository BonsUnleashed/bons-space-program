package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.AirSignals;
import bons.spaceprogram.compat.CompatConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;

/**
 * 2.6.18 (space sweep 7 MA7): sheet lightning inside Mars' dust storm, seen by this player alone (GasGiantSkies sends a
 * CompatNetwork.Flash; nothing exists on the server, nothing is struck). A flash is one to three quick pulses over about a
 * second, scaled by the haze the dust storm makes on this client:
 * <ul>
 *   <li>the fog colour pulses towards a warm white (ComputeFogColor, after the dust tint), so the haze itself lights up;</li>
 *   <li>at its brightest pulse the land flashes as under a bolt (Minecraft's sky flash, ClientLevel.setSkyFlashTime(2):
 *       full sky light for two ticks, which shows at night);</li>
 *   <li>without a shader pack a soft glow (one fan of additive triangles, AFTER_WEATHER, depth-tested so near terrain hides
 *       it) shows where in the haze the flash is.</li>
 * </ul>
 * No bolt, no sound. With a shader pack only the fog colour and the sky flash reach the picture, as far as the pack reads
 * them. Cost: one colour blend per fog setup while a flash lasts; the glow is 16 triangles in one draw.
 *
 * <p>2.6.18 round 8 (lane air_big; the lead's lightning frames: under the owner's pack no night frame changed by more than
 * 6 levels, without a pack +119): under the pack the fog colour reaches only Bons Space Sky's dust haze, which multiplies
 * it by the daylight (lib/bss/planetSky.glsl bsspDustHaze: fogColor x (0.12 + 0.88 smoothstep(sun height)), so 0.12 at
 * night), and the sky flash reaches only Minecraft's lightmap, which the pack does not use. So while a pulse is bright
 * (0.45 and up: one to three ticks a pulse) and a shader pack is in use, a FlashMarker stands at the flash point: the
 * pack's own lightning light (the one that follows a real bolt) lights the land around the flash. Without a pack nothing
 * changes. The haze itself lights up only if the pack's dust haze adds that light too (the shader step's part).
 */
public final class SheetLightning {
    private static final float[] TINT = {1.0F, 0.90F, 0.78F};
    private static final int SEGMENTS = 16;
    /** Round 8: the pulse brightness from which the shader pack's lightning light is on (FlashMarker). */
    private static final float MARKER_MIN = 0.45F;
    /** Round 8: the marker's entity id: negative, so never a server entity's. */
    static final int MARKER_ID = -1_904_221;
    private static FlashMarker marker;
    private static long markerTicks;
    private static int seen;
    private static int age = -1;
    private static final int[] AT = new int[3];
    private static final float[] AMP = new float[3];
    private static int pulses;
    private static double x;
    private static double y;
    private static double z;
    private static float bright;
    private static float brightO;
    private static long shown;
    private static long glows;

    private SheetLightning() {
    }

    static void reset() {
        age = -1;
        bright = brightO = 0F;
        seen = AirSignals.flashCount();
        marker = null;   // a world left or closing: it goes with its level (or by itself two ticks later: FlashMarker.tick)
    }

    static String report() {
        return shown == 0 ? "" : "sheet flashes " + shown + " (glow drawn in " + glows + " frames; the shader pack's lightning light on for "
                + markerTicks + " ticks)";
    }

    /** Round 8: the FlashMarker at the flash point while wanted (a bright pulse under a shader pack), else none. */
    private static void marker(ClientLevel level, boolean want) {
        if (want) {
            if (marker == null || marker.m_213877_() || marker.m_9236_() != level) {   // isRemoved, level()
                marker = new FlashMarker(level, MARKER_ID, x, y, z);
                level.m_104627_(MARKER_ID, marker);   // putNonPlayerEntity
            } else {
                marker.keep(x, y, z);
            }
            markerTicks++;
        } else if (marker != null) {
            if (!marker.m_213877_()) {
                marker.m_146870_();   // discard: out of the level at once
            }
            marker = null;
        }
    }

    static void tick(Minecraft mc, ClientLevel level) {
        int n = AirSignals.flashCount();
        if (n != seen) {
            seen = n;
            if (CompatConfig.sheetLightningFlashes()) {
                start(level.f_46441_);
            }
        }
        brightO = bright;
        if (age < 0) {
            bright = 0F;
            marker(level, false);
            return;
        }
        age++;
        float b = 0F;
        for (int i = 0; i < pulses; i++) {
            int dt = age - AT[i];
            if (dt >= 0) {
                b = Math.max(b, AMP[i] * (dt == 0 ? 0.65F : (float) Math.exp(-(dt - 1) / 2.2)));
            }
        }
        bright = b * haze();
        if (b > 0.85F && level.m_104819_() < 2) {
            level.m_6580_(2);   // setSkyFlashTime: the land flashes as under a bolt (two ticks)
        }
        // round 8: under a shader pack the land lights up through the pack's own lightning light
        marker(level, b >= MARKER_MIN && AirEffects.shaderPackInUse());
        if (age > AT[pulses - 1] + 14) {
            age = -1;
        }
    }

    private static void start(RandomSource random) {
        x = AirSignals.flashX();
        y = AirSignals.flashY();
        z = AirSignals.flashZ();
        pulses = 1 + random.m_188503_(3);
        AT[0] = 0;
        AMP[0] = 1.0F;
        for (int i = 1; i < pulses; i++) {
            AT[i] = AT[i - 1] + 3 + random.m_188503_(5);
            AMP[i] = 0.45F + random.m_188501_() * 0.5F;
        }
        age = 0;
        shown++;
    }

    /** The haze the flash lights: the dust storm on this client (the server flashes only from half strength on). */
    private static float haze() {
        return 0.4F + 0.6F * Math.min(1F, PlanetWeatherRenderer.dustStrength());
    }

    private static float now(float partialTick) {
        return Mth.m_14179_(partialTick, brightO, bright);
    }

    /** ComputeFogColor, LOWEST (after the dust storm's tint): the haze lights up. */
    static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (age < 0 && bright <= 0F && brightO <= 0F) {
            return;
        }
        float a = Math.min(0.7F, now((float) event.getPartialTick()) * 0.55F);
        if (a <= 0.002F) {
            return;
        }
        event.setRed(Mth.m_14179_(a, event.getRed(), TINT[0]));
        event.setGreen(Mth.m_14179_(a, event.getGreen(), TINT[1]));
        event.setBlue(Mth.m_14179_(a, event.getBlue(), TINT[2]));
    }

    /** AFTER_WEATHER, no shader pack: a soft additive glow facing the camera where the flash is. */
    static void glow(RenderLevelStageEvent event) {
        if (age < 0 || AirEffects.shaderPackInUse()) {
            return;
        }
        float b = now(event.getPartialTick());
        if (b < 0.01F) {
            return;
        }
        Vec3 cam = event.getCamera().m_90583_();
        float dx = (float) (x - cam.f_82479_);
        float dy = (float) (y - cam.f_82480_);
        float dz = (float) (z - cam.f_82481_);
        float dist = Mth.m_14116_(dx * dx + dy * dy + dz * dz);
        if (dist < 4F) {
            return;
        }
        // a basis facing the camera: right = dir x up, up' = right x dir
        float fx = dx / dist;
        float fy = dy / dist;
        float fz = dz / dist;
        float rx = -fz;
        float rz = fx;
        float rl = Mth.m_14116_(rx * rx + rz * rz);
        if (rl < 1.0E-4F) {
            rx = 1F;
            rz = 0F;
            rl = 1F;
        }
        rx /= rl;
        rz /= rl;
        float ux = -rz * fy;
        float uy = rz * fx - rx * fz;
        float uz = rx * fy;
        float radius = 14F + dist * 0.35F;
        float alpha = Math.min(0.6F, b * 0.4F);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.setShader(GameRenderer::m_172811_);   // position_color: no fog, the haze glows from inside
        BufferBuilder bb = Tesselator.m_85913_().m_85915_();
        bb.m_166779_(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.f_85815_);
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = i * Math.PI * 2.0 / SEGMENTS;
            double a1 = (i + 1) * Math.PI * 2.0 / SEGMENTS;
            float c0 = (float) Math.cos(a0) * radius;
            float s0 = (float) Math.sin(a0) * radius;
            float c1 = (float) Math.cos(a1) * radius;
            float s1 = (float) Math.sin(a1) * radius;
            bb.m_5483_(dx, dy, dz).m_85950_(TINT[0], TINT[1], TINT[2], alpha).m_5752_();
            bb.m_5483_(dx + rx * c0 + ux * s0, dy + uy * s0, dz + rz * c0 + uz * s0).m_85950_(TINT[0], TINT[1], TINT[2], 0F).m_5752_();
            bb.m_5483_(dx + rx * c1 + ux * s1, dy + uy * s1, dz + rz * c1 + uz * s1).m_85950_(TINT[0], TINT[1], TINT[2], 0F).m_5752_();
        }
        WorldPicture.in();
        BufferUploader.m_231202_(bb.m_231175_());
        WorldPicture.out();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        glows++;
    }
}
