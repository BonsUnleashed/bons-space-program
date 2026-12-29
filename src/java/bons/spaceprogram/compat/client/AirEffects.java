package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.AirParticles;
import bons.spaceprogram.compat.AirSignals;
import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.18 (space sweep 7, lane air; the owner 2026-11-22 "DO IT ALL!"): the client side of the air effects, one place for
 * their listeners. VE5 violet bolts (VioletBoltMixin asks {@link #violet}), MA7 sheet lightning (SheetLightning), JU8 the
 * gas giants' sky veil (GasGiantVeil), X11 the biomes' motes (AirParticle, AirStyles), JU6 lightning blooms
 * (LightningBlooms), X13 small life (SmallLife, CritterParticle). Nothing here changes a block, hurts or pushes anything.
 *
 * <p>2.6.18 lane air_big (A17 dead worlds that still move, A18 weather with a front): the sky state (SkyClient, from
 * CompatNetwork.Sky / SkyEvent), storm fronts, voices and aftermaths (StormFronts), squalls (Squalls), wind by height
 * (HeightWind), meteor showers (MeteorShowers), quakes (Quakes), dust devils (DustDevils), charged dust (ChargedDust),
 * the lava sea's breath (LavaSea, CrustParticle), fumaroles (Fumaroles), dawn vapour (DawnVapour), the cathedral's
 * spore fall (SporeFall), the fountain at the foot of Europa's plumes and the steam over Glacio's warm springs
 * (PlumesAndSprings, outer_engine's A4 / A10 hooks); the steam, vapour and mist of the last three are SoftPuffs (since the
 * photo review of session C6). Their quads (FarQuads) are drawn in AFTER_SKY (on the sky) and AFTER_PARTICLES (in the world);
 * their sounds are vanilla files (AirSounds); the shake goes through Bons Shake Dial (PlanetShake). Pluto: nothing of
 * them (the owner's open question).
 *
 * <p>Shader packs: {@link #shaderPackInUse} asks Oculus' public API (net.irisshaders.iris.api.v0.IrisApi, by reflection:
 * no compile dependency) once per client tick. The veil and the sheet flash's glow are drawn only without a pack (under
 * the owner's pack Bons Space Sky draws the giants' haze); particles show either way, and so do air_big's quads (drawn
 * as particles).
 *
 * <p>Measure: the log line "air effects this session" at logout counts what each effect did and the veil's cost.
 */
public final class AirEffects {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final ResourceLocation VENUS = new ResourceLocation("cosmos", "venuslands");
    private static volatile boolean violet;
    private static boolean shader;
    private static int oculus = -1;
    private static Object irisApi;
    private static java.lang.reflect.Method irisInUse;
    private static boolean irisBroken;
    private static ClientLevel lastLevel;
    private static long tickNanos;
    private static long ticks;

    private AirEffects() {
    }

    /** Mod bus, always on the client: the sprite sets of the four air particle types. */
    public static void registerParticles(IEventBus mod) {
        mod.addListener(AirEffects::particles);
        mod.addListener(FarQuads::shaders);
    }

    private static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(AirParticles.MOTE.get(), sprites -> AirParticle.provider(AirParticle.KIND_MOTE, sprites));
        event.registerSpriteSet(AirParticles.GLINT.get(), sprites -> AirParticle.provider(AirParticle.KIND_GLINT, sprites));
        event.registerSpriteSet(AirParticles.EMBER.get(), sprites -> AirParticle.provider(AirParticle.KIND_EMBER, sprites));
        event.registerSpriteSet(AirParticles.SMALL_LIFE.get(), CritterParticle::provider);
    }

    /** Forge bus (client, Cosmic Horizons present). */
    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(AirEffects::clientTick);
        // after Cosmic Horizons' own AFTER_SKY pass (a plain @SubscribeEvent, priority NORMAL): its whole sky is drawn by then
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, AirEffects::stage);
        // 2.8.10 (B3): black behind Cosmic Horizons' stars before it draws them; the fog takes the sky's colour before the
        // storms and the giants' decks tint it (all LOW or later)
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, PlanetSky::backdrop);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, PlanetSky::fogColor);
        // after the dust storm's tint (PlanetWeatherRenderer, LOW): the flash lights the haze it made
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, SheetLightning::fogColor);
        // 2.6.18 (lane air_big): a front's haze, a storm's haze, the pale coat (after the dust storm's own fog and tint)
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, StormFronts::fog);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, true, StormFronts::fogColor);
        MinecraftForge.EVENT_BUS.addListener(LightningBlooms::joined);
        MinecraftForge.EVENT_BUS.addListener(AirEffects::logout);
        LOG.info("Bons Space Program [compat]: air effects registered (storm lightning, gas giant sky veil, lightning blooms, small life; "
                + "storm fronts, squalls, wind by height, meteor showers, quakes)");
    }

    /** VioletBoltMixin, for every quad of a bolt being drawn: Venus and the switch on (decided once per client tick). */
    public static boolean violet() {
        return violet;
    }

    /** Oculus with a shader pack in use (asked once per client tick); unknown (its API not reachable) counts as yes. */
    public static boolean shaderPackInUse() {
        return shader;
    }

    private static String filterOf;
    private static boolean filter;

    /**
     * 2.14.0 (T23): whether the pack in use is one with Bons Space Sky's filter (lib/bss/planetCommon.glsl) in it; looked up
     * once per pack.
     */
    static boolean skyFilter() {
        if (!shader || irisBroken) {
            return false;
        }
        try {
            String name = (String) Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName").invoke(null);
            if (name != null && !name.equals(filterOf)) {
                filterOf = name;
                filter = java.nio.file.Files.isRegularFile(net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get().resolve("shaderpacks").resolve(name)
                        .resolve("shaders/lib/bss/planetCommon.glsl"));
            }
            return name != null && filter;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return false;
        }
    }

    private static boolean askOculus() {
        if (oculus < 0) {
            oculus = ModList.get().isLoaded("oculus") ? 1 : 0;
        }
        if (oculus == 0) {
            return false;
        }
        if (irisBroken) {
            return true;
        }
        try {
            if (irisApi == null) {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = api.getMethod("getInstance").invoke(null);
                irisInUse = api.getMethod("isShaderPackInUse");
            }
            return Boolean.TRUE.equals(irisInUse.invoke(irisApi));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            irisBroken = true;
            LOG.warn("Bons Space Program [compat]: cannot ask Oculus whether a shader pack is on ({}); the gas giant sky veil and the sheet "
                    + "lightning glow stay off this session", e.toString());
            return true;
        }
    }

    private static void resetAll() {
        SheetLightning.reset();
        LightningBlooms.reset();
        SmallLife.reset();
        // 2.6.18 (lane air_big)
        StormFronts.reset();
        Squalls.reset();
        HeightWind.reset();
        MeteorShowers.reset();
        Quakes.reset();
        DustDevils.reset();
        ChargedDust.reset();
        LavaSea.reset();
        Fumaroles.reset();
        SporeFall.reset();
        PlumesAndSprings.reset();
        SoftPuffs.reset();
    }

    private static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level != lastLevel) {
            // 2.6.18 photo review: the counts so far go to the log at every change of world too (a photo session is
            // stopped by cancelling its job, so a line printed only at logout was never written)
            if (lastLevel != null && level != null) {
                String so = report();
                if (!so.isEmpty()) {
                    LOG.info("Bons Space Program [compat]: air effects so far (leaving {}): {}", lastLevel.m_46472_().m_135782_(), so);
                }
            }
            // a new world (or none): what belonged to the last one goes (the particle engine drops its particles itself)
            lastLevel = level;
            resetAll();
        }
        if (level == null || mc.f_91074_ == null) {
            violet = false;
            return;
        }
        shader = askOculus();
        PlanetSky.tick(mc, level);   // 2.8.10 (B3)
        violet = CompatConfig.venusVioletLightning() && VENUS.equals(level.m_46472_().m_135782_());
        SheetLightning.tick(mc, level);
        LightningBlooms.tick(mc, level);
        SmallLife.tick(mc, level);
        // 2.6.18 (lane air_big): the sky state first, then the effects that read it
        long t0 = System.nanoTime();
        SkyClient.tick(level);
        StormFronts.tick(mc, level);
        Squalls.tick(mc, level);
        HeightWind.tick(mc, level);
        MeteorShowers.tick(mc, level);
        Quakes.tick(mc, level);
        DustDevils.tick(mc, level);
        ChargedDust.tick(mc, level);
        LavaSea.tick(mc, level);
        SoftPuffs.tick(mc, level);      // 2.6.18 photo review (session C6): steam and vapour of our own; before their emitters
        Fumaroles.tick(mc, level);
        DawnVapour.tick(mc, level);
        SporeFall.tick(mc, level);
        PlumesAndSprings.tick(mc, level);
        tickNanos += System.nanoTime() - t0;
        ticks++;
    }

    private static void stage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            PlanetSky.draw(event);          // 2.8.10 (B3): the air over Cosmic Horizons' sky; the giants' veil lies on it
            GasGiantVeil.draw(event);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            StormFronts.draw(event);        // 2.6.18 (lane air_big): a storm's front, a squall's dark front
            DustDevils.draw(event);         // 2.6.18 (lane air_big): the devils' columns
            // 2.6.18 (lane air_big): streaks, impact flashes and plumes, the Moon's glowing horizon; drawn here, depth-tested
            // (on the sky the owner's pack painted its deferred sky over them)
            MeteorShowers.draw(event);
            ChargedDust.draw(event);
            SoftPuffs.draw(event);          // 2.6.18 photo review (session C6): steam, vapour, mist; nearest last
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            SheetLightning.glow(event);
        }
    }

    private static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        String all = report();
        if (!all.isEmpty()) {
            LOG.info("Bons Space Program [compat]: air effects this session: {}", all);
        }
        lastLevel = null;
        violet = false;
        resetAll();
        SkyClient.reset();
        PlanetSky.reset();
        AirSignals.reset();
    }

    /** Every effect's counts this session, "; "-joined (empty when nothing happened). */
    private static String report() {
        String veil = GasGiantVeil.report();
        String flashes = SheetLightning.report();
        String motes = AirParticle.report();
        String blooms = LightningBlooms.report();
        String life = SmallLife.report();
        // 2.6.18 (lane air_big)
        String sky = SkyClient.report();
        String fronts = StormFronts.report();
        String squalls = Squalls.report();
        String wind = HeightWind.report();
        String showers = MeteorShowers.report();
        String quakes = Quakes.report();
        String devils = DustDevils.report();
        String charged = ChargedDust.report();
        String lava = LavaSea.report();
        String vents = Fumaroles.report();
        String vapour = DawnVapour.report();
        String spores = SporeFall.report();
        String plumes = PlumesAndSprings.report();
        String puffs = SoftPuffs.report();
        String shakes = PlanetShake.report();
        String planetSky = PlanetSky.report();
        String costs = ticks == 0 ? "" : "air_big ticks " + ticks + " (mean " + (tickNanos / ticks / 1000) + " us), quads " + FarQuads.quads + " in "
                + FarQuads.draws + " draws, sound loops " + AirSounds.loopsStarted + ", one-shots " + AirSounds.oneShots;
        java.util.List<String> parts = java.util.stream.Stream.of(veil, flashes, motes, blooms, life, sky, fronts, squalls, wind, showers, quakes,
                devils, charged, lava, vents, vapour, spores, plumes, puffs, shakes, planetSky, costs).filter(s -> !s.isEmpty()).toList();
        return String.join("; ", parts);
    }
}
