package bons.spaceprogram.worlds;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Operator commands (permission 2, under /spaceprogram), also the server-rig entry points (a rig has no player to
 * arrive in Gaia):
 * <ul><li>/spaceprogram worlds gaia status - whether this world has the derelict observatory, where, for whom;</li>
 * <li>/spaceprogram worlds gaia place [force] - places it now if it is missing (force: another one at the next free
 * spot), whatever [worlds] gaia_observatory says;</li>
 * <li>/spaceprogram worlds meteors near - the nearest meteor field planned around the source position (2.6.0);</li>
 * <li>/spaceprogram worlds meteors list &lt;range&gt; - every field planned within range blocks, one METEOR_FIELD line each
 * (rigs force-load these), with the keep-out zone that refuses it, if any;</li>
 * <li>/spaceprogram worlds meteors stats - fields started and the time spent placing rocks in this run;</li>
 * <li>/spaceprogram worlds space_size [size [confirm]] - how far apart this world's planets stand (2.13.0), and changing it.</li></ul>
 */
public final class WorldsCommands {
    private WorldsCommands() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.m_82127_("worlds").then(Commands.m_82127_("space_size").executes(ctx -> size(ctx.getSource()))
                        .then(Commands.m_82129_("size", DoubleArgumentType.doubleArg(1.0, 8.0))
                                .executes(ctx -> size(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "size"), false))
                                .then(Commands.m_82127_("confirm")
                                        .executes(ctx -> size(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "size"), true)))))
                .then(Commands.m_82127_("gaia")
                .then(Commands.m_82127_("status").executes(ctx -> status(ctx.getSource())))
                .then(Commands.m_82127_("place").executes(ctx -> place(ctx.getSource(), false))
                        .then(Commands.m_82127_("force").executes(ctx -> place(ctx.getSource(), true)))))
                .then(Commands.m_82127_("meteors")
                        .then(Commands.m_82127_("near").executes(ctx -> meteors(ctx.getSource(), 8000, true)))
                        .then(Commands.m_82127_("list").then(Commands.m_82129_("range", IntegerArgumentType.integer(64, 50000))
                                .executes(ctx -> meteors(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "range"), false))))
                        .then(Commands.m_82127_("stats").executes(ctx -> {
                            String text = MeteorFields.stats();
                            ctx.getSource().m_288197_(() -> Component.m_237113_(text), false);
                            return 1;
                        }))));
    }

    private static int meteors(CommandSourceStack source, int range, boolean nearestOnly) {
        ServerLevel level = source.m_81372_();
        Vec3 at = source.m_81371_();
        List<MeteorFields.Found> found = MeteorFields.around(level, at.f_82479_, at.f_82480_, at.f_82481_, range);
        if (MeteorFields.source(level) == null) {
            source.m_81352_(Component.m_237113_("No meteor fields in " + level.m_46472_().m_135782_() + " (not a star system)"));
            return 0;
        }
        if (nearestOnly) {
            found = found.stream().filter(f -> f.refusedBy() == null).limit(1).toList();
        }
        if (found.isEmpty()) {
            source.m_288197_(() -> Component.m_237113_("No meteor field within " + range + " blocks"), false);
            return 0;
        }
        String dim = level.m_46472_().m_135782_().toString();
        for (MeteorFields.Found f : found) {
            MeteorFields.Plan p = f.plan();
            String text = "METEOR_FIELD " + dim + " " + p.x() + " " + p.y() + " " + p.z() + " r=" + p.radius() + " rocks=" + p.rocks().size()
                    + " kind=" + p.kind().id + " dist=" + Math.round(f.distance()) + " " + (f.refusedBy() == null ? "ok" : "refused:" + f.refusedBy());
            source.m_288197_(() -> Component.m_237113_(text), false);
        }
        return found.size();
    }

    private static int size(CommandSourceStack source) {
        double now = SpaceSize.of(source.m_81377_());
        source.m_288197_(() -> Component.m_237113_("Space size in this world: " + now + " (new worlds: " + WorldsConfig.spaceSize() + ")"), false);
        return 1;
    }

    private static int size(CommandSourceStack source, double to, boolean go) {
        double now = SpaceSize.of(source.m_81377_());
        if (to == now) {
            source.m_81352_(Component.m_237113_("Space size is " + now + " already"));
            return 0;
        }
        if (go && SpaceSizeMove.busy()) {
            source.m_81352_(Component.m_237113_("The space size is being changed already"));
            return 0;
        }
        SpaceSizeMove.Report r = SpaceSizeMove.run(source, to, go);
        if (r.players() > 0) {
            source.m_81352_(Component.m_237113_("Nobody may be in space while its size changes: " + r.players() + " still there"));
            return 0;
        }
        if (!go) {
            for (String line : r.lines()) {
                source.m_288197_(() -> Component.m_237113_("Would move " + line), false);
            }
            for (String note : r.notes()) {
                source.m_288197_(() -> Component.m_237113_("Note: " + note), false);
            }
        }
        source.m_288197_(() -> Component.m_237113_(go ? "Getting ready to move " + r.ships() + " ships; nobody may go to space until it is done"
                : "Space size " + now + " -> " + to + ": " + r.ships() + " ships would move with their planets; blocks cannot move, so " + r.stations()
                        + " stations and anything else built in space would stay behind. Take ships off the ropes and bearings of such blocks first,"
                        + " back the world up, then add 'confirm'."), go);
        return 1;
    }

    private static ServerLevel gaia(CommandSourceStack source) {
        ServerLevel gaia = source.m_81377_().m_129880_(GaiaObservatory.GAIA);
        if (gaia == null) {
            source.m_81352_(Component.m_237113_(GaiaObservatory.GAIA.m_135782_() + " is not loaded on this server"));
        }
        return gaia;
    }

    private static int status(CommandSourceStack source) {
        ServerLevel gaia = gaia(source);
        if (gaia == null) {
            return 0;
        }
        String text = "Gaia observatory: " + GaiaObservatory.describe(gaia);
        source.m_288197_(() -> Component.m_237113_(text), false);
        return 1;
    }

    private static int place(CommandSourceStack source, boolean force) {
        ServerLevel gaia = gaia(source);
        if (gaia == null) {
            return 0;
        }
        GaiaObservatory.Result r = GaiaObservatory.place(gaia, force, "/spaceprogram (" + source.m_81368_() + ")");
        if (!r.placed()) {
            source.m_81352_(Component.m_237113_("Gaia observatory not placed: " + r.message()
                    + (r.origin() == null ? "" : " (at " + r.origin().m_123341_() + " " + r.origin().m_123342_() + " " + r.origin().m_123343_() + ")")));
            return 0;
        }
        String text = "Placed the derelict observatory in " + GaiaObservatory.GAIA.m_135782_() + " at " + r.origin().m_123341_() + " "
                + r.origin().m_123342_() + " " + r.origin().m_123343_() + " (" + r.size().m_123341_() + " x " + r.size().m_123342_() + " x "
                + r.size().m_123343_() + "), arrival point " + r.arrival().m_123341_() + " " + r.arrival().m_123342_() + " "
                + r.arrival().m_123343_();
        source.m_288197_(() -> Component.m_237113_(text), true);
        return 1;
    }
}
