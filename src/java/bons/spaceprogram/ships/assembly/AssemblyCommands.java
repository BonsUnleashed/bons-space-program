package bons.spaceprogram.ships.assembly;

import bons.spaceprogram.ships.ShipsConfig;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.mod.common.command.arguments.ShipArgument;
import org.valkyrienskies.mod.common.command.commands.DeleteCommand;

/**
 * vtil's commands: assemble every block in a box into a ship (now with the assembler's limits: blacklist, block count,
 * 4,096 span; vtil moved anything, bedrock included), the same one tick later ("async"), and delete ships the way
 * Valkyrien Skies' own /vs delete does.
 *
 * <p>2.1.0 (SHIPS-10): the box is refused when it holds more positions than 8 x max_assemble_blocks (at least 65,536, at
 * most 16.7 million) or reaches into a chunk that is not loaded. The scan reads every position with getBlockState, which
 * loads or generates missing chunks on the server thread, so a mistyped, mostly empty box used to stall the server until
 * the watchdog stopped it. The rocket assembler never had this problem (it walks connected blocks and stops at unloaded
 * chunks).
 */
public final class AssemblyCommands {
    /** The most positions one command may scan, whatever max_assemble_blocks says (256 x 256 x 256). */
    private static final long MAX_SCAN = 16_777_216L;
    /** A box this big is always allowed, however small max_assemble_blocks is (64 x 32 x 32). */
    private static final long MIN_SCAN = 65_536L;

    private AssemblyCommands() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.m_82127_("assemble").then(Commands.m_82129_("from", BlockPosArgument.m_118239_())
                .then(Commands.m_82129_("to", BlockPosArgument.m_118239_())
                        .then(Commands.m_82129_("slug", StringArgumentType.word()).executes(ctx -> assemble(ctx, true, false)))
                        .executes(ctx -> assemble(ctx, false, false)))));
        root.then(Commands.m_82127_("assemble-async").then(Commands.m_82129_("from", BlockPosArgument.m_118239_())
                .then(Commands.m_82129_("to", BlockPosArgument.m_118239_())
                        .then(Commands.m_82129_("slug", StringArgumentType.word()).executes(ctx -> assemble(ctx, true, true)))
                        .executes(ctx -> assemble(ctx, false, true)))));
        root.then(Commands.m_82127_("delete").then(Commands.m_82129_("ships", ShipArgument.Companion.ships())
                .executes(AssemblyCommands::delete)));
    }

    private static int assemble(CommandContext<CommandSourceStack> ctx, boolean hasSlug, boolean later) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.m_81372_();
        BlockPos from = BlockPosArgument.m_118242_(ctx, "from");
        BlockPos to = BlockPosArgument.m_118242_(ctx, "to");
        String slug = hasSlug ? StringArgumentType.getString(ctx, "slug") : null;
        Runnable job = () -> run(source, level, from, to, slug);
        if (later) {
            source.m_81377_().m_6937_(new net.minecraft.server.TickTask(source.m_81377_().m_129921_() + 1, job));
            return 1;
        }
        return run(source, level, from, to, slug);
    }

    private static int run(CommandSourceStack source, ServerLevel level, BlockPos from, BlockPos to, String slug) {
        int minX = Math.min(from.m_123341_(), to.m_123341_());
        int minY = Math.min(from.m_123342_(), to.m_123342_());
        int minZ = Math.min(from.m_123343_(), to.m_123343_());
        int maxX = Math.max(from.m_123341_(), to.m_123341_());
        int maxY = Math.max(from.m_123342_(), to.m_123342_());
        int maxZ = Math.max(from.m_123343_(), to.m_123343_());
        if (maxX - minX > 4096 || maxY - minY > 4096 || maxZ - minZ > 4096) {
            source.m_81352_(Component.m_237115_("bons_space_program.command.assemble.too_big"));
            return 0;
        }
        int max = ShipsConfig.get(ShipsConfig.ASSEMBLER_MAX_BLOCKS);
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        long cap = Math.max(MIN_SCAN, Math.min(8L * max, MAX_SCAN));
        if (volume > cap) {
            source.m_81352_(Component.m_237110_("bons_space_program.command.assemble.too_large", new Object[] {volume, cap}));
            return 0;
        }
        for (int cx = SectionPos.m_123171_(minX); cx <= SectionPos.m_123171_(maxX); cx++) {
            for (int cz = SectionPos.m_123171_(minZ); cz <= SectionPos.m_123171_(maxZ); cz++) {
                if (!level.m_7232_(cx, cz)) {
                    source.m_81352_(Component.m_237110_("bons_space_program.command.assemble.unloaded",
                            new Object[] {SectionPos.m_123223_(cx), SectionPos.m_123223_(cz)}));
                    return 0;
                }
            }
        }
        Set<ResourceLocation> blacklist = new HashSet<>();
        for (String id : ShipsConfig.get(ShipsConfig.ASSEMBLER_BLACKLIST)) {
            ResourceLocation rl = ResourceLocation.m_135820_(id);
            if (rl != null) {
                blacklist.add(rl);
            }
        }
        Set<BlockPos> blocks = new HashSet<>();
        for (BlockPos p : BlockPos.m_121976_(minX, minY, minZ, maxX, maxY, maxZ)) {
            BlockState s = level.m_8055_(p);
            if (Connectivity.separates(s)) {
                continue;
            }
            if (blacklist.contains(ForgeRegistries.BLOCKS.getKey(s.m_60734_()))) {
                source.m_81352_(Component.m_237110_("bons_space_program.command.assemble.blacklisted", new Object[] {p.m_123344_()}));
                return 0;
            }
            blocks.add(p.m_7949_());
            if (blocks.size() > max) {
                source.m_81352_(Component.m_237110_("bons_space_program.command.assemble.too_many", new Object[] {max}));
                return 0;
            }
        }
        ServerShip ship;
        try {
            ship = ShipBuilder.assemble(level, blocks);
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable e) {
            // 2.6.12 (space sweep 6 B7): Valkyrien Skies throws AssertionError("Couldn't move blocks") when its own filter
            // leaves nothing to move; the command dispatcher catches Exceptions only, so that Error stopped the server
            org.apache.logging.log4j.LogManager.getLogger("Bons Space Program")
                    .error("Bons Space Program [ships]: assemble command from {} to {} failed", from, to, e);
            source.m_81352_(Component.m_237115_("bons_space_program.assembler.result.unable_assemble"));
            return 0;
        }
        if (ship == null) {
            source.m_81352_(Component.m_237115_("bons_space_program.command.assemble.empty"));
            return 0;
        }
        String name = slug != null ? slug : "+assemble+" + ship.getId();
        ship.setSlug(name);
        source.m_288197_(() -> Component.m_237110_("bons_space_program.command.assemble.success", new Object[] {name}), true);
        return (int) ship.getId();
    }

    private static int delete(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<ServerShip> ships = new java.util.ArrayList<>();
        for (org.valkyrienskies.core.api.ships.Ship s : ShipArgument.Companion.getShips(ctx, "ships")) {
            if (s instanceof ServerShip ss) {
                ships.add(ss);
            }
        }
        return DeleteCommand.INSTANCE.deleteShip(ctx, ships, false);
    }
}
