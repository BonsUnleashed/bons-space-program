package bons.spaceprogram.logistics.cargo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Metadata only: never stores or reconstructs inventory. Shared across dimensions in the overworld. Each row also keeps
 * the last notice for its sender (a translatable line, 2.1.0): sent at once when they are online, else marked unread and
 * shown at their next login (welcome).
 */
public final class CargoLedger extends SavedData {
    public static final String SHIPMENT = "BspShipment";
    public static final String OWNER = "BspSender";
    public static final String FILE = "bons_space_program_cargo";
    /** Most queued notices shown at login (the newest); /spaceprogram cargo unread shows the rest (2.5.1). */
    private static final int LOGIN_NOTICES = 8;
    /**
     * Closed rows kept in all. 2.6.12 (space sweep 6 LG3): over the cap the rows go from the sender who holds the most
     * closed rows (rows without a sender count as one sender), read ones before unread ones, oldest first; before, the
     * oldest closed rows of anyone went, so one player's rocket loop emptied everyone's history and unread notices.
     */
    private static final int CLOSED_KEPT = 2048;
    /** 2.6.0: ids of closed shipments whose rows were pruned, at most this many (the oldest go first). */
    private static final int PRUNED_KEPT = 65536;
    private final Map<UUID, CompoundTag> records = new LinkedHashMap<>();
    /**
     * 2.6.0 (space sweep 4 R2): the ids of closed shipments pruned from records, oldest first. 2.5.x forgot a shipment with
     * its row, so an old copy of its rocket or lander (a chunk saved before the delivery and put back) reopened it as new
     * after 2,048 newer shipments had closed and delivered its cargo a second time; begin() now refuses those ids.
     */
    private final java.util.LinkedHashSet<UUID> pruned = new java.util.LinkedHashSet<>();

    public static CargoLedger get(MinecraftServer server) {
        return server.m_129880_(Level.f_46428_).m_8895_().m_164861_(CargoLedger::load, CargoLedger::new, FILE);
    }

    public static CargoLedger load(CompoundTag tag) {
        CargoLedger out = new CargoLedger();
        ListTag list = tag.m_128437_("Shipments", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag row = list.m_128728_(i);
            if (row.m_128403_("Id")) out.records.put(row.m_128342_("Id"), row.m_6426_());
        }
        long[] pruned = tag.m_128467_("Pruned");
        for (int i = 0; i + 1 < pruned.length; i += 2) {
            out.pruned.add(new UUID(pruned[i], pruned[i + 1]));
        }
        return out;
    }

    @Override
    public CompoundTag m_7176_(CompoundTag tag) {
        ListTag list = new ListTag();
        records.values().forEach(row -> list.add(row.m_6426_()));
        tag.m_128365_("Shipments", list);
        long[] pruned = new long[this.pruned.size() * 2];
        int i = 0;
        for (UUID id : this.pruned) {
            pruned[i++] = id.getMostSignificantBits();
            pruned[i++] = id.getLeastSignificantBits();
        }
        tag.m_128388_("Pruned", pruned);
        tag.m_128405_("Schema", 1);
        return tag;
    }

    public static UUID id(Entity entity) {
        CompoundTag tag = entity.getPersistentData();
        return tag.m_128403_(SHIPMENT) ? tag.m_128342_(SHIPMENT) : null;
    }

    public UUID begin(Entity entity, CompoundTag card) {
        return begin(entity, card, null);
    }

    /** plan: where the sender is told the shipment goes (null = the plain state line). Idempotent like the two-argument form. */
    public UUID begin(Entity entity, CompoundTag card, Component plan) {
        UUID id = id(entity);
        if (id != null && (records.containsKey(id) || pruned.contains(id))) return id;   // 2.6.0: a pruned one stays closed
        id = id == null ? UUID.randomUUID() : id;
        entity.getPersistentData().m_128362_(SHIPMENT, id);
        CompoundTag row = new CompoundTag();
        row.m_128362_("Id", id);
        if (card != null && card.m_128403_(OWNER)) row.m_128362_("Owner", card.m_128342_(OWNER));
        row.m_128359_("Destination", card == null ? "" : card.m_128461_(FlightCardItem.DESTINATION));
        row.m_128359_("Route", Component.Serializer.m_130703_(CargoNotices.route(card)));   // 2.6.0 (C4): the list's label
        row.m_128405_("Updates", 0);
        records.put(id, row);
        update(entity, "launched", "", true, plan == null ? null : CargoNotices.notice("launched", CargoNotices.shortId(id), plan));
        prune();
        return id;
    }

