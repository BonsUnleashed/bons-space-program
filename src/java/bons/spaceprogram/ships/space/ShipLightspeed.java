package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.api.TravelEvent;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.lointain.cosmos.entity.RocketSeatEntity;
import net.lointain.cosmos.network.CosmosModVariables;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.common.MinecraftForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.LoadedShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider;

/**
 * Lightspeed for ships (STARS / JOURNEY-04, 2.1.0). Cosmic Horizons' planet selector warps only a player sitting in its
 * own rocket seat: its Travel button (TravelCProcedure: the selected planet's travel_x/y/z in the page's
 * travel_dimension) and its Origin button (OriginCProcedure: the page's origin_x/y/z) do nothing for anyone else, so a ship
 * could never leave its star system. Now, when the pilot presses either button while on a loaded ship (standing on it or
 * sitting on it, not in a rocket seat), that ship and everything travelling with it (the usual group: joined ships and
 * ships within 10 blocks, riders and cargo) jump to the same point through the same ShipTeleporter as every other ship
 * trip, arriving at rest and with the same random scatter Cosmic Horizons gives its rockets (+-20, +-8, +-20).
 *
 * <p>Cosmic Horizons' rules stay its own: the hooks sit right before its rocket-seat test, which it reaches only once its
 * unlock rule (the selected planet visited before; the system's planets visited for Origin) and its "in a space world"
 * rule have passed. A static ship does not jump (as everywhere in ShipTravel). The jump runs at the end of that level's
 * next tick, where ShipTravel moves ships too. Cosmic Horizons' travel points lie about 100 blocks off a planet: the
 * arrival counts as a launch, so that planet catches the ship only after it has been 128 blocks clear or touches it.
 */
public final class ShipLightspeed {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /** Jumps asked for during packet handling, run by ShipTravel.tick at the end of their level's tick (server thread). */
    private static final Map<ServerLevel, List<Request>> QUEUED = new HashMap<>();
    private static boolean warned;

    private record Target(ResourceKey<Level> dimension, double x, double y, double z) {
    }

    private record Request(UUID player, long ship, Target target) {
    }

    private ShipLightspeed() {
    }

    /**
     * From CosmicTravelMixin / CosmicOriginMixin (server thread, before Cosmic Horizons' rocket-seat test): queue the
     * jump of the ship under the pilot. True when a jump was queued (Cosmic Horizons then does nothing more, as for anyone
     * who is not in its rocket seat).
     */
    public static boolean selectorPress(LevelAccessor world, Entity entity, boolean origin) {
        if (!(entity instanceof ServerPlayer player) || !(world instanceof ServerLevel level) || player.m_20202_() instanceof RocketSeatEntity) {
            return false;
        }
        LoadedServerShip ship = shipOf(level, player);
        if (ship == null) {
            return false;
        }
        if (ShipsConfig.on(ShipsConfig.DISABLE_TELEPORT)) {
            player.m_5661_(Component.m_237115_("bons_space_program.message.lightspeed.disabled").m_130940_(ChatFormatting.RED), true);
            return false;
        }
        if (ship.isStatic()) {
            player.m_5661_(Component.m_237115_("bons_space_program.message.lightspeed.static").m_130940_(ChatFormatting.RED), true);
            return false;
        }
        Target target;
        try {
            target = target(level, player, origin);
        } catch (RuntimeException e) {
            if (!warned) {
                warned = true;
                LOG.warn("Bons Space Program [ships]: could not read Cosmic Horizons' planet selector target; no ship jump (logged once)", e);
            }
            return false;
        }
        if (target == null || level.m_7654_().m_129880_(target.dimension()) == null) {
            return false;
        }
        List<Request> queue = QUEUED.computeIfAbsent(level, k -> new ArrayList<>());
        for (Request r : queue) {
            if (r.ship() == ship.getId()) {
                return true;
            }
        }
        queue.add(new Request(player.m_20148_(), ship.getId(), target));
        player.m_6915_();
        return true;
    }

    /** ShipTravel.tick: run the jumps queued for this level. */
    static void runQueued(ServerLevel level) {
        if (QUEUED.isEmpty()) {
            return;
        }
        List<Request> queue = QUEUED.remove(level);
        if (queue == null) {
            return;
        }
        for (Request r : queue) {
            jump(level, r);
        }
    }

    /** Forget the queue of a level (it unloads, or ship travel is switched off). */
    public static void forget(Level level) {
        if (!QUEUED.isEmpty()) {
            QUEUED.remove(level);
        }
    }

