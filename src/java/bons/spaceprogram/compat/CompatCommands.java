package bons.spaceprogram.compat;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Admin and rig commands under /spaceprogram (SpaceProgramCommands; level 2). Each prints one line, also to the log:
 * weather [dimension [storm|clear [ticks]]]   W12 state per world, or set a world's storm
 * weather dimension front [progress [yaw]]|shower [ticks]|impact [x z]|quake|devil x z   2.6.18 (A17 / A18): the storm
 *                              front starts now (or stands at a progress 0..1, coming from where a camera at that yaw looks),
 *                              a meteor shower, one low impact near a player (or
 *                              at x z), a quake, a dust devil at x z (worlds of planet_squall_cycles / planet_sky_events;
 *                              devils: Mars)
 * gravity at dimension pos | entity target    T3/T4 bubble coverage of a position, an entity's gravity answers
 * fauna cycle dimension pos [force] | census dimension pos radius | despawn dimension pos   L9 around any point
 * fauna spawnrules dimension   the fauna wave's spawn rules (Wildfire elite cooldown state, phantom rule, prefilter)
 * air [target]                 2.1.0 HULL: the cells Ad Astra's air and temperature checks use for the caller or a target
 *                              (world cell, the entity's mapped points, ship cells), whether it stands in a bubble, its
 *                              temperature and where that comes from, and whether a ship roof shelters it from acid rain
 *                              (several lines). {@link #addPublicTo} offers "air" for the caller to every player (the
 *                              target form stays for operators).
 */
public final class CompatCommands {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");

    private CompatCommands() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.m_82127_("weather")
                .executes(ctx -> all(ctx.getSource()))
                .then(Commands.m_82129_("dimension", DimensionArgument.m_88805_())
                        .executes(ctx -> say(ctx, PlanetWeather.describe(dim(ctx))))
                        .then(Commands.m_82127_("storm")
                                .executes(ctx -> say(ctx, PlanetWeather.force(dim(ctx), true, 0)))
                                .then(Commands.m_82129_("ticks", IntegerArgumentType.integer(1))
                                        .executes(ctx -> say(ctx, PlanetWeather.force(dim(ctx), true, IntegerArgumentType.getInteger(ctx, "ticks"))))))
                        .then(Commands.m_82127_("clear")
                                .executes(ctx -> say(ctx, PlanetWeather.force(dim(ctx), false, 0)))
                                .then(Commands.m_82129_("ticks", IntegerArgumentType.integer(1))
                                        .executes(ctx -> say(ctx, PlanetWeather.force(dim(ctx), false, IntegerArgumentType.getInteger(ctx, "ticks"))))))
                        // 2.6.18 (space sweep 7 A17 / A18, lane air_big): the front now, a meteor shower, an impact, a quake
                        .then(Commands.m_82127_("front")
                                .executes(ctx -> say(ctx, PlanetWeather.front(dim(ctx))))
                                // the front at a given progress (0 = just begun, 1 = the storm is here): with doWeatherCycle
                                // off it stays there, so a photo rig can frame it
                                .then(Commands.m_82129_("progress", FloatArgumentType.floatArg(0F, 1F))
                                        .executes(ctx -> say(ctx, PlanetWeather.front(dim(ctx), FloatArgumentType.getFloat(ctx, "progress"))))
                                        // ... coming from the direction a camera at this yaw faces (photo rigs: an open view)
                                        .then(Commands.m_82129_("yaw", FloatArgumentType.floatArg(-360F, 360F))
                                                .executes(ctx -> say(ctx, PlanetWeather.front(dim(ctx), FloatArgumentType.getFloat(ctx, "progress"),
                                                        FloatArgumentType.getFloat(ctx, "yaw")))))))
                        .then(Commands.m_82127_("shower")
                                .executes(ctx -> say(ctx, PlanetWeather.shower(dim(ctx), 0)))
                                .then(Commands.m_82129_("ticks", IntegerArgumentType.integer(20))
                                        .executes(ctx -> say(ctx, PlanetWeather.shower(dim(ctx), IntegerArgumentType.getInteger(ctx, "ticks"))))))
                        .then(Commands.m_82127_("impact")
                                .executes(ctx -> say(ctx, PlanetWeather.impact(dim(ctx))))
                                .then(Commands.m_82129_("x", IntegerArgumentType.integer())
                                        .then(Commands.m_82129_("z", IntegerArgumentType.integer())
                                                .executes(ctx -> say(ctx, PlanetWeather.impact(dim(ctx), IntegerArgumentType.getInteger(ctx, "x"),
                                                        IntegerArgumentType.getInteger(ctx, "z")))))))
                        .then(Commands.m_82127_("quake")
                                .executes(ctx -> say(ctx, PlanetWeather.quake(dim(ctx)))))
                        // a dust devil at x z now (Mars' surface; for photo rigs and tests: devils otherwise come by the clock)
                        .then(Commands.m_82127_("devil")
                                .then(Commands.m_82129_("x", IntegerArgumentType.integer())
                                        .then(Commands.m_82129_("z", IntegerArgumentType.integer())
                                                .executes(ctx -> say(ctx, PlanetWeather.devil(dim(ctx), IntegerArgumentType.getInteger(ctx, "x"),
                                                        IntegerArgumentType.getInteger(ctx, "z")))))))));
        root.then(Commands.m_82127_("gravity")
                .then(Commands.m_82127_("at").then(Commands.m_82129_("dimension", DimensionArgument.m_88805_())
                        .then(Commands.m_82129_("pos", BlockPosArgument.m_118239_())
                                .executes(ctx -> say(ctx, GravityBubbles.describe(dim(ctx), BlockPosArgument.m_264582_(ctx, "pos")))))))
                .then(Commands.m_82127_("entity").then(Commands.m_82129_("target", EntityArgument.m_91449_())
                        .executes(ctx -> say(ctx, entity(EntityArgument.m_91452_(ctx, "target")))))));
        root.then(Commands.m_82127_("fauna")
                .then(Commands.m_82127_("cycle").then(Commands.m_82129_("dimension", DimensionArgument.m_88805_())
                        .then(Commands.m_82129_("pos", BlockPosArgument.m_118239_())
                                .executes(ctx -> say(ctx, SpaceFauna.cycle(dim(ctx), BlockPosArgument.m_264582_(ctx, "pos"), false)))
                                .then(Commands.m_82129_("force", BoolArgumentType.bool())
                                        .executes(ctx -> say(ctx, SpaceFauna.cycle(dim(ctx), BlockPosArgument.m_264582_(ctx, "pos"),
                                                BoolArgumentType.getBool(ctx, "force"))))))))
                .then(Commands.m_82127_("census").then(Commands.m_82129_("dimension", DimensionArgument.m_88805_())
                        .then(Commands.m_82129_("pos", BlockPosArgument.m_118239_())
                                .then(Commands.m_82129_("radius", IntegerArgumentType.integer(1, 512))
                                        .executes(ctx -> say(ctx, SpaceFauna.census(dim(ctx), BlockPosArgument.m_264582_(ctx, "pos"),
                                                IntegerArgumentType.getInteger(ctx, "radius"))))))))
                .then(Commands.m_82127_("despawn").then(Commands.m_82129_("dimension", DimensionArgument.m_88805_())
                        .then(Commands.m_82129_("pos", BlockPosArgument.m_118239_())
                                .executes(ctx -> say(ctx, SpaceFauna.despawnAround(dim(ctx), BlockPosArgument.m_264582_(ctx, "pos")))))))
                // fauna wave: the Wildfire elite state of a world and the spawn rules in force
                .then(Commands.m_82127_("spawnrules").then(Commands.m_82129_("dimension", DimensionArgument.m_88805_())
                        .executes(ctx -> say(ctx, spawnRules(dim(ctx)))))));
        root.then(air());
    }

    /**
     * The root without the operator guard (optional wiring in SpaceProgramCommands): "/spaceprogram air" for the caller,
     * for every player; the target form keeps its own operator requirement.
     */
    public static void addPublicTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(air());
    }

    /** air [target]: the target form needs operator level 2 on its own, so the node is safe under any root. */
    private static LiteralArgumentBuilder<CommandSourceStack> air() {
        return Commands.m_82127_("air")
                .executes(ctx -> air(ctx, ctx.getSource().m_81374_()))
                .then(Commands.m_82129_("target", EntityArgument.m_91449_())
                        .requires(s -> s.m_6761_(2))
                        .executes(ctx -> air(ctx, EntityArgument.m_91452_(ctx, "target"))));
    }

    private static int air(CommandContext<CommandSourceStack> ctx, Entity e) {
        java.util.List<String> lines = new java.util.ArrayList<>(bons.spaceprogram.lifesupport.AirReport.describe(e));
        if (e instanceof net.minecraft.world.entity.LivingEntity living && e.m_9236_() instanceof ServerLevel level) {
            String roof = AcidShelter.roofDescription(level, e.m_20185_(), e.m_20191_().f_82292_, e.m_20189_());
            net.minecraft.core.BlockPos feet = e.m_20183_();
            boolean acid = level.m_204166_(feet).m_203656_(net.minecraft.tags.TagKey.m_203882_(
                    net.minecraft.core.registries.Registries.f_256952_, new net.minecraft.resources.ResourceLocation("ad_astra", "has_acid_rain")));
            // Ad Astra's own rain test: the feet block or the block at the top of the box above them
            boolean raining = level.m_46758_(feet) || level.m_46758_(net.minecraft.core.BlockPos.m_274561_(feet.m_123341_(), e.m_20191_().f_82292_,
                    feet.m_123343_()));
            lines.add("acid rain: " + (acid ? "acid rain biome" : "no acid rain here") + ", rain at feet or head " + raining
                    + ", ship roof " + (roof == null ? "none" : roof) + (living.m_6084_() ? "" : " (dead)")
                    + (CompatConfig.acidRainShipShelter() ? "" : " (acid_rain_ship_shelter off)"));
        }
        // 2.6.12 (space sweep 6 K7): every player may ask "air" for themselves, and each answer wrote its lines to the server
        // log at INFO (a player could fill the log). A player without operator rights gets the lines only; the console and
        // operators (rigs read the log) keep the logged lines
        boolean quiet = ctx.getSource().m_81373_() instanceof net.minecraft.server.level.ServerPlayer && !ctx.getSource().m_6761_(2);
        for (String line : lines) {
            if (quiet) {
                LOG.debug("Bons Space Program [compat]: {}", line);
                ctx.getSource().m_288197_(() -> Component.m_237113_(line), false);
            } else {
                say(ctx, line);
            }
        }
        return lines.size();
    }

    private static String spawnRules(ServerLevel level) {
        return SpawnRules.wildfireState(level) + " wildfire_rules=" + CompatConfig.wildfireSpawnRules() + " phantom_day_rule="
                + CompatConfig.phantomDayRule() + " light_prefilter=" + CompatConfig.spawnLightPrefilter() + " prefilter_types="
                + SpawnRules.prefilter().size() + " moon_surface_lifeless=" + CompatConfig.moonSurfaceLifeless();
    }

    private static ServerLevel dim(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return DimensionArgument.m_88808_(ctx, "dimension");
    }

    private static int say(CommandContext<CommandSourceStack> ctx, String text) {
        LOG.info("Bons Space Program [compat]: {}", text);
        ctx.getSource().m_288197_(() -> Component.m_237113_(text), false);
        return 1;
    }

    private static int all(CommandSourceStack source) {
        int[] n = {0};
        PlanetWeather.forAllLevels(source.m_81377_(), level -> {
            String id = level.m_46472_().m_135782_().toString();
            if (PlanetWeather.manages(level) || "minecraft:overworld".equals(id)) {
                String text = PlanetWeather.describe(level);
                LOG.info("Bons Space Program [compat]: {}", text);
                source.m_288197_(() -> Component.m_237113_(text), false);
                n[0]++;
            }
        });
        return n[0];
    }

    private static String entity(Entity e) {
        float o = GravityBubbles.override(e);
        String ad = ModList.get().isLoaded("ad_astra") ? String.format(Locale.ROOT, "%.3f", AdAstraBridge.gravity(e)) : "-";
        return String.format(Locale.ROOT, "gravity %s at %.2f %.2f %.2f in %s: override=%s adastra=%s nogravity=%s",
                net.minecraft.world.entity.EntityType.m_20613_(e.m_6095_()),
                e.m_20185_(), e.m_20186_(), e.m_20189_(), e.m_9236_().m_46472_().m_135782_(),
                Float.isNaN(o) ? "none" : String.format(Locale.ROOT, "%.2f", o), ad, e.m_20068_());
    }

    /** Ad Astra's own answer (loaded only when Ad Astra is installed). */
    static final class AdAstraBridge {
        private AdAstraBridge() {
        }

        static float gravity(Entity e) {
            return earth.terrarium.adastra.api.systems.GravityApi.API.getGravity(e);
        }
    }
}