    /** 2.6.12 (space sweep 6 LG5): "boarded" = a player rode the unmanned rocket away with its cargo (boarded()). */
    private static boolean terminal(String state) {
        return state.equals("delivered") || state.equals("recovered") || state.equals("dropped") || state.equals("lost")
                || state.equals("boarded");
    }

    /** 2.6.12 (space sweep 6 LG4): the sender of a shipment the ledger holds, or null. */
    public UUID owner(UUID shipment) {
        CompoundTag row = shipment == null ? null : records.get(shipment);
        return row != null && row.m_128403_("Owner") ? row.m_128342_("Owner") : null;
    }

    /**
     * 2.6.12 (space sweep 6 LG1): writes the ledger file now (CargoCommit), the same file and format the autosave writes,
     * which then finds it clean. Without the storage hook the ledger waits for the next autosave, as before.
     */
    boolean writeNow(MinecraftServer server) {
        if (!m_77764_()) {
            return true;
        }
        ServerLevel overworld = server.m_129880_(Level.f_46428_);
        if (overworld != null && overworld.m_8895_() instanceof bons.spaceprogram.logistics.mixin.DataFileInvoker files) {
            m_77757_(files.bsp_logistics$dataFile(FILE));
            return true;
        }
        CargoCommit.warn("ledger");
        return false;
    }

    /** 2.6.12 (LG4): true when the ledger holds this shipment's row or has closed and pruned it (begin() would not add one). */
    public boolean knows(UUID shipment) {
        return shipment != null && (records.containsKey(shipment) || pruned.contains(shipment));
    }

    /** An old saved rocket/lander must not replay a handoff or unload already completed by another entity. */
    public boolean canOperate(Entity entity) {
        UUID id = id(entity);
        CompoundTag row = records.get(id);
        return row != null && !terminal(row.m_128461_("State"))
                && (!row.m_128403_("Entity") || row.m_128342_("Entity").equals(entity.m_20148_()));
    }

    /** True while a shipment whose current carrier is this entity is still under way (its chunk ticket is worth keeping). */
    public boolean inFlight(UUID entity) {
        for (CompoundTag row : records.values()) {
            if (row.m_128403_("Entity") && row.m_128342_("Entity").equals(entity) && !terminal(row.m_128461_("State"))) {
                return true;
            }
        }
        return false;
    }

    public void handoff(Entity from, Entity to, boolean returning, String reason) {
        handoff(from, to, returning, reason, null);
    }

    public void handoff(Entity from, Entity to, boolean returning, String reason, Component notice) {
        UUID id = id(from);
        if (id == null) throw new IllegalStateException("Cargo handoff without shipment");
        to.getPersistentData().m_128362_(SHIPMENT, id);
        to.getPersistentData().m_128379_("BspReturning", returning);
        update(to, returning ? "returning" : "in_flight", reason, true, notice);
    }

    public void update(Entity entity, String state, String reason, boolean force) {
        update(entity, state, reason, force, null);
    }

    /**
     * reason null keeps the last one (a lander's periodic position update must not wipe why it is coming back). The
     * sender hears of every state change (the given notice, else the plain state line) and of every new notice.
     */
    public void update(Entity entity, String state, String reason, boolean force, Component notice) {
        if (!(entity.m_9236_() instanceof ServerLevel level)) return;
        CompoundTag row = records.get(id(entity));
        if (row == null) return;
        String previous = row.m_128461_("State");
        if (terminal(previous)) return;
        String why = reason == null ? row.m_128461_("Reason") : reason;
        if (!force && previous.equals(state) && row.m_128461_("Reason").equals(why) && entity.f_19797_ % 100 != 0) return;
        row.m_128359_("State", state);
        row.m_128359_("Reason", why);
        row.m_128362_("Entity", entity.m_20148_());
        row.m_128359_("Dimension", level.m_46472_().m_135782_().toString());
        row.m_128356_("Position", entity.m_20183_().m_121878_());
        row.m_128356_("Tick", level.m_46467_());
        row.m_128405_("Updates", row.m_128451_("Updates") + 1);
        m_77762_();
        if (notice != null || !previous.equals(state)) {
            notify(level.m_7654_(), row, notice != null ? notice : stateLine(row, state));
        }
    }