    private static void jump(ServerLevel level, Request r) {
        LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips().getById(r.ship());
        ServerLevel to = level.m_7654_().m_129880_(r.target().dimension());
        ServerPlayer player = level.m_7654_().m_6846_().m_11259_(r.player());
        if (ship == null || to == null || ship.isStatic() || !VSGameUtilsKt.getDimensionId(level).equals(ship.getChunkClaimDimension())) {
            return;
        }
        Vector3d target = new Vector3d(r.target().x(), r.target().y(), r.target().z());
        Quaterniond turn = new Quaterniond();
        ShipTeleporter teleporter = new ShipTeleporter(level, to, ShipTeleporter.Leg.SPACE_TO_SPACE);
        if (!teleporter.fits(ship)) {
            return;   // 2.6.11 (space sweep 6 F1): it would lose blocks there; ShipFit told the pilot and the crew
        }
        MinecraftForge.EVENT_BUS.post(new TravelEvent.SpaceToSpace(level.m_46472_(), new Vector3d(ship.getTransform().getPositionInWorld()),
                to.m_46472_(), target, turn));
        teleporter.add(ship, target, turn, new Vector3d());
        if (teleporter.isEmpty()) {
            return;   // 2.6.11: refused at the last check in add() (its group grew since fits())
        }
        List<LoadedServerShip> group = teleporter.pending();
        for (LoadedServerShip s : group) {
            LandingRecord record = LandingRecord.get(s);
            if (record.commander != null) {
                CosmicLanding.choosing(record.commander, false);
                record.commander = null;
            }
            record.menuShown = false;
            record.declined = false;
            record.jumpedAcross();
        }
        LOG.info("Bons Space Program [ships]: {} ({}) jumps with {} ship(s) from {} to {} {} {} {} (planet selector)", ship.getSlug(), ship.getId(),
                group.size(), level.m_46472_().m_135782_(), to.m_46472_().m_135782_(), Math.round(target.x), Math.round(target.y),
                Math.round(target.z));
        teleporter.finish();
        if (player != null) {
            player.m_213846_(Component.m_237110_("bons_space_program.message.lightspeed",
                    new Object[] {bons.spaceprogram.logistics.StarSystems.planetName(to.m_46472_())}).m_130940_(ChatFormatting.AQUA));
        }
    }

    /** The loaded ship the player sits on (a seat or anything else in its shipyard) or stands on (Valkyrien Skies' own record). */
    static LoadedServerShip shipOf(ServerLevel level, ServerPlayer player) {
        Long id = null;
        LoadedShip mounted = VSGameUtilsKt.getShipMountedTo(player);
        if (mounted != null) {
            id = mounted.getId();
        }
        if (id == null) {
            LoadedServerShip yard = VSGameUtilsKt.getLoadedShipManagingPos(level, player.m_20201_().m_20183_());
            if (yard != null) {
                id = yard.getId();
            }
        }
        if (id == null && player instanceof IEntityDraggingInformationProvider p && p.getDraggingInformation().isEntityBeingDraggedByAShip()) {
            id = p.getDraggingInformation().getLastShipStoodOn();
        }
        if (id == null) {
            return null;
        }
        LoadedServerShip ship = VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips().getById(id);
        return ship != null && VSGameUtilsKt.getDimensionId(level).equals(ship.getChunkClaimDimension()) ? ship : null;
    }

    /** The point Cosmic Horizons would send its rocket to, read the way TravelC/OriginCProcedure read it (Cosmic Horizons 0.0.7.3). */
    private static Target target(ServerLevel level, ServerPlayer player, boolean origin) {
        CosmosModVariables.PlayerVariables vars = player.getCapability(CosmosModVariables.PLAYER_VARIABLES_CAPABILITY, null).orElse(null);
        if (vars == null) {
            return null;
        }
        ListTag pages = CosmosModVariables.WorldVariables.get(level).planet_sel_data;
        int page = (int) vars.page_sel_index;
        if (pages == null || page < 0 || page >= pages.size() || !(pages.get(page) instanceof StringTag s)) {
            return null;
        }
        JsonObject entry = new Gson().fromJson(s.m_7916_(), JsonObject.class);
        RandomSource random = level.f_46441_;
        double x;
        double y;
        double z;
        if (origin) {
            x = entry.get("origin_x").getAsDouble() + Mth.m_216271_(random, -20, 20);
            y = entry.get("origin_y").getAsDouble() + Mth.m_216271_(random, -8, 8);
            z = entry.get("origin_z").getAsDouble() + Mth.m_216271_(random, -20, 20);
        } else {
            JsonObject objects = entry.get("object_data").getAsJsonObject();
            List<String> keys = List.copyOf(objects.keySet());
            int index = (int) vars.planet_page_sel_index;
            if (index < 0 || index >= keys.size()) {
                return null;
            }
            JsonObject object = objects.get(keys.get(index)).getAsJsonObject();
            x = object.get("travel_x").getAsDouble() + Mth.m_216271_(random, -20, 20);
            y = object.get("travel_y").getAsDouble() + Mth.m_216271_(random, -8, 8);
            z = object.get("travel_z").getAsDouble() + Mth.m_216271_(random, -20, 20);
        }
        ResourceLocation dim = ResourceLocation.m_135820_(entry.get("travel_dimension").getAsString());
        return dim == null ? null : new Target(ResourceKey.m_135785_(Registries.f_256858_, dim), x, y, z);
    }
}
