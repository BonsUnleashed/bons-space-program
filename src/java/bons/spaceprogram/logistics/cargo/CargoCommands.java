package bons.spaceprogram.logistics.cargo;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Read-only shipment status: players see their own; operators may inspect all. Never loads remote chunks.
 *
 * <p>2.6.0 (space sweep 4 C4, an assistant's 10-23 review "make cargo routes read like destinations"): the list puts the
 * shipments that need attention first (blocked, paused), then those under way, then the closed ones, newest first in each
 * group, PAGE to a page under a header that counts the groups; attention / active / done filter it; every row names its
 * route ("Europa · Borehole station", stored at launch) and opens its details on a click, and the details say what to do
 * next for a shipment that needs it. 2.5.x printed the last ten rows in ledger order with ids, dimension ids and
 * coordinates. Pads can be named while looking at one (name / unname) or with an anvil-named pad item.
 */
public final class CargoCommands {
    private static final int PAGE = 8;
    private static final double NAME_REACH = 6.0;
    private static final int NAME_MAX = 40;
    private static final String P = "text.bons_space_program.cargo.";

    private enum Group {
        ATTENTION(ChatFormatting.GOLD), ACTIVE(ChatFormatting.AQUA), DONE(ChatFormatting.GRAY);

        final ChatFormatting colour;

        Group(ChatFormatting colour) {
            this.colour = colour;
        }

        static Group of(CompoundTag row) {
            return switch (row.m_128461_("State")) {
                case "blocked", "paused" -> ATTENTION;
                case "delivered", "recovered", "dropped", "lost", "boarded" -> DONE;   // 2.6.12 (LG5): boarded
                default -> ACTIVE;
            };
        }
    }

    private CargoCommands() {}

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> cargo = Commands.m_82127_("cargo")
                .executes(c -> list(c.getSource(), null, 1))
                // 2.5.1: the notices the login message could not show (it shows the newest eight)
                .then(Commands.m_82127_("unread").executes(c -> c.getSource().m_81373_() instanceof ServerPlayer p
                        ? CargoLedger.get(c.getSource().m_81377_()).unread(p) : 0))
                .then(Commands.m_82127_("page").then(Commands.m_82129_("page", IntegerArgumentType.integer(1))
                        .executes(c -> list(c.getSource(), null, IntegerArgumentType.getInteger(c, "page")))))
                .then(Commands.m_82127_("name").then(Commands.m_82129_("name", StringArgumentType.greedyString())
                        .executes(c -> name(c.getSource(), StringArgumentType.getString(c, "name")))))
                .then(Commands.m_82127_("unname").executes(c -> name(c.getSource(), "")));
        for (Group g : Group.values()) {
            String word = g.name().toLowerCase(Locale.ROOT);
            cargo.then(Commands.m_82127_(word).executes(c -> list(c.getSource(), g, 1))
                    .then(Commands.m_82129_("page", IntegerArgumentType.integer(1))
                            .executes(c -> list(c.getSource(), g, IntegerArgumentType.getInteger(c, "page")))));
        }
        cargo.then(Commands.m_82129_("shipment", StringArgumentType.word())
                .executes(c -> detail(c.getSource(), StringArgumentType.getString(c, "shipment"))));
        root.then(cargo);
    }

    private static List<CompoundTag> rows(CommandSourceStack source) {
        UUID owner = source.m_81373_() instanceof ServerPlayer p ? p.m_20148_() : null;
        return CargoLedger.get(source.m_81377_()).visible(owner, source.m_6761_(2));
    }

    private static int list(CommandSourceStack source, Group filter, int page) {
        List<CompoundTag> rows = rows(source);
        int[] count = new int[Group.values().length];
        for (CompoundTag row : rows) {
            count[Group.of(row).ordinal()]++;
        }
        if (filter != null) {
            rows.removeIf(r -> Group.of(r) != filter);
        }
        if (rows.isEmpty()) {
            source.m_288197_(() -> Component.m_237115_(filter == null ? P + "empty" : P + "empty_filter"), false);
            return 0;
        }
        rows.sort(Comparator.comparingInt((CompoundTag r) -> Group.of(r).ordinal()).thenComparing(r -> -r.m_128454_("Tick")));
        int pages = (rows.size() + PAGE - 1) / PAGE;
        int at = Math.min(page, pages);
        source.m_288197_(() -> Component.m_237110_(P + "header", count[0], count[1], count[2], at, pages)
                .m_130940_(ChatFormatting.YELLOW), false);
        for (int i = (at - 1) * PAGE; i < Math.min(rows.size(), at * PAGE); i++) {
            CompoundTag row = rows.get(i);
            source.m_288197_(() -> line(row), false);
        }
        if (at < pages) {
            String next = "/spaceprogram cargo " + (filter == null ? "page " : filter.name().toLowerCase(Locale.ROOT) + " ") + (at + 1);
            source.m_288197_(() -> Component.m_237115_(P + "next_page").m_130938_(s -> s.m_131140_(ChatFormatting.GRAY)
                    .m_131142_(new ClickEvent(ClickEvent.Action.RUN_COMMAND, next))), false);
        }
        return rows.size();
    }

    /** One row: state, short id (click: details), route; for a shipment that needs attention, what to do. */
    private static Component line(CompoundTag row) {
        Group group = Group.of(row);
        UUID id = row.m_128342_("Id");
        MutableComponent state = Component.m_237115_(P + "state." + row.m_128461_("State")).m_130940_(group.colour);
        MutableComponent shortId = Component.m_237113_(CargoNotices.shortId(id)).m_130938_(s -> s.m_131140_(ChatFormatting.WHITE)
                .m_131142_(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/spaceprogram cargo " + id))
                .m_131144_(new HoverEvent(HoverEvent.Action.f_130831_, Component.m_237115_(P + "click"))));
        MutableComponent line = Component.m_237110_(P + "row", state, shortId, route(row));
        Component next = group == Group.ATTENTION ? next(row) : null;
        if (next != null) {
            line.m_130946_(" ").m_7220_(next.m_6881_().m_130940_(ChatFormatting.GRAY));
        }
        return line;
    }

    private static int detail(CommandSourceStack source, String prefix) {
        List<CompoundTag> rows = rows(source);
        rows.removeIf(r -> !r.m_128342_("Id").toString().startsWith(prefix));
        if (rows.size() > 1) {
            source.m_81352_(Component.m_237115_(P + "ambiguous"));
            return 0;
        }
        if (rows.isEmpty()) {
            source.m_288197_(() -> Component.m_237115_(P + "empty"), false);
            return 0;
        }
        CompoundTag row = rows.get(0);
        long ago = Math.max(0L, (source.m_81377_().m_129880_(Level.f_46428_).m_46467_() - row.m_128454_("Tick")) / 1200L);
        source.m_288197_(() -> Component.m_237110_(P + "detail.title", row.m_128342_("Id").toString()).m_130940_(ChatFormatting.YELLOW), false);
        source.m_288197_(() -> Component.m_237110_(P + "detail.route", route(row)), false);
        source.m_288197_(() -> Component.m_237110_(P + "detail.state",
                Component.m_237115_(P + "state." + row.m_128461_("State")).m_130940_(Group.of(row).colour), ago), false);
        source.m_288197_(() -> Component.m_237110_(P + "detail.where", place(row)), false);
        if (!row.m_128461_("Reason").isEmpty()) {
            source.m_288197_(() -> Component.m_237110_(P + "detail.why", row.m_128461_("Reason")), false);
        }
        Component next = next(row);
        if (next != null) {
            source.m_288197_(() -> Component.m_237110_(P + "detail.next", next), false);
        }
        Component notice = CargoLedger.component(row, "Notice");
        if (notice != null) {
            source.m_288197_(() -> Component.m_237110_(P + "detail.notice", notice).m_130940_(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    /** The route stored at launch; rows from before 2.6.0 name only the destination world. */
    private static Component route(CompoundTag row) {
        Component stored = CargoLedger.component(row, "Route");
        if (stored != null) {
            return stored;
        }
        ResourceLocation dim = ResourceLocation.m_135820_(row.m_128461_("Destination"));
        return dim == null ? Component.m_237115_(P + "route.back")
                : Component.m_237110_(P + "route.world", bons.spaceprogram.logistics.StarSystems.planetName(ResourceKey.m_135785_(Registries.f_256858_, dim)));
    }

    /** Where the shipment was last recorded, with the planet's own name. */
    private static Component place(CompoundTag row) {
        BlockPos pos = BlockPos.m_122022_(row.m_128454_("Position"));
        ResourceLocation dim = ResourceLocation.m_135820_(row.m_128461_("Dimension"));
        return dim == null ? Component.m_237113_(pos.m_123341_() + " " + pos.m_123342_() + " " + pos.m_123343_())
                : CargoNotices.place(ResourceKey.m_135785_(Registries.f_256858_, dim), pos);
    }

    /** What the sender can do about it, or null: from the state and the recorded reason (CargoRockets, CargoLanders). */
    private static Component next(CompoundTag row) {
        String reason = row.m_128461_("Reason");
        return switch (row.m_128461_("State")) {
            case "blocked" -> reason.contains("storage full") ? Component.m_237110_(P + "next.pad_full", place(row))
                    : reason.contains("no safe room") ? Component.m_237110_(P + "next.no_room", place(row))
                    : Component.m_237110_(P + "next.blocked", place(row));
            case "paused" -> Component.m_237110_(P + "next.paused", place(row));
            case "returning" -> reason.contains("is gone") ? Component.m_237115_(P + "next.rebind") : Component.m_237115_(P + "next.returning");
            case "dropped" -> Component.m_237110_(P + "next.dropped", place(row));
            default -> null;
        };
    }

    /** Names (or, with empty text, unnames) the cargo pad the player looks at, within NAME_REACH blocks. */
    private static int name(CommandSourceStack source, String text) {
        if (!(source.m_81373_() instanceof ServerPlayer player)) {
            return 0;
        }
        HitResult hit = player.m_19907_(NAME_REACH, 0.0F, false);
        if (hit.m_6662_() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult block)
                || !(player.m_9236_().m_7702_(block.m_82425_()) instanceof CargoPadBlockEntity pad)) {
            source.m_81352_(Component.m_237115_(P + "name.look"));
            return 0;
        }
        // 2.6.8 (space sweep 5 review W7): only a player who may use the pad where it stands names it (not in adventure or
        // spectator mode, not under spawn protection); before, anyone could rename anyone's pad
        if (!player.m_36326_() || !player.m_9236_().m_7966_(player, block.m_82425_())) {
            source.m_81352_(Component.m_237115_(P + "name.denied"));
            return 0;
        }
        String clean = text.strip();
        if (clean.length() > NAME_MAX) {
            clean = clean.substring(0, NAME_MAX);
        }
        Component name = clean.isEmpty() ? null : Component.m_237113_(clean);
        pad.setPadName(name);
        source.m_288197_(() -> name == null ? Component.m_237115_(P + "name.cleared") : Component.m_237110_(P + "name.set", name), false);
        return 1;
    }
}