    public void paused(UUID entity, String reason) {
        paused(ServerLifecycleHooks.getCurrentServer(), entity, reason);
    }

    public void paused(MinecraftServer server, UUID entity, String reason) {
        for (CompoundTag row : records.values()) {
            if (row.m_128403_("Entity") && row.m_128342_("Entity").equals(entity) && !terminal(row.m_128461_("State"))) {
                row.m_128359_("State", "paused");
                row.m_128359_("Reason", reason);
                m_77762_();
                if (server != null) {
                    BlockPos pos = BlockPos.m_122022_(row.m_128454_("Position"));
                    ResourceLocation dim = ResourceLocation.m_135820_(row.m_128461_("Dimension"));
                    Component where = dim == null ? Component.m_237113_(pos.m_123341_() + " " + pos.m_123342_() + " " + pos.m_123343_())
                            : CargoNotices.place(ResourceKey.m_135785_(Registries.f_256858_, dim), pos);
                    notify(server, row, CargoNotices.notice("paused", CargoNotices.shortId(row.m_128342_("Id")), where));
                }
            }
        }
    }

    public List<CompoundTag> visible(UUID owner, boolean operator) {
        List<CompoundTag> result = new ArrayList<>();
        for (CompoundTag row : records.values()) {
            if (operator || (row.m_128403_("Owner") && row.m_128342_("Owner").equals(owner))) result.add(row.m_6426_());
        }
        return result;
    }

    /** At login: the notices that came while this sender was offline, oldest first, at most LOGIN_NOTICES of them. */
    public void welcome(ServerPlayer player) {
        List<CompoundTag> unread = new ArrayList<>();
        for (CompoundTag row : records.values()) {
            if (row.m_128471_("Unread") && row.m_128403_("Owner") && row.m_128342_("Owner").equals(player.m_20148_())) {
                unread.add(row);
            }
        }
        if (unread.isEmpty()) {
            return;
        }
        unread.sort(Comparator.comparingLong(r -> r.m_128454_("Tick")));
        player.m_213846_(Component.m_237115_("text.bons_space_program.cargo.while_away").m_130940_(ChatFormatting.AQUA));
        int skipped = Math.max(0, unread.size() - LOGIN_NOTICES);
        for (int i = skipped; i < unread.size(); i++) {
            Component line = parse(unread.get(i).m_128461_("Notice"));
            if (line != null) {
                player.m_213846_(line);
            }
        }
        if (skipped > 0) {
            player.m_213846_(Component.m_237110_("text.bons_space_program.cargo.more", skipped).m_130940_(ChatFormatting.GRAY));
        }
        // 2.5.1 (space sweep 4 review): only the notices shown are read; 2.4.x marked the older ones read too, unseen
        for (int i = skipped; i < unread.size(); i++) {
            unread.get(i).m_128379_("Unread", false);
        }
        m_77762_();
    }

    /** 2.5.1: /spaceprogram cargo unread: every notice this sender has not read, oldest first; then they are read. */
    public int unread(ServerPlayer player) {
        List<CompoundTag> unread = new ArrayList<>();
        for (CompoundTag row : records.values()) {
            if (row.m_128471_("Unread") && row.m_128403_("Owner") && row.m_128342_("Owner").equals(player.m_20148_())) {
                unread.add(row);
            }
        }
        if (unread.isEmpty()) {
            player.m_213846_(Component.m_237115_("text.bons_space_program.cargo.no_unread"));
            return 0;
        }
        unread.sort(Comparator.comparingLong(r -> r.m_128454_("Tick")));
        for (CompoundTag row : unread) {
            Component line = parse(row.m_128461_("Notice"));
            if (line != null) {
                player.m_213846_(line);
            }
            row.m_128379_("Unread", false);
        }
        m_77762_();
        return unread.size();
    }

    private static Component stateLine(CompoundTag row, String state) {
        return Component.m_237110_("text.bons_space_program.cargo.update", CargoNotices.shortId(row.m_128342_("Id")),
                Component.m_237115_("text.bons_space_program.cargo.state." + state));
    }

    /** Keeps the notice in the row; the sender reads it now if online, else at the next login. The same line is never repeated. */
    private void notify(MinecraftServer server, CompoundTag row, Component notice) {
        String json = Component.Serializer.m_130703_(notice);
        if (json.equals(row.m_128461_("Notice"))) {
            return;
        }
        row.m_128359_("Notice", json);
        m_77762_();
        if (!row.m_128403_("Owner")) {
            return;
        }
        ServerPlayer player = server == null ? null : server.m_6846_().m_11259_(row.m_128342_("Owner"));
        if (player != null) {
            player.m_213846_(notice);
            row.m_128379_("Unread", false);
        } else {
            row.m_128379_("Unread", true);
        }
    }

