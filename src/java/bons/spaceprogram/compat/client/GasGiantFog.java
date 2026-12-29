package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;

/**
 * 2.4.0 (C3, space sweep 3; the owner 2026-10-22 "do it"): the gas giants' air thickens and darkens under each cloud deck.
 *
 * <p>Cosmic Horizons builds every gas giant as open air over thin gas decks at y 0..31, 96..127 and 192..223 (2.3.0 planet
 * census). Above the top deck the view stays as it is; below it the terrain fog closes in step by step, to 40 blocks under
 * the lowest deck, and turns towards the planet's deep colour (Jupiter's browns, Saturn's ochre, Uranus' teal, Neptune's
 * deep blue, J-1407b's rose). This is vanilla fog: a shader pack that draws its own fog decides for itself; the cloud banks
 * and the lightning (blocks and bolts) show either way. Client only, switch: gas_giant_layered_fog.
 */
public final class GasGiantFog {
    private static final Map<ResourceLocation, float[]> DEEP = Map.of(
            new ResourceLocation("cosmos", "jupiterlands"), new float[] {0.30F, 0.19F, 0.10F},
            new ResourceLocation("cosmos", "saturn_lands"), new float[] {0.36F, 0.28F, 0.12F},
            new ResourceLocation("cosmos", "uranus_lands"), new float[] {0.08F, 0.25F, 0.28F},
            new ResourceLocation("cosmos", "neptune_lands"), new float[] {0.04F, 0.08F, 0.30F},
            new ResourceLocation("cosmos", "j_1407blands"), new float[] {0.30F, 0.10F, 0.14F});
    /**
     * Camera height -> {fog end in blocks (0 = unchanged), share of the deep colour}; linear between the points.
     * 2.6.18 (space sweep 7 JU5 "the deep", lane giants_deep): under the bottom deck the fog opens again, from 60 blocks
     * at the deck's top (y 30) to 90 at y 0, just over the shining sea at y -3 (it closed to 44 at y 0 and 32 at the old
     * core floor); the deep colour's share keeps its old course exactly (the JU8 veil reads it), only the distance changes.
     */
    private static final float[][] LAYERS = {
            {240F, 0F, 0.00F}, {200F, 176F, 0.15F}, {150F, 120F, 0.30F}, {100F, 84F, 0.45F}, {50F, 60F, 0.60F}, {30F, 60F, 0.66F},
            {12F, 72F, 0.714F}, {0F, 90F, 0.75F}, {-64F, 96F, 0.85F}};

    /** 2.6.18 (space sweep 7 A18 b, lane air_big): a squall's strength on this client (Squalls sets it every tick). */
    private static volatile float squall;

    private GasGiantFog() {
    }

    /** 2.6.18 (A18 b): the squall now blowing, 0..1 (the fog thickens to the deep colour with it). */
    static void squall(float strength) {
        squall = Math.max(0F, Math.min(1F, strength));
    }

    /** 2.6.18 (A18 b): this giant's deep colour (a copy), null outside the five giants. */
    static float[] deepColour(ClientLevel level) {
        float[] d = level == null ? null : DEEP.get(level.m_46472_().m_135782_());
        return d == null ? null : d.clone();
    }

