package bons.spaceprogram.ships;

import bons.spaceprogram.ships.assembly.AssemblyCommands;
import bons.spaceprogram.ships.space.ShipGravity;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3dc;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * /spaceprogram ships reloadgravity | assemble | assemble-async | delete | info [slug] (SpaceProgramCommands; operators,
 * level 2). info (2.1.0): every loaded ship, or the ones with that slug: dimension, world position, speed, static, and
 * the box its blocks fill in its shipyard (where /setblock and /summon reach the ship); for operators and console rigs.
 */
public final class ShipsCommands {
    private ShipsCommands() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> ships) {
        ships.then(Commands.m_82127_("reloadgravity").executes(ctx -> reloadGravity(ctx.getSource())));
        ships.then(Commands.m_82127_("info").executes(ctx -> info(ctx.getSource(), null))
                .then(Commands.m_82129_("slug", StringArgumentType.word()).executes(ctx -> info(ctx.getSource(), StringArgumentType.getString(ctx, "slug")))));
        AssemblyCommands.addTo(ships);
    }

    static int reloadGravity(CommandSourceStack source) {
        int n = 0;
        for (ServerLevel level : source.m_81377_().m_129785_()) {
            if (ShipGravity.update(level, true)) {
                n++;
            }
        }
        int count = n;
        source.m_288197_(() -> Component.m_237110_("bons_space_program.command.reloadgravity", new Object[] {count}), true);
        return n;
    }

    static int info(CommandSourceStack source, String slug) {
        int n = 0;
        for (LoadedServerShip ship : VSGameUtilsKt.getShipObjectWorld(source.m_81377_()).getLoadedShips()) {
            if (slug != null && !slug.equals(ship.getSlug())) {
                continue;
            }
            Vector3dc world = ship.getTransform().getPositionInWorld();
            String dim = ship.getChunkClaimDimension();
            String shown = dim.startsWith("minecraft:dimension:") ? dim.substring("minecraft:dimension:".length()) : dim;
            AABBic yard = ship.getShipAABB();
            Object blocks = yard == null ? Component.m_237115_("bons_space_program.command.ships.no_blocks")
                    : Component.m_237110_("bons_space_program.command.ships.blocks", new Object[] {yard.minX(), yard.minY(), yard.minZ(),
                            yard.maxX() - 1, yard.maxY() - 1, yard.maxZ() - 1});
            Component line = Component.m_237110_("bons_space_program.command.ships.info", new Object[] {String.valueOf(ship.getSlug()), ship.getId(), shown,
                    fmt(world.x()), fmt(world.y()), fmt(world.z()), fmt(ship.getVelocity().length()),
                    ship.isStatic() ? Component.m_237115_("bons_space_program.command.ships.static") : "", blocks});
            source.m_288197_(() -> line, false);
            n++;
        }
        if (n == 0) {
            source.m_81352_(Component.m_237115_("bons_space_program.command.ships.none"));
        }
        return n;
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