    /** 2.6.0 (C4): a row's stored component (its Route, its last Notice), or null. */
    static Component component(CompoundTag row, String key) {
        return parse(row.m_128461_(key));
    }

    private static Component parse(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return Component.Serializer.m_130701_(json);
        } catch (RuntimeException bad) {
            return null;
        }
    }

    private void prune() {
        // 2.6.12 (space sweep 6 LG3): closed rows per sender (null = rows without one), oldest first as records holds them
        Map<UUID, List<CompoundTag>> closedBy = new java.util.HashMap<>();
        int closed = 0;
        for (CompoundTag row : records.values()) {
            if (terminal(row.m_128461_("State"))) {
                closedBy.computeIfAbsent(row.m_128403_("Owner") ? row.m_128342_("Owner") : null, k -> new ArrayList<>()).add(row);
                closed++;
            }
        }
        if (closed > CLOSED_KEPT) {
            for (List<CompoundTag> rows : closedBy.values()) {
                rows.sort(Comparator.comparing((CompoundTag r) -> r.m_128471_("Unread")));   // stable: read first, each oldest first
            }
            while (closed > CLOSED_KEPT) {
                List<CompoundTag> most = null;
                for (List<CompoundTag> rows : closedBy.values()) {
                    if (most == null || rows.size() > most.size()) {
                        most = rows;
                    }
                }
                CompoundTag row = most.remove(0);
                records.remove(row.m_128342_("Id"));
                pruned.add(row.m_128342_("Id"));
                closed--;
            }
        }
        for (var it = pruned.iterator(); pruned.size() > PRUNED_KEPT && it.hasNext(); ) {
            it.next();
            it.remove();
        }
    }

    /**
     * 2.6.0 (space sweep 4 R2): the shipment's current carrier was destroyed (broken, killed or discarded: the void, a
     * command), not unloaded. 2.5.x left such a shipment open for good, and its sender later read "paused until someone
     * comes near" for a carrier that no longer existed. Closed as dropped where the carrier was. Nothing happens for an
     * entity that is no longer its shipment's carrier (a rocket after its hand-off) or a closed shipment (our own discards
     * after a delivery). {@code kind} = the carrier's lang key (rocket, lander). True when the shipment was closed here.
     */
    public boolean destroyed(Entity entity, String kind, Entity.RemovalReason reason) {
        if (!(entity.m_9236_() instanceof ServerLevel level)) return false;
        UUID id = id(entity);
        CompoundTag row = id == null ? null : records.get(id);
        if (row == null || terminal(row.m_128461_("State")) || !row.m_128403_("Entity") || !row.m_128342_("Entity").equals(entity.m_20148_())) {
            return false;
        }
        update(entity, "dropped", "its " + kind + " was destroyed (" + reason.name().toLowerCase(java.util.Locale.ROOT) + ")", true,
                CargoNotices.notice("destroyed", CargoNotices.shortId(id), Component.m_237115_("text.bons_space_program.cargo.carrier." + kind),
                        CargoNotices.place(level.m_46472_(), entity.m_20183_())));
        return true;
    }

    /**
     * 2.6.12 (space sweep 6 LG5): the shipment's rocket is gone after a player rode it (boarded during the countdown and
     * still aboard at lift-off): Ad Astra's own landing took the cargo into that player's lander. Closed as "boarded by
     * name" instead of "destroyed, items dropped", with the same guards as destroyed(). True when the shipment was closed.
     */
    public boolean boarded(Entity rocket, String player) {
        if (!(rocket.m_9236_() instanceof ServerLevel level)) return false;
        UUID id = id(rocket);
        CompoundTag row = id == null ? null : records.get(id);
        if (row == null || terminal(row.m_128461_("State")) || !row.m_128403_("Entity") || !row.m_128342_("Entity").equals(rocket.m_20148_())) {
            return false;
        }
        update(rocket, "boarded", "boarded by " + player, true,
                CargoNotices.notice("boarded", CargoNotices.shortId(id), player, CargoNotices.place(level.m_46472_(), rocket.m_20183_())));
        return true;
    }
}