    /**
     * 2.6.18 (A18 b): the layer at camera height y with the squall: below the decks the fog end closes to 45 % and the deep
     * share rises by up to 0.35; above the top deck (no layered fog otherwise) a squall brings its own, 260 to 90 blocks,
     * share up to 0.55.
     */
    private static float[] layerNow(double y) {
        float[] l = layer(y);
        float s = squall;
        if (s <= 0.001F) {
            return l;
        }
        if (l == null) {
            return new float[] {260F - 170F * s, 0.55F * s};
        }
        // 2.14.0 (bug sweep T24): never less than what the squall brings above the deck: just under it the layer itself is still thin
        // (3,520 blocks), so the squall was gone between y 240 and about 210
        return new float[] {Math.min(l[0] * (1F - 0.55F * s), 260F - 170F * s), Math.max(Math.min(0.95F, l[1] + 0.35F * s), 0.55F * s)};
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, true, GasGiantFog::fog);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, true, GasGiantFog::color);
    }

    /** {fog end, deep share} at camera height y, or null above the decks / outside a gas giant / switched off. */
    private static float[] layer(double y) {
        if (y >= LAYERS[0][0]) {
            return null;
        }
        for (int i = 1; i < LAYERS.length; i++) {
            float[] hi = LAYERS[i - 1];
            float[] lo = LAYERS[i];
            if (y >= lo[0]) {
                float t = (float) ((hi[0] - y) / (hi[0] - lo[0]));
                float far = hi[1] == 0F ? lo[1] / Math.max(t, 0.05F) : Mth.m_14179_(t, hi[1], lo[1]);
                return new float[] {far, Mth.m_14179_(t, hi[2], lo[2])};
            }
        }
        float[] last = LAYERS[LAYERS.length - 1];
        return new float[] {last[1], last[2]};
    }

    private static float[] deep() {
        if (!CompatConfig.gasGiantFog()) {
            return null;
        }
        ClientLevel level = Minecraft.m_91087_().f_91073_;
        return level == null ? null : DEEP.get(level.m_46472_().m_135782_());
    }

    /** 2.6.18 (space sweep 7: JU8 veil, JU6 blooms, X13 fleas): the level is one of the five gas giants. */
    public static boolean isGiant(ClientLevel level) {
        return level != null && DEEP.containsKey(level.m_46472_().m_135782_());
    }

    /**
     * 2.6.18 (JU8, GasGiantVeil): how thick the layered fog is at camera height y, as its deep-colour share scaled to 1 at
     * the bottom of the table: 0 above the top deck (y 240), 0.18 at y 200, 0.35 at y 150, 0.66 at y 62, 1 at y -64; 0 when
     * gas_giant_layered_fog is off (then there is no layered fog for the sky to match; the veil keeps only its part below
     * the horizon).
     */
    public static float veilShare(double y) {
        float[] l = CompatConfig.gasGiantFog() ? layerNow(y) : null;
        return l == null ? 0F : Math.min(1F, l[1] / LAYERS[LAYERS.length - 1][2]);
    }

    /**
     * The layered fog's ramp for the terrain at camera height y: {start, end, w}, or null where there is none. Off Distant
     * Horizons' path {end x 0.05 (eased in, nearOf), end, -1}; on it (DH draws the far terrain, no shader pack) the 2.6.18 fog_cost
     * ramp shared with DH's far fog (PlanetWeatherRenderer.dhRamp): under the decks, where the fog ends inside the render
     * distance, exactly the layer's; in the thin air just under the top deck it opens towards DH's own far fog instead of
     * leaving DH's far terrain sharp behind a fogged near terrain.
     */
    private static float[] ramp(double y, float farPlane) {
        float[] deep = deep();
        float[] l = deep == null ? null : layerNow(y);
        if (l == null) {
            return null;
        }
        if (PlanetWeatherRenderer.dhPath(farPlane)) {
            return PlanetWeatherRenderer.dhRamp(l[0], 0.05F, farPlane);
        }
        return new float[] {PlanetWeatherRenderer.nearOf(l[0], l[0] * 0.05F, farPlane), l[0], -1F};
    }

    /** The render distance in blocks (Forge's fog event may come with a far plane another fog has pulled in already). */
    private static float renderDistance() {
        return Math.max(32F, Minecraft.m_91087_().f_91063_.m_109152_());   // gameRenderer.getRenderDistance()
    }

    private static void fog(ViewportEvent.RenderFog event) {
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float[] r = ramp(event.getCamera().m_90583_().f_82480_, renderDistance());
        if (r == null || r[1] >= event.getFarPlaneDistance()) {
            return;
        }
        event.setFarPlaneDistance(r[1]);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), r[0]));
        event.setCanceled(true);
    }

    /**
     * 2.6.17 (bug sweep, from sweep 7's atmosphere lane): DustFogMixin's hook at the end of FogRenderer.setupFog, after
     * Distant Horizons' own. With its vanilla fog off (this pack's setting) Distant Horizons moves the terrain fog to 4e19
     * blocks there, after Forge's RenderFog event that fog() above uses, so the layered fog under the decks never showed
     * (the Mars dust storm had the same fault until 2.6.14). The layer's fog end goes back; without Distant Horizons it
     * is in place already and nothing changes. 2.6.18 fog_cost: on DH's path the shared ramp goes to the terrain and to
     * DH's far fog together (PlanetWeatherRenderer.followDh), so DH's far terrain no longer shows sharp through the layers.
     */
    public static void reapply(net.minecraft.client.Camera camera, FogRenderer.FogMode mode, float farPlane) {
        if (mode != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float[] r = ramp(camera.m_90583_().f_82480_, farPlane);
        if (r == null) {
            return;
        }
        if (r[2] >= 0F) {
            PlanetWeatherRenderer.followDh(r[0], r[1], r[2], PlanetWeatherRenderer.FOLLOW_GIANTS);
            return;
        }
        if (com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd() > r[1]) {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(r[1]);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(
                    Math.min(com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart(), r[0]));
        }
    }

    private static void color(ViewportEvent.ComputeFogColor event) {
        float[] deep = deep();
        float[] l = deep == null ? null : layerNow(event.getCamera().m_90583_().f_82480_);
        if (l == null) {
            return;
        }
        event.setRed(Mth.m_14179_(l[1], event.getRed(), deep[0]));
        event.setGreen(Mth.m_14179_(l[1], event.getGreen(), deep[1]));
        event.setBlue(Mth.m_14179_(l[1], event.getBlue(), deep[2]));
    }
}
