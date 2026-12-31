package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import bons.spaceprogram.compat.GravityBubbles;
import bons.spaceprogram.compat.PlanetWeather;
import bons.spaceprogram.lifesupport.Air;
import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.standin.StandIns;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.lointain.cosmos.network.CosmosModVariables;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * W12 on the client (planet_weather_visuals).
 *
 * <p><b>Storms.</b> A world whose cosmic data has weather_data (Venus, Uranus, Neptune, Glacio) draws its storm from
 * that data whenever the world's rain level is above 0 (the level the server's own planet cycle sends): texture
 * cosmos:textures/&lt;texture_id&gt;.png, falling like rain ("rain") or drifting like snow ("snow"), fall speed "speed", only
 * over columns whose biome precipitation matches the condition, faded by the rain level. It is drawn from Forge's
 * AFTER_WEATHER render stage, right after the weather pass and with its state, because client weather mods may cancel
 * that pass at its head (Pretty Rain does on this pack's client: renderVanillaWeather = false), which also silences
 * Cosmic Horizons' predicates inside it. Its sounds follow vanilla's rain cadence with weather_data's two sounds, plus
 * vanilla's splashes for rain, from the client tick; in Ad Astra's acid-rain biomes Ad Astra's own tickRain hook makes
 * the splashes and sounds, as on its own Venus (2.21.0: without Ad Astra ours do).
 *
 * <p><b>Cosmic Horizons' own weather</b> (DisableWeatherProcedure, CosmicWeatherRenderMixin): where a world's cosmic data
 * has "weather": false it drew nothing, otherwise vanilla rain/snow with one draw call per column; drawn here by the same
 * rule, geometry and light in one batch per texture. Its textured-weather scan (RenderCHOCOProcedure) and its
 * weather_data effects branch (PlayJellyProcedure) could never draw or play: both are skipped.
 *
 * <p><b>Dust.</b> A dust storm (CompatNetwork.Dust) tints and thickens the fog and fills the air with grains of dust
 * blowing on a slowly turning wind (2.6.14: DustParticle, small soft streaks; it was doubled redstone dust); the client
 * fades its strength at 0.01 per tick. The thickened terrain fog is also what a shader pack can read (fogEnd).
 *
 * <p><b>Measure.</b> At logout the log line "planet weather renderer" gives storm frames drawn with mean and max
 * microseconds per frame, Cosmic Horizons batches, skipped scans and dust particles (for the client look test).
 */
public final class PlanetWeatherRenderer {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final ResourceLocation RAIN = new ResourceLocation("minecraft", "textures/environment/rain.png");
    private static final ResourceLocation SNOW = new ResourceLocation("minecraft", "textures/environment/snow.png");
    private static final int NONE = 0;
    private static final int RAIN_COL = 1;
    private static final int SNOW_COL = 2;
    private static final float[] DUST_FOG = {0.74F, 0.46F, 0.30F};

    /** What weather_data asks for. */
    record Weather(Biome.Precipitation condition, boolean snowStyle, ResourceLocation texture, float speed, SoundEvent generic,
                   SoundEvent special) {
    }

    /** The current world's cosmic data, cached by the identities Cosmic Horizons replaces on every change. */
    record Spec(Object vars, CompoundTag all, ResourceKey<Level> dim, boolean known, boolean drawVanilla, Weather weather) {
    }

    private static final TagKey<Biome> HAS_ACID_RAIN = TagKey.m_203882_(Registries.f_256952_, new ResourceLocation("ad_astra", "has_acid_rain"));
    private static Spec cached;
    private static final byte[] COLUMNS = new byte[21 * 21];
    private static int rainSoundTime;
    private static float dust;
    /** 2.6.12 (K6): the world {@code dust} was measured in. */
    private static ClientLevel dustLevel;
    private static long frames;
    private static long nanos;
    private static long maxNanos;
    private static long chFrames;
    private static long deadSkips;
    private static long jellySkips;
    private static long dustParticles;
    private static long effectTicks;

    private PlanetWeatherRenderer() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(PlanetWeatherRenderer::stage);
        MinecraftForge.EVENT_BUS.addListener(PlanetWeatherRenderer::clientTick);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, true, PlanetWeatherRenderer::fogColor);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, true, PlanetWeatherRenderer::fog);
        MinecraftForge.EVENT_BUS.addListener(PlanetWeatherRenderer::logout);
        LOG.info("Bons Space Program [compat]: planet weather client registered (storms from Cosmic Horizons' weather_data, Mars dust)");
    }

    // ------------------------------------------------------------------ cosmic data

    /** Cosmic Horizons' world data could not be read once (a changed Cosmic Horizons): draw nothing of ours from then on. */
    private static boolean cosmicDataBroken;

    private static Spec spec(ClientLevel level) {
        ResourceKey<Level> dim = level.m_46472_();
        Object vars;
        CompoundTag all;
        try {
            CosmosModVariables.WorldVariables v = cosmicDataBroken ? null : CosmosModVariables.WorldVariables.get(level);
            vars = v;
            all = v == null ? null : v.dimensional_data;
        } catch (LinkageError | RuntimeException e) {
            // 2.1.0 (COMPAT-03): this runs every frame; a moved or renamed field must not crash the client
            cosmicDataBroken = true;
            LOG.warn("Bons Space Program [compat]: Cosmic Horizons' world data is not readable ({}); planet weather is not drawn", e.toString());
            vars = null;
            all = null;
        }
        Spec s = cached;
        if (s != null && s.vars() == vars && s.all() == all && s.dim() == dim) {
            return s;
        }
        String key = dim.m_135782_().toString();
        boolean known = all != null && all.m_128441_(key);
        CompoundTag data = known && all.m_128423_(key) instanceof CompoundTag t ? t : null;
        boolean drawVanilla = true;
        Weather weather = null;
        if (data != null) {
            if (data.m_128441_("weather")) {
                drawVanilla = data.m_128423_("weather") instanceof ByteTag b && b.m_7063_() == 1;
            }
            if (data.m_128423_("weather_data") instanceof CompoundTag wd) {
                weather = parse(wd);
            }
        }
        s = new Spec(vars, all, dim, known, drawVanilla, weather);
        cached = s;
        return s;
    }

    private static Weather parse(CompoundTag wd) {
        String condition = wd.m_128461_("condition");
        Biome.Precipitation p = switch (condition) {
            case "snow" -> Biome.Precipitation.SNOW;
            case "none" -> Biome.Precipitation.NONE;
            default -> Biome.Precipitation.RAIN;
        };
        String tex = wd.m_128461_("texture_id");
        ResourceLocation texture = tex.isEmpty() ? (p == Biome.Precipitation.SNOW ? SNOW : RAIN) : new ResourceLocation("cosmos", "textures/" + tex + ".png");
        float speed = wd.m_128423_("speed") instanceof NumericTag n ? n.m_7057_() : 1.0F;
        return new Weather(p, p == Biome.Precipitation.SNOW, texture, speed <= 0F ? 1.0F : speed, sound(wd, "sound_generic"), sound(wd, "sound_special"));
    }

    private static SoundEvent sound(CompoundTag wd, String key) {
        String id = wd.m_128461_(key);
        if (id.isEmpty()) {
            return null;
        }
        try {
            return ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(id));
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ drawing

    /** Forge's AFTER_WEATHER stage (right after LevelRenderer.renderSnowAndRain): a planet's storm from weather_data. */
    private static void stage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || !CompatConfig.planetWeatherVisuals()) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null) {
            return;
        }
        Spec s = spec(level);
        float partialTick = event.getPartialTick();
        float strength = s.weather() == null ? 0F : level.m_46722_(partialTick);
        if (strength <= 0F) {
            return;
        }
        long t0 = System.nanoTime();
        LightTexture light = mc.f_91063_.m_109154_();
        light.m_109896_();
        RenderSystem.depthMask(Minecraft.m_91085_());
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        boolean drew = drawPlanet(level, s.weather(), strength, partialTick, event.getRenderTick());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        light.m_109891_();
        if (drew) {
            long dt = System.nanoTime() - t0;
            frames++;
            nanos += dt;
            maxNanos = Math.max(maxNanos, dt);
        }
    }

    /**
     * HEAD of DisableWeatherProcedure.execute (entity not null): Cosmic Horizons' own rule (nothing where "weather" is
     * false, else vanilla rain/snow while it rains), batched; true = handled (Cosmic Horizons returns true there too),
     * false = let Cosmic Horizons run as shipped.
     */
    public static boolean render(LevelAccessor world, Entity entity, float partialTick, int ticks) {
        if (!CompatConfig.planetWeatherVisuals() || !(world instanceof ClientLevel level) || entity == null) {
            return false;
        }
        Spec s = spec(level);
        if (s.known() && s.drawVanilla() && level.m_6106_().m_6533_() && drawVanilla(level, partialTick, ticks)) {
            chFrames++;
        }
        return true;
    }

    /** RenderCHOCOProcedure's scan never draws (constant false before its draw); counted when skipped. */
    public static boolean skipDeadScan() {
        if (!CompatConfig.planetWeatherVisuals()) {
            return false;
        }
        deadSkips++;
        return true;
    }

    /**
     * HEAD of PlayJellyProcedure.execute: in a world with weather_data its branch can never play anything (constant false)
     * and returns true; skip it (the client tick plays the data's sounds). Other worlds: Cosmic Horizons as shipped.
     */
    public static boolean skipDeadEffects(LevelAccessor world, Entity entity) {
        if (!CompatConfig.planetWeatherVisuals() || !(world instanceof ClientLevel level) || entity == null || spec(level).weather() == null) {
            return false;
        }
        jellySkips++;
        return true;
    }

    private static int range() {
        return Minecraft.m_91405_() ? 10 : 5;
    }

    /** Fills COLUMNS with the precipitation kind per column around the camera (Cosmic Horizons' renderWeather walk). */
    private static void classify(ClientLevel level, int ix, int iy, int iz, int range) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int w = range * 2 + 1;
        for (int i = -range; i <= range; i++) {
            for (int j = -range; j <= range; j++) {
                pos.m_122178_(ix + i, iy, iz + j);
                Biome biome = level.m_204166_(pos).m_203334_();
                byte kind = NONE;
                if (biome.m_264473_()) {
                    Biome.Precipitation p = biome.m_264600_(pos);
                    kind = p == Biome.Precipitation.RAIN ? (byte) RAIN_COL : p == Biome.Precipitation.SNOW ? (byte) SNOW_COL : NONE;
                }
                COLUMNS[(i + range) * w + (j + range)] = kind;
            }
        }
    }

    private static boolean drawVanilla(ClientLevel level, float partialTick, int ticks) {
        Minecraft mc = Minecraft.m_91087_();
        net.minecraft.world.phys.Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        int range = range();
        int ix = Mth.m_14107_(cam.f_82479_);
        int iy = Mth.m_14107_(cam.f_82480_);
        int iz = Mth.m_14107_(cam.f_82481_);
        classify(level, ix, iy, iz, range);
        float rain = level.m_46722_(partialTick);
        boolean any = batch(level, RAIN, RAIN_COL, false, 1.0F, rain, cam, range, ix, iy, iz, partialTick, ticks);
        any |= batch(level, SNOW, SNOW_COL, true, 1.0F, rain, cam, range, ix, iy, iz, partialTick, ticks);
        return any;
    }

    private static boolean drawPlanet(ClientLevel level, Weather w, float strength, float partialTick, int ticks) {
        Minecraft mc = Minecraft.m_91087_();
        net.minecraft.world.phys.Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        int range = range();
        int ix = Mth.m_14107_(cam.f_82479_);
        int iy = Mth.m_14107_(cam.f_82480_);
        int iz = Mth.m_14107_(cam.f_82481_);
        int want = w.condition() == Biome.Precipitation.RAIN ? RAIN_COL : w.condition() == Biome.Precipitation.SNOW ? SNOW_COL : NONE;
        if (want == NONE) {
            // condition "none": draw where the biome has no precipitation
            classify(level, ix, iy, iz, range);
            for (int k = 0; k < COLUMNS.length; k++) {
                COLUMNS[k] = COLUMNS[k] == NONE ? (byte) 3 : (byte) NONE;
            }
            return batch(level, w.texture(), 3, w.snowStyle(), w.speed(), strength, cam, range, ix, iy, iz, partialTick, ticks);
        }
        classify(level, ix, iy, iz, range);
        return batch(level, w.texture(), want, w.snowStyle(), w.speed(), strength, cam, range, ix, iy, iz, partialTick, ticks);
    }

    /**
     * One draw call for every column of one kind: Cosmic Horizons' renderRain/renderSnow geometry, uv, alpha falloff and
     * light per column (colour white, alpha = strength), accumulated into a single buffer.
     */
    private static boolean batch(ClientLevel level, ResourceLocation texture, int kind, boolean snowStyle, float speed, float strength,
                                 net.minecraft.world.phys.Vec3 cam, int range, int iCamX, int iCamY, int iCamZ, float partialTick, int ticks) {
        int w = range * 2 + 1;
        int count = 0;
        for (int k = 0; k < w * w; k++) {
            if (COLUMNS[k] == kind) {
                count++;
            }
        }
        if (count == 0) {
            return false;
        }
        double camX = cam.f_82479_;
        double camY = cam.f_82480_;
        double camZ = cam.f_82481_;
        int length = Minecraft.m_91405_() ? 10 : 5;
        int reach = range > length ? range : length;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::m_172829_);
        RenderSystem.setShaderTexture(0, texture);
        BufferBuilder bb = Tesselator.m_85913_().m_85915_();
        bb.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85813_);
        BlockPos.MutableBlockPos lightPos = new BlockPos.MutableBlockPos();
        int drawn = 0;
        for (int i = -range; i <= range; i++) {
            for (int j = -range; j <= range; j++) {
                if (COLUMNS[(i + range) * w + (j + range)] != kind) {
                    continue;
                }
                int x = iCamX + i;
                int z = iCamZ + j;
                int height = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
                int btm = iCamY - reach;
                int top = iCamY + reach;
                if (btm < height) {
                    btm = height;
                }
                if (top <= height) {
                    continue;
                }
                float alpha = strength;
                int idx = x - iCamX;
                int idz = z - iCamZ;
                double r = Mth.m_14116_(idx * idx + idz * idz);
                double vecX = -idz / r * 0.5;
                double vecZ = idx / r * 0.5;
                RandomSource rs = RandomSource.m_216335_(x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761);
                double dx = x + 0.5F - camX;
                double dz = z + 0.5F - camZ;
                if (range > 0) {
                    float coef = (float) Math.sqrt(dx * dx + dz * dz) / range;
                    alpha *= (1.0F - coef * coef) * 0.5F + 0.5F;
                    alpha = alpha < 0.0F ? 0.0F : alpha;
                }
                int y = iCamY < height ? height : iCamY;
                lightPos.m_122178_(x, y, z);
                int packedLight = LevelRenderer.m_109541_(level, lightPos);
                double ax = x - camX - vecX + 0.5;
                double az = z - camZ - vecZ + 0.5;
                double bx = x - camX + vecX + 0.5;
                double bz = z - camZ + vecZ + 0.5;
                if (!snowStyle) {
                    int counts = ticks + x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761 & 31;
                    float anime = -((counts + partialTick) * speed) / 32.0F * (3.0F + rs.m_188501_());
                    bb.m_5483_(ax, top - camY, az).m_7421_(0.0F, btm * 0.25F + anime).m_85950_(1.0F, 1.0F, 1.0F, alpha).m_85969_(packedLight).m_5752_();
                    bb.m_5483_(ax, btm - camY, az).m_7421_(0.0F, top * 0.25F + anime).m_85950_(1.0F, 1.0F, 1.0F, alpha).m_85969_(packedLight).m_5752_();
                    bb.m_5483_(bx, btm - camY, bz).m_7421_(1.0F, top * 0.25F + anime).m_85950_(1.0F, 1.0F, 1.0F, alpha).m_85969_(packedLight).m_5752_();
                    bb.m_5483_(bx, top - camY, bz).m_7421_(1.0F, btm * 0.25F + anime).m_85950_(1.0F, 1.0F, 1.0F, alpha).m_85969_(packedLight).m_5752_();
                } else {
                    float anime = -((ticks & 511) + partialTick) / 512.0F;
                    float time = ticks + partialTick;
                    float du = (float) (rs.m_188500_() + rs.m_188583_() * time * 0.01) * speed;
                    float dv = (float) (rs.m_188500_() + rs.m_188583_() * time * 0.001) * (speed / 10.0F);
                    int sky = ((packedLight & 65535) * 3 + 240) / 4;
                    int block = ((packedLight >> 16 & 65535) * 3 + 240) / 4;
                    bb.m_5483_(ax, top - camY, az).m_7421_(0.0F + du, btm * 0.25F + anime + dv).m_85950_(1.0F, 1.0F, 1.0F, alpha).m_7120_(sky, block).m_5752_();
                    bb.m_5483_(ax, btm - camY, az).m_7421_(0.0F + du, top * 0.25F + anime + dv).m_85950_(1.0F, 1.0F, 1.0F, alpha).m_7120_(sky, block).m_5752_();
                    bb.m_5483_(bx, btm - camY, bz).m_7421_(1.0F + du, top * 0.25F + anime + dv).m_85950_(1.0F, 1.0F, 1.0F, alpha).m_7120_(sky, block).m_5752_();
                    bb.m_5483_(bx, top - camY, bz).m_7421_(1.0F + du, btm * 0.25F + anime + dv).m_85950_(1.0F, 1.0F, 1.0F, alpha).m_7120_(sky, block).m_5752_();
                }
                drawn++;
            }
        }
        BufferUploader.m_231202_(bb.m_231175_());
        return drawn > 0;
    }

    // ------------------------------------------------------------------ sounds and splashes (client tick)

    /**
     * Once per client tick in a world with weather_data while its storm is on: vanilla's tickRain recipe (splashes for rain,
     * one sound every few ticks) with the data's two sounds. Skipped where the camera stands in an Ad Astra acid-rain
     * biome: Ad Astra's own LevelRenderer.tickRain hook makes the acid splashes and rain sounds there.
     */
    private static void effectsTick(Minecraft mc, ClientLevel level) {
        Spec s = spec(level);
        if (s.weather() == null) {
            return;
        }
        float f = level.m_46722_(1.0F) / (Minecraft.m_91405_() ? 1.0F : 2.0F);
        if (f <= 0.0F) {
            return;
        }
        Entity camera = mc.f_91063_.m_109153_().m_90592_();
        if (Air.AD_ASTRA && camera != null && level.m_204166_(camera.m_20183_()).m_203656_(HAS_ACID_RAIN)) {
            return;
        }
        effectTicks++;
        Weather w = s.weather();
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        RandomSource random = RandomSource.m_216335_(effectTicks * 312987231L);
        BlockPos camPos = BlockPos.m_274446_(mc.f_91063_.m_109153_().m_90583_());
        BlockPos soundAt = null;
        int amount = (int) (100.0F * f * f) / (status == ParticleStatus.DECREASED ? 2 : 1);
        for (int k = 0; k < amount; k++) {
            int dx = random.m_188503_(21) - 10;
            int dz = random.m_188503_(21) - 10;
            BlockPos top = level.m_5452_(Heightmap.Types.MOTION_BLOCKING, camPos.m_7918_(dx, 0, dz));
            if (top.m_123342_() <= level.m_141937_() || top.m_123342_() > camPos.m_123342_() + 10 || top.m_123342_() < camPos.m_123342_() - 10) {
                continue;
            }
            Holder<Biome> biome = level.m_204166_(top);
            if (biome.m_203334_().m_264600_(top) != w.condition()) {
                continue;
            }
            BlockPos ground = top.m_7495_();
            soundAt = ground;
            if (w.snowStyle() || status == ParticleStatus.MINIMAL) {
                if (status == ParticleStatus.MINIMAL) {
                    break;
                }
                continue;
            }
            double rx = random.m_188500_();
            double rz = random.m_188500_();
            BlockState state = level.m_8055_(ground);
            FluidState fluid = level.m_6425_(ground);
            double h = Math.max(state.m_60812_(level, ground).m_83290_(Direction.Axis.Y, rx, rz), fluid.m_76155_(level, ground));
            ParticleOptions particle = !fluid.m_205070_(FluidTags.f_13132_) && !state.m_60713_(Blocks.f_50450_) && !CampfireBlock.m_51319_(state)
                    ? splash(biome) : ParticleTypes.f_123762_;
            level.m_7106_(particle, ground.m_123341_() + rx, ground.m_123342_() + h, ground.m_123343_() + rz, 0.0, 0.0, 0.0);
        }
        if (soundAt != null && random.m_188503_(3) < rainSoundTime++) {
            rainSoundTime = 0;
            boolean above = soundAt.m_123342_() > camPos.m_123342_() + 1
                    && level.m_5452_(Heightmap.Types.MOTION_BLOCKING, camPos).m_123342_() > Mth.m_14143_(camPos.m_123342_());
            SoundEvent sound = above ? w.special() : w.generic();
            if (sound != null) {
                level.m_245747_(soundAt, sound, SoundSource.WEATHER, above ? 0.1F : 0.2F, above ? 0.5F : 1.0F, false);
            }
        }
    }

    /** 2.21.0: without Ad Astra acid rain splashes into drops of its own colour, not into blue water. */
    private static ParticleOptions splash(Holder<Biome> biome) {
        return StandIns.ACID_SPLASH != null && biome.m_203656_(HAS_ACID_RAIN) ? StandIns.ACID_SPLASH.get() : ParticleTypes.f_123761_;
    }

    // ------------------------------------------------------------------ client tick: storm effects, dust storms

    private static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null || mc.f_91074_ == null) {
            dust = 0F;
            return;
        }
        if (CompatConfig.planetWeatherVisuals() && !mc.m_91104_()) {
            effectsTick(mc, level);
        }
        if (level != dustLevel) {
            // 2.6.12 (space sweep 6 K6): the dust storm belongs to the world it blows in. Its strength used to fade from one
            // shared value at 0.01 a tick, so leaving Mars in a storm carried up to 5 s of red fog into the next world
            dustLevel = level;
            dust = 0F;
        }
        float target = CompatConfig.planetWeatherVisuals() ? PlanetWeather.ClientSide.dustTarget(level.m_46472_().m_135782_()) : 0F;
        dust = target > dust ? Math.min(target, dust + 0.01F) : Math.max(target, dust - 0.01F);
        if (dust <= 0F || mc.m_91104_()) {
            return;
        }
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        // 2.6.14 (the photo survey's "4. fix it", the storm "looks like confetti"): small soft grains streaking with
        // the wind (DustParticle) instead of 24 doubled redstone-dust squares a tick; started upwind so they cross the view
        int n = Math.round(130 * dust) / (status == ParticleStatus.DECREASED ? 3 : 1);
        RandomSource random = level.f_46441_;
        net.minecraft.world.phys.Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double t = level.m_46467_();
        double wind = 0.8 + 0.6 * Math.sin(t / 1700.0) + 0.3 * Math.sin(t / 530.0);   // radians, turning slowly
        double wx = Math.cos(wind);
        double wz = Math.sin(wind);
        double speed = 0.30 + 0.25 * Math.min(1F, dust);   // blocks a tick
        for (int k = 0; k < n; k++) {
            double x = cam.f_82479_ - wx * 12.0 + (random.m_188500_() - 0.5) * 36.0;
            double y = cam.f_82480_ + random.m_188500_() * 14.0 - 4.0;
            double z = cam.f_82481_ - wz * 12.0 + (random.m_188500_() - 0.5) * 36.0;
            pos.m_122169_(x, y, z);
            if (level.m_6924_(Heightmap.Types.MOTION_BLOCKING, pos.m_123341_(), pos.m_123343_()) > pos.m_123342_()) {
                continue;   // under a roof or in the ground: no dust there
            }
            double gust = 0.8 + random.m_188500_() * 0.4;
            level.m_7106_(ModContent.MARS_DUST.get(), x, y, z, wx * speed * gust, (random.m_188500_() - 0.45) * 0.03,
                    wz * speed * gust);
            dustParticles++;
        }
    }

    /** 2.6.18 (space sweep 7 MA7, SheetLightning): the dust storm's strength on this client now (0..1, faded). */
    public static float dustStrength() {
        return dust;
    }

    private static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (dust <= 0F) {
            return;
        }
        float a = Math.min(1F, dust) * 0.8F;
        event.setRed(Mth.m_14179_(a, event.getRed(), DUST_FOG[0]));
        event.setGreen(Mth.m_14179_(a, event.getGreen(), DUST_FOG[1]));
        event.setBlue(Mth.m_14179_(a, event.getBlue(), DUST_FOG[2]));
    }

    private static void fog(ViewportEvent.RenderFog event) {
        if (dust <= 0F || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        stormFog(event.getFarPlaneDistance());
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), FOG[1]));
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), FOG[0]));
        event.setCanceled(true);
    }

    /**
     * 2.6.14: DustFogMixin, at the end of FogRenderer.setupFog after Distant Horizons' own hook (which moves the terrain fog to
     * 4e19 blocks when its vanilla fog is off): the storm's terrain fog again while a storm blows.
     */
    public static void reapplyDustFog(FogRenderer.FogMode mode, float farPlane) {
        if (dust <= 0F || mode != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        stormFog(farPlane);
        if (dhStormW >= 0F) {
            followDh(FOG[0], FOG[1], dhStormW, FOLLOW_STORM);   // fog_cost: DH follows the storm's ramp, as since round 8
            return;
        }
        if (RenderSystem.getShaderFogEnd() > FOG[1]) {
            RenderSystem.setShaderFogEnd(FOG[1]);
            RenderSystem.setShaderFogStart(Math.min(RenderSystem.getShaderFogStart(), FOG[0]));
        }
    }

    // ------------------------------------------------------------------ 2.6.18 round 8: the storm and Distant Horizons
    //
    // The lead's lightning frames (session without a pack): a full storm left the ground sharp to the horizon. The
    // vanilla fog WAS pulled to 40 blocks; Embeddium then leaves out every chunk section the fog hides completely
    // (RenderSectionManager.getEffectiveRenderDistance: min(render distance, fog end + 0.5) while the fog colour is
    // opaque), which is right, but Distant Horizons draws its far terrain first (at the head of the solid layer) all
    // the way in, under its own far fog (here from 0.4 to 1.0 of a 192-chunk radius: 1,229 to 3,072 blocks), so from about
    // 40 blocks on the storm showed DH's sharp LODs. With a shader pack the pack's own haze covers them (and Oculus turns
    // Embeddium's fog culling off), so nothing of this applies there. Same code in 2.6.17.
    //
    // Now, with Distant Horizons drawing the far terrain and no shader pack, the storm has ONE fog for both: a linear ramp
    // whose end shrinks as the dust thickens (40 / dust blocks: sight falls as the dust's density rises; 40 at full
    // strength, the LOD radius at the first ticks), blended from DH's own far fog (as a linear ramp, the DH event of the
    // last frame) to the storm's while the end passes from the LOD radius to the render distance, so neither the onset
    // nor the edge where Embeddium stops drawing chunks shows a seam. The vanilla terrain gets it here; DustStormDhFog
    // gives the same ramp to DH's far fog through DH's own API event. Without DH, or with a pack: the storm's fog as before.

    /** Distant Horizons' LOD radius in blocks; 0 = DH absent or unknown (DustStormDhFog keeps it, read-only). */
    static volatile float dhLodBlocks;
    /** DH's own far fog as a linear ramp, fractions of the LOD radius (DustStormDhFog, from DH's last fog event). */
    static volatile float dhOwnLin0 = 0.44F;
    static volatile float dhOwnLin1 = 0.80F;
    /** This frame's storm fog for DH: -1 = not on the DH path, else the blend 0..1 from DH's own far fog to the storm's. */
    static volatile float dhStormW = -1F;
    /** The render distance (blocks) of this frame's terrain fog. */
    static volatile float dhRenderDistance;
    /** Frames whose DH far fog was the storm's (DustStormDhFog; the logout line). */
    static long dhFogFrames;
    /** {start, end} of the storm's terrain fog this frame (blocks): stormFog(). */
    private static final float[] FOG = new float[2];

    /** The storm's terrain fog this frame into FOG (called only while a storm blows, for the terrain fog). */
    private static void stormFog(float farPlane) {
        float a = Math.min(1F, dust);
        float lod = dhLodBlocks;
        dhRenderDistance = farPlane;
        if (lod > farPlane + 16F && !AirEffects.shaderPackInUse()) {
            float end = Mth.m_14036_(40F / Math.max(a, 1.0E-3F), 40F, lod);   // clamp
            float w = Mth.m_14036_((lod - end) / (lod - farPlane), 0F, 1F);
            FOG[0] = Mth.m_14179_(w, lod * dhOwnLin0, end * 0.1F);
            FOG[1] = Math.max(FOG[0] + 1F, Mth.m_14179_(w, lod * dhOwnLin1, end));
            dhStormW = w;
            return;
        }
        float far = Mth.m_14179_(a * a, farPlane, 40.0F);
        FOG[0] = nearOf(far, far * 0.1F, farPlane);
        FOG[1] = far;
        dhStormW = -1F;
    }

    /** DustStormDhFog: whether this frame's terrain fog is the storm's DH ramp (a storm blows, DH, no shader pack). */
    static boolean dhStormFog() {
        return dust > 0F && dhStormW >= 0F;
    }

    // ------------------------------------------------------------------ 2.6.18 fog_cost (11-28): the other fogs and DH
    //
    // Round 8 gave Distant Horizons' far fog the very ramp the storm gave the vanilla terrain. Two more fogs of ours pull
    // the vanilla terrain fog in without a shader pack and left DH's far terrain sharp behind it the same way: a storm
    // front's haze together with the rain storms' haze, Mars' pale coat after a storm and the great basin's haze
    // (StormFronts), and the giants' layered fog under the decks and in a squall (GasGiantFog). On DH's path each now
    // builds one ramp for both (dhRamp: blended from DH's own far fog, so the onset shows no seam) and hands it over
    // (followDh); the densest fog of ours this frame wins, and DustStormDhFog gives DH the recorded ramp. DH follows the
    // RECORDED ramp, not the vanilla fog's: with DH's own vanilla fog switched on the vanilla terrain keeps its ramp at the
    // render distance where ours is the lighter one (round 8 read the vanilla ramp and so fogged DH out at the render
    // distance at a storm's onset in that setting; this pack has it off). Off DH's path (no DH, its LODs not drawn, or a
    // shader pack: Bons Space Sky draws those skies) nothing changes.

    static final int FOLLOW_STORM = 0;
    static final int FOLLOW_HAZE = 1;
    static final int FOLLOW_GIANTS = 2;
    /** This frame's far fog for DH: -1 = its own, else the blend 0..1 from its own to ours (its colour and far opacity). */
    static volatile float dhFollowW = -1F;
    /** ... the ramp DH follows this frame (blocks) and whose it is (FOLLOW_*). */
    static volatile float dhFollowStart;
    static volatile float dhFollowEnd;
    static volatile int dhFollowSource;
    /** Frames whose DH far fog followed each of ours (DustStormDhFog; the logout line): storm, haze, giants. */
    static final long[] DH_FOLLOW_FRAMES = new long[3];

    /** DustFogMixin, first thing at the end of every fog set-up: nothing follows yet this frame (terrain fog only). */
    public static void beginTerrainFog(FogRenderer.FogMode mode, float farPlane) {
        if (mode == FogRenderer.FogMode.FOG_TERRAIN) {
            dhFollowW = -1F;
            dhRenderDistance = farPlane;
        }
    }

    /** Distant Horizons draws the far terrain beyond this render distance (blocks) and no shader pack is on. */
    static boolean dhPath(float farPlane) {
        return dhLodBlocks > farPlane + 16F && !AirEffects.shaderPackInUse();
    }

    /** Where DH's own far fog ends (blocks; its linear stand-in). */
    static float dhOwnEnd() {
        return dhLodBlocks * dhOwnLin1;
    }

    /**
     * One fog for the vanilla terrain and DH's far terrain, for a fog of ours ending at `end` blocks on DH's path:
     * {start, end, w}. w = how far the ramp has moved from DH's own far fog: 0 while our end lies at or beyond DH's own,
     * 1 once it is inside the render distance (there the ramp is exactly ours, from `nearShare` x end to end, as without
     * DH); between, start and end move from DH's own to ours, so a fog that sets in or lifts shows no seam at the render
     * distance and no jump on the horizon.
     */
    static float[] dhRamp(float end, float nearShare, float farPlane) {
        float ownEnd = dhOwnEnd();
        float ownStart = dhLodBlocks * dhOwnLin0;
        float w = Mth.m_14036_((ownEnd - end) / Math.max(1F, ownEnd - farPlane), 0F, 1F);
        float s = Mth.m_14179_(w, ownStart, end * nearShare);
        float e = Math.max(s + 1F, Mth.m_14179_(w, ownEnd, Math.min(end, ownEnd)));
        return new float[] {s, e, w};
    }

    /**
     * 2.14.0 (bug sweep T24): where a fog of ours that ends at `end` blocks begins, off DH's path. Minecraft's own terrain fog is
     * a narrow edge (the last tenth of the sight), ours begins close by (`own`). Taken over at once, the beginning jumped from 230
     * to 25 blocks in the first tick of a storm's haze, and at one height on the giants. It moves there while our end comes in
     * over the first fifth of the render distance. Under a shader pack, which draws its own fog, as before.
     */
    static float nearOf(float end, float own, float farPlane) {
        if (AirEffects.shaderPackInUse()) {
            return own;
        }
        float vanilla = farPlane - Mth.m_14036_(farPlane / 10F, 4F, 64F);   // FogRenderer.setupFog, FOG_TERRAIN
        return Mth.m_14179_(Mth.m_14036_((1F - end / farPlane) / 0.2F, 0F, 1F), vanilla, own);
    }

    /**
     * A fog of ours on DH's path (called from DustFogMixin's hook, after Distant Horizons' own): the vanilla terrain takes
     * the ramp where it is denser than what it has, and DH follows it unless a denser one of ours is recorded this frame.
     */
    static void followDh(float start, float end, float w, int source) {
        if (dhFollowW >= 0F && end >= dhFollowEnd) {
            return;
        }
        dhFollowW = w;
        dhFollowStart = start;
        dhFollowEnd = end;
        dhFollowSource = source;
        if (RenderSystem.getShaderFogEnd() > end) {
            RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogStart(start);
        }
    }

    private static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (frames > 0 || chFrames > 0 || deadSkips > 0 || jellySkips > 0 || dustParticles > 0 || effectTicks > 0) {
            LOG.info("Bons Space Program [compat]: planet weather renderer this session: {} storm frames drawn, mean {} us, max {} us; Cosmic "
                            + "Horizons rain frames batched {}; its dead textured-weather scans skipped {}, dead effect scans skipped {}; "
                            + "storm effect ticks {}; dust particles {}; Distant Horizons' far fog set to ours in {} frames (the dust storm's "
                            + "{}, a front's or storm's haze {}, the giants' layers {})", frames,
                    frames == 0 ? 0 : nanos / frames / 1000, maxNanos / 1000, chFrames, deadSkips, jellySkips, effectTicks, dustParticles,
                    dhFogFrames, DH_FOLLOW_FRAMES[FOLLOW_STORM], DH_FOLLOW_FRAMES[FOLLOW_HAZE], DH_FOLLOW_FRAMES[FOLLOW_GIANTS]);
        } else if (dhFogFrames > 0) {
            // fog_cost: the haze and the giants' layers follow without a storm frame (the line above is the storm's)
            LOG.info("Bons Space Program [compat]: Distant Horizons' far fog set to ours in {} frames (the dust storm's {}, a front's or storm's "
                    + "haze {}, the giants' layers {})", dhFogFrames, DH_FOLLOW_FRAMES[FOLLOW_STORM], DH_FOLLOW_FRAMES[FOLLOW_HAZE],
                    DH_FOLLOW_FRAMES[FOLLOW_GIANTS]);
        }
        frames = nanos = maxNanos = chFrames = deadSkips = jellySkips = dustParticles = effectTicks = 0;
        dhFogFrames = 0;
        java.util.Arrays.fill(DH_FOLLOW_FRAMES, 0L);
        dhFollowW = -1F;
        dhStormW = -1F;
        cached = null;
        dust = 0F;
        dustLevel = null;   // 2.6.17 (bug sweep D2): the ClientLevel just left was kept until the next world's first frame
        PlanetWeather.ClientSide.reset();
        GravityBubbles.resetLocal();
    }
}
