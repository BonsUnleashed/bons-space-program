package bons.spaceprogram.compat.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogFalloff;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRendererMode;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import com.seibel.distanthorizons.api.interfaces.config.client.IDhApiGraphicsConfig;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiFogRenderParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiMutableFogRenderParam;
import java.awt.Color;
import net.minecraft.util.Mth;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.18 round 8 (lane air_big; the lead's lightning frames without a shader pack: a full Mars dust storm left the ground
 * sharp to the horizon): Distant Horizons' far terrain fades into the dust as the ground does.
 *
 * <p>The cause (PlanetWeatherRenderer, "the storm and Distant Horizons"): the storm pulls Minecraft's terrain fog to 40
 * blocks, Embeddium then leaves out the chunk sections that fog hides, and DH, which draws its LODs first and all the way
 * in, showed them there under its own far fog (from 1,229 blocks with this pack's settings). DH 3.3 fires
 * DhApiBeforeFogRenderEvent every frame before its fog pass with the far fog's parameters to change (a fraction of the
 * LOD radius for start and end, thickness, falloff, colour); while the storm's ramp is on (a storm blows, DH draws the far
 * terrain, no shader pack: PlanetWeatherRenderer.dhStormFog) this sets DH's far fog to the very ramp the vanilla terrain
 * got this frame (Minecraft's fog start and end as set after every fog hook, linear), fully opaque wherever Embeddium no
 * longer draws chunks, in the vanilla fog's colour (the storm's tint). The blend from DH's own fog to the storm's comes
 * with that ramp. Nothing is changed outside a storm, with a shader pack (DH's fog pass then belongs to the pack), under
 * water or in blindness (DH's own "special" fog), or when DH's fog is off in its settings (its fog pass does not run).
 *
 * <p>Nothing is written to DH: no setting, no API override (2.6.8: DH 3.3 saved an API switch into DistantHorizons.toml),
 * only this frame's fog parameters. DH's LOD radius is read through its API once a client tick.
 *
 * <p>fog_cost (11-28, the lead's owner call `front-far-fog` / `giant-far-fog`): the same for the other two fogs of ours
 * that pull the vanilla terrain fog in without a pack, a storm front's haze with its kin (StormFronts) and the giants'
 * layered fog (GasGiantFog). Whichever of the three is densest this frame records its ramp
 * (PlanetWeatherRenderer.followDh) and DH's far fog takes that ramp; the radius counts only while DH draws LODs.
 */
public final class DustStormDhFog extends DhApiBeforeFogRenderEvent {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static volatile boolean broken;

    private DustStormDhFog() {
    }

    public static void register() {
        try {
            DhApi.events.bind(DhApiBeforeFogRenderEvent.class, new DustStormDhFog());
            MinecraftForge.EVENT_BUS.addListener(DustStormDhFog::clientTick);
            LOG.info("Bons Space Program [compat]: a Mars dust storm fogs Distant Horizons' far terrain as it fogs the ground (client, without a "
                    + "shader pack)");
        } catch (LinkageError | RuntimeException ex) {
            LOG.warn("Bons Space Program [compat]: Distant Horizons' fog event is not usable ({}); a dust storm leaves its far terrain to its own fog",
                    ex.toString());
        }
    }

    /**
     * DH's LOD radius in blocks (its chunk render distance x 16), read once a client tick; 0 while unknown, and (fog_cost)
     * 0 while DH draws no LODs (its rendering switched off or its renderer mode DISABLED): then our fogs are the vanilla
     * ones, as without DH.
     */
    private static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || broken) {
            return;
        }
        try {
            float blocks = 0F;   // unknown until DH has started (each step may still be null then)
            IDhApiConfig configs = DhApi.Delayed.configs;
            IDhApiGraphicsConfig graphics = configs == null ? null : configs.graphics();
            IDhApiConfigValue<?> radius = graphics == null ? null : graphics.chunkRenderDistance();
            Object chunks = radius == null ? null : radius.getValue();
            if (chunks instanceof Number n && drawing(graphics)) {
                blocks = n.floatValue() * 16F;
            }
            PlanetWeatherRenderer.dhLodBlocks = blocks;
        } catch (LinkageError | RuntimeException ex) {
            fail(ex);
        }
    }

    /** Whether DH draws LODs now (an older DH without these two settings counts as drawing). */
    private static boolean drawing(IDhApiGraphicsConfig graphics) {
        try {
            IDhApiConfigValue<Boolean> on = graphics.renderingEnabled();
            if (on != null && Boolean.FALSE.equals(on.getValue())) {
                return false;
            }
        } catch (LinkageError ignored) {
            // DH without the switch
        }
        try {
            IDhApiConfigValue<EDhApiRendererMode> mode = graphics.renderingMode();
            if (mode != null && mode.getValue() == EDhApiRendererMode.DISABLED) {
                return false;
            }
        } catch (LinkageError ignored) {
            // DH without the renderer mode
        }
        return true;
    }

    @Override
    public void beforeRender(DhApiCancelableEventParam<EventParam> event) {
        if (broken) {
            return;
        }
        try {
            EventParam param = event.value;
            DhApiFogRenderParam own = param.getOriginalFogRenderParam();
            if (own == null) {
                return;
            }
            float[] lin = linear(own);
            PlanetWeatherRenderer.dhOwnLin0 = lin[0];   // for the vanilla terrain's ramp of the next frames
            PlanetWeatherRenderer.dhOwnLin1 = lin[1];
            float lod = PlanetWeatherRenderer.dhLodBlocks;
            float w = PlanetWeatherRenderer.dhFollowW;
            if (w < 0F || lod <= 0F || own.getFarFogMinThickness() >= 0.999F) {
                return;   // no fog of ours on DH's path this frame, or DH's own special fog (under water, blindness)
            }
            // fog_cost: the ramp the fog in force recorded (the storm's, a haze's or the giants' layers'), not the vanilla
            // fog's, which with DH's vanilla fog switched on keeps its own ramp at the render distance
            float start = Math.max(0F, PlanetWeatherRenderer.dhFollowStart);
            float end = PlanetWeatherRenderer.dhFollowEnd;
            if (!(end > 0F) || end > lod * 2F) {
                return;
            }
            // opaque wherever Embeddium no longer draws chunks (the fog's end inside the render distance), else blended
            float max = end <= PlanetWeatherRenderer.dhRenderDistance + 1F ? 1F : Mth.m_14179_(w, own.getFarFogMaxThickness(), 1F);
            DhApiMutableFogRenderParam fog = param.getFogRenderParam();
            fog.setFarFogFalloff(EDhApiFogFalloff.LINEAR);
            fog.setFarFogStartPercent(start / lod);
            fog.setFarFogEndPercent(Math.max(start + 1F, end) / lod);
            fog.setFarFogMinThickness(own.getFarFogMinThickness());
            fog.setFarFogMaxThickness(max);
            fog.setFarFogDensity(own.getFarFogDensity());
            float[] c = RenderSystem.getShaderFogColor();   // the terrain fog's colour, the storm's tint in it
            Color o = own.getFogColor();
            float r = o == null ? c[0] : Mth.m_14179_(w, o.getRed() / 255F, c[0]);
            float g = o == null ? c[1] : Mth.m_14179_(w, o.getGreen() / 255F, c[1]);
            float b = o == null ? c[2] : Mth.m_14179_(w, o.getBlue() / 255F, c[2]);
            fog.setFogColor(new Color(Mth.m_14036_(r, 0F, 1F), Mth.m_14036_(g, 0F, 1F), Mth.m_14036_(b, 0F, 1F)));
            PlanetWeatherRenderer.dhFogFrames++;
            PlanetWeatherRenderer.DH_FOLLOW_FRAMES[Math.max(0, Math.min(2, PlanetWeatherRenderer.dhFollowSource))]++;
        } catch (LinkageError | RuntimeException ex) {
            fail(ex);
        }
    }

    /**
     * DH's own far fog as a linear ramp {start, end} (fractions of the LOD radius): exact for its linear falloff; for the
     * exponential ones the line through their 10 % and 90 % points (1 - e^-x = 0.1 / 0.9: x = 0.105 / 2.303; with x^2:
     * x = 0.325 / 1.517), carried on to 0 % and 100 %.
     */
    static float[] linear(DhApiFogRenderParam own) {
        float s = own.getFarFogStartPercent();
        float len = Math.max(1.0E-4F, own.getFarFogEndPercent() - s);
        EDhApiFogFalloff falloff = own.getFarFogFalloff();
        if (falloff == null || falloff == EDhApiFogFalloff.LINEAR) {
            return new float[] {s, s + len};
        }
        float density = Math.max(1.0E-3F, own.getFarFogDensity());
        boolean squared = falloff == EDhApiFogFalloff.EXPONENTIAL_SQUARED;
        float t10 = s + (squared ? 0.325F : 0.105F) * len / density;
        float t90 = s + (squared ? 1.517F : 2.303F) * len / density;
        float widen = (t90 - t10) * 0.125F;
        return new float[] {t10 - widen, t90 + widen};
    }

    private static void fail(Throwable ex) {
        broken = true;
        PlanetWeatherRenderer.dhLodBlocks = 0F;   // the storm's fog as without DH from now on
        LOG.warn("Bons Space Program [compat]: Distant Horizons' fog event failed ({}); a dust storm leaves its far terrain to its own fog from now on",
                ex.toString());
    }
}
