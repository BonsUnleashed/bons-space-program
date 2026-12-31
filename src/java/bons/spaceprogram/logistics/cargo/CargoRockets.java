package bons.spaceprogram.logistics.cargo;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import bons.spaceprogram.logistics.advancement.SpaceTriggers;
import bons.spaceprogram.logistics.compat.VsBridge;
import earth.terrarium.adastra.api.planets.Planet;
import earth.terrarium.adastra.api.planets.PlanetApi;
import earth.terrarium.adastra.common.config.AdAstraConfig;
import earth.terrarium.adastra.common.container.VehicleContainer;
import earth.terrarium.adastra.common.entities.vehicles.Lander;
import earth.terrarium.adastra.common.entities.vehicles.Rocket;
import earth.terrarium.adastra.common.registry.ModEntityTypes;
import earth.terrarium.adastra.common.tags.ModFluidTags;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.valkyrienskies.core.api.ships.Ship;

/**
 * Sweep P8: an unmanned Ad Astra rocket (launched by redstone on its pad) that reaches the top of its flight no longer
 * explodes with its cargo. It carries what Ad Astra's own landing carries (slot 0 the rocket item with its remaining
 * fuel, slots 1-10 the rocket's 10 slots) to the cargo pad its flight card names. 2.1.0 routing:
 * <ul><li>a lander comes down onto the pad when the lander's 3 x 3 footprint has room above it: from drop_height above,
 * or just under a roof (LOGISTICS-01); with fewer than 4 free blocks (a covered or deep pad), and always for a pad on a
 * Valkyrien Skies ship, which can move (LOGISTICS-02), the cargo docks straight into the pad, no lander;</li>
 * <li>what cannot go there comes back: no card, a card without a pad (the owner 2026-10-15: no more chests at the world
 * spawn, LOGISTICS-06), pad or ship gone (LOGISTICS-04), world not loaded, rocket tier too low, planet disabled, and what
 * a docking pad had no room for. It goes to the card's recovery home pad (same rules), else down at the launch site;</li>
 * <li>the sender (the card's last user) is told at launch, on the way and where it ended (CargoLedger, also offline).</li></ul>
 * Cargo is never deleted, unless return_without_card is off: then a returning shipment gets Ad Astra's explosion.
 */
public final class CargoRockets {
    /** Rocket persistent data: the block where an unmanned rocket's countdown began (its launch site). */
    public static final String LAUNCH = "BspLaunch";
    /** Fewer free blocks than this above a pad (the lander is 1.2 wide and 2 high: its 3 x 3 columns): dock straight in. */
    static final int MIN_ROOM = 4;
    private static final int LANDER_HEIGHT = 2;
    private static final int SLOTS = 11;

    private CargoRockets() {
    }

    /** A cargo pad a shipment can go to: its level now (a ship's pad follows the ship), position, ship id (0 = none) and name. */
    private record Stop(ServerLevel level, BlockPos pos, long ship, String shipName) {
        boolean onShip() {
            return ship != 0;
        }

        MutableComponent describe() {
            return onShip() ? CargoNotices.ship(shipName, level.m_46472_()) : CargoNotices.pad(level, pos);   // 2.6.0: by its name
        }

        String log() {
            return (onShip() ? "cargo pad on ship " + shipName + " at " : "cargo pad ") + pos.m_123341_() + " " + pos.m_123342_() + " "
                    + pos.m_123343_() + " in " + level.m_46472_().m_135782_();
        }
    }

    /** Why a shipment does not go where its card says: the first reason found, for the log and for the sender. */
    private static final class Why {
        String log;
        Component text;

        void set(String log, Component text) {
            if (this.log == null) {
                this.log = log;
                this.text = text;
            }
        }
    }

    /** From Rocket.flightTick at its first explode() (y >= atmosphereLeave, no player aboard). True = handled. */
    public static boolean deliver(Rocket rocket) {
        if (!SpaceConfig.cargo() || !(rocket.m_9236_() instanceof ServerLevel from)) {
            return false;
        }
        MinecraftServer server = from.m_7654_();
        VehicleContainer cargo = rocket.inventory();
        ItemStack card = FlightCardItem.findCard(cargo);
        CompoundTag cardTag = card == null ? null : card.m_41783_();
        CargoLedger ledger = CargoLedger.get(server);
        ledger.begin(rocket, cardTag);
        if (!ledger.canOperate(rocket)) return true;
        String id = CargoNotices.shortId(CargoLedger.id(rocket));
        Why why = new Why();
        Stop target = null;
        FlightCardItem.Destination dest = card == null ? null : FlightCardItem.destination(card);
        if (card == null) {
            why.set("no flight card", CargoNotices.why("no_card"));
        } else if (dest == null || dest.pad() == null) {
            why.set("the flight card names no pad", CargoNotices.why("no_pad"));
        } else {
            target = resolve(server, from, rocket, dest.dimension(), dest.pad(), FlightCardItem.ship(card), FlightCardItem.shipName(card), why, true);
        }
        if (target == null && !SpaceConfig.cargoReturn()) {
            return lost(rocket, ledger, id, why, null);
        }
        // 2.6.12 (space sweep 6 LG1): the pads this delivery docks into, the rocket's and lander's chunks and the ledger are
        // written the moment the step ends (CargoCommit), in docked / fly / chestAtSite / dropInstead
        CargoCommit commit = new CargoCommit();
        int stacks = 0;
        SimpleContainer load = new SimpleContainer(SLOTS);
        load.m_6836_(0, rocket.getDropStack());
        for (int i = 0; i < cargo.m_6643_() && i + 1 < SLOTS; i++) {
            ItemStack s = cargo.m_8020_(i);
            if (!s.m_41619_()) {
                stacks++;
            }
            load.m_6836_(i + 1, s);
        }
        MutableComponent partial = null;
        if (target != null && docks(target)) {
            int docked = dock(target, load);
            if (docked > 0) {
                commit.block(target.level(), target.pos());
            }
            if (occupied(load) == 0) {
                return docked(rocket, ledger, target, false, "", CargoNotices.notice("docked", id, target.describe()), stacks, commit);
            }
            partial = docked == 0 ? null : CargoNotices.notice("partial", id, docked, target.describe());
            why.set(target.log() + " full after " + docked + " stack(s) docked", CargoNotices.why("pad_full"));
            if (!SpaceConfig.cargoReturn()) {
                return lost(rocket, ledger, id, why, partial);   // the docked stacks stay in the pad; the rest goes with Ad Astra's explosion
            }
            target = null;
        }
        if (target != null) {
            return fly(rocket, ledger, from, target.level(), start(target), target.pos(), false, load, why,
                    CargoNotices.notice("in_flight", id, target.describe()), stacks, target.log(), commit);
        }
        // coming back: the card's recovery home pad, else the launch site
        Why homeWhy = new Why();
        Stop home = home(server, from, rocket, cardTag, homeWhy);
        if (home != null && docks(home)) {
            if (dock(home, load) > 0) {
                commit.block(home.level(), home.pos());
            }
            if (occupied(load) == 0) {
                MutableComponent n = partial != null ? partial.m_130946_(" ").m_7220_(CargoNotices.notice("rest_docked", home.describe()))
                        : CargoNotices.notice("docked_back", id, home.describe(), why.text);
                return docked(rocket, ledger, home, true, why.log, n, stacks, commit);
            }
            homeWhy.set(home.log() + " full", null);
            home = null;
        }
        if (home != null) {
            return fly(rocket, ledger, from, home.level(), start(home), home.pos(), true, load, why,
                    back(id, partial, home.describe(), why), stacks, "recovery home " + home.log(), commit);
        }
        BlockPos site = launchSite(rocket);
        Vec3 at = ground(from, site.m_123341_() + 0.5, site.m_123343_() + 0.5, SpaceConfig.cargoDropHeight());
        MutableComponent siteName = CargoNotices.site(from.m_46472_(), site);
        String logSite = "launch site " + site.m_123341_() + " " + site.m_123342_() + " " + site.m_123343_()
                + (homeWhy.log == null ? "" : " (home: " + homeWhy.log + ")");
        if (at == null) {
            return chestAtSite(rocket, ledger, from, site, load, why, id, stacks, commit);
        }
        return fly(rocket, ledger, from, from, at, null, true, load, why, back(id, partial, siteName, why), stacks, logSite, commit);
    }

    /** From Rocket.initiateLaunchSequence (server): launch trigger for players aboard; unmanned rockets keep their chunk. */
    public static void onLaunch(Rocket rocket) {
        if (!(rocket.m_9236_() instanceof ServerLevel level)) {
            return;
        }
        boolean manned = false;
        boolean efficient = rocket.fluidContainer().getFirstFluid().getFluid().m_205067_(ModFluidTags.EFFICIENT_FUEL);
        for (Entity e : rocket.m_20197_()) {
            if (e instanceof ServerPlayer p) {
                manned = true;
                SpaceTriggers.ROCKET_LAUNCH.fire(p, Map.of("efficient_fuel", Boolean.toString(efficient), "tier", Integer.toString(rocket.tier())));
                bons.spaceprogram.logistics.stations.CrewFlights.tell(p, rocket);
            }
        }
        if (!manned && SpaceConfig.cargo() && SpaceConfig.cargoForceLaunch()) {
            CargoTickets.force(level, rocket.m_20148_(), rocket.m_146902_(), SpaceConfig.cargoForcedTicks());
        }
        if (!manned && SpaceConfig.cargo()) {
            rocket.getPersistentData().m_128356_(LAUNCH, rocket.m_20183_().m_121878_());
            bons.spaceprogram.sound.PadSounds.out(level, rocket.m_20183_());   // 2.12.0 (N1)
            ItemStack card = FlightCardItem.findCard(rocket.inventory());
            CargoLedger.get(level.m_7654_()).begin(rocket, card == null ? null : card.m_41783_(), plan(level, rocket, card));
        }
    }

    /** True when a lander has no room to come down onto this pad (or the pad is on a ship): the cargo docks straight in. */
    public static boolean docksStraightIn(Level level, BlockPos pad) {
        return VsBridge.shipAt(level, pad) != null || room(level, pad, MIN_ROOM) < MIN_ROOM;
    }

    /** What the sender is told at launch: where the card sends the shipment (the route is settled at the top of the flight). */
    private static Component plan(ServerLevel level, Rocket rocket, ItemStack card) {
        FlightCardItem.Destination d = card == null ? null : FlightCardItem.destination(card);
        if (d != null && d.pad() != null) {
            long ship = FlightCardItem.ship(card);
            return CargoNotices.plan("to", ship != 0 ? CargoNotices.ship(FlightCardItem.shipName(card), d.dimension())
                    : CargoNotices.pad(d.dimension(), d.pad(), FlightCardItem.padName(card.m_41783_())));
        }
        Component back = CargoNotices.site(level.m_46472_(), rocket.m_20183_());
        CompoundTag tag = card == null ? null : card.m_41783_();
        if (tag != null && tag.m_128425_(FlightCardItem.HOME, 10)) {
            CompoundTag h = tag.m_128469_(FlightCardItem.HOME);
            ResourceLocation hid = ResourceLocation.m_135820_(h.m_128461_(FlightCardItem.DESTINATION));
            if (hid != null) {
                ResourceKey<Level> hdim = ResourceKey.m_135785_(Registries.f_256858_, hid);
                back = h.m_128454_(FlightCardItem.SHIP) != 0 ? CargoNotices.ship(h.m_128461_(FlightCardItem.SHIP_NAME), hdim)
                        : CargoNotices.pad(hdim, BlockPos.m_122022_(h.m_128454_(FlightCardItem.PAD)));
            }
        }
        return CargoNotices.plan("back", back, CargoNotices.why(card == null ? "no_card" : "no_pad"));
    }

    /**
     * The pad at pos as a stop, or null with the reason in why. A pad on a ship is looked up in the ship's level now (and
     * a pad bound before 2.1.0 is recognised as a ship pad by its shipyard position). checkTier off: a recovery home in the
     * launch world needs no tier.
     */
    private static Stop resolve(MinecraftServer server, ServerLevel from, Rocket rocket, ResourceKey<Level> dimension, BlockPos pos, long ship,
                                String shipName, Why why, boolean checkTier) {
        ServerLevel level;
        if (ship != 0) {
            level = VsBridge.shipLevel(server, ship);
            if (level == null) {
                why.set("ship " + shipName + " is gone", CargoNotices.why("ship_gone", shipName));
                return null;
            }
        } else {
            level = dimension == null ? null : server.m_129880_(dimension);
            if (level == null) {
                why.set("destination world not loaded", CargoNotices.why("world"));
                return null;
            }
        }
        Planet record = PlanetApi.API.getPlanet(level.m_46472_());
        if ((checkTier || level != from) && record != null && rocket.tier() < record.tier()) {
            why.set("rocket tier " + rocket.tier() + " below the planet's " + record.tier(), CargoNotices.why("tier", rocket.tier(), record.tier()));
            return null;
        }
        if (disabled(level.m_46472_())) {
            why.set("planet disabled in Ad Astra's config", CargoNotices.why("disabled"));
            return null;
        }
        level.m_6325_(pos.m_123341_() >> 4, pos.m_123343_() >> 4);
        if (CargoPadBlockEntity.at(level, pos) == null || (ship != 0 && !VsBridge.shipOwns(level, pos, ship))) {
            if (ship != 0) {
                why.set("cargo pad on ship " + shipName + " is gone", CargoNotices.why("ship_pad_gone", shipName));
            } else {
                why.set("cargo pad at " + pos.m_123341_() + " " + pos.m_123342_() + " " + pos.m_123343_() + " is gone",
                        CargoNotices.why("pad_gone", pos.m_123341_(), pos.m_123342_(), pos.m_123343_()));
            }
            return null;
        }
        if (ship == 0) {
            Ship on = VsBridge.shipAt(level, pos);
            if (on != null) {
                return new Stop(level, pos, on.getId(), VsBridge.shipName(on));
            }
        }
        return new Stop(level, pos, ship, shipName);
    }

    /** The card's recovery home pad (sneak-use on a pad) as a stop, or null. */
    private static Stop home(MinecraftServer server, ServerLevel from, Rocket rocket, CompoundTag cardTag, Why why) {
        if (cardTag == null || !cardTag.m_128425_(FlightCardItem.HOME, 10)) {
            return null;
        }
        CompoundTag h = cardTag.m_128469_(FlightCardItem.HOME);
        ResourceLocation hid = ResourceLocation.m_135820_(h.m_128461_(FlightCardItem.DESTINATION));
        ResourceKey<Level> dimension = hid == null ? null : ResourceKey.m_135785_(Registries.f_256858_, hid);
        return resolve(server, from, rocket, dimension, BlockPos.m_122022_(h.m_128454_(FlightCardItem.PAD)), h.m_128454_(FlightCardItem.SHIP),
                h.m_128461_(FlightCardItem.SHIP_NAME), why, false);
    }

    private static boolean docks(Stop stop) {
        return stop.onShip() || room(stop.level(), stop.pos(), MIN_ROOM) < MIN_ROOM;
    }

    /** Moves what the pad takes out of load (copies in, the rest stays); returns how many stacks went in whole or in part. */
    private static int dock(Stop stop, SimpleContainer load) {
        CargoPadBlockEntity pad = CargoPadBlockEntity.at(stop.level(), stop.pos());
        if (pad == null) {
            return 0;
        }
        int[] before = new int[SLOTS];
        for (int i = 0; i < SLOTS; i++) {
            before[i] = load.m_8020_(i).m_41613_();
        }
        pad.receive(load);
        int moved = 0;
        for (int i = 0; i < SLOTS; i++) {
            if (before[i] > 0 && load.m_8020_(i).m_41613_() < before[i]) {
                moved++;
            }
        }
        return moved;
    }

    /** Free height above a pad for a lander's 3 x 3 columns, counted from the block above the pad, at most want. */
    static int room(Level level, BlockPos pad, int want) {
        int bottom = pad.m_123342_() + 1;
        int top = Math.min(bottom + want, level.m_151558_());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = bottom; y < top; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    p.m_122178_(pad.m_123341_() + dx, y, pad.m_123343_() + dz);
                    if (!level.m_8055_(p).m_60812_(level, p).m_83281_()) {
                        return y - bottom;
                    }
                }
            }
        }
        return Math.max(0, top - bottom);
    }

    /** Where a lander starts over this pad: drop_height above it, or just under whatever is in the way (a roof, a cave). */
    private static Vec3 start(Stop stop) {
        int drop = SpaceConfig.cargoDropHeight();
        int room = room(stop.level(), stop.pos(), drop + LANDER_HEIGHT);
        double up = room >= drop + LANDER_HEIGHT ? drop : room - LANDER_HEIGHT - 0.05;
        BlockPos pad = stop.pos();
        return new Vec3(pad.m_123341_() + 0.5, pad.m_123342_() + 1 + up, pad.m_123343_() + 0.5);
    }

    private static BlockPos launchSite(Rocket rocket) {
        CompoundTag data = rocket.getPersistentData();
        return data.m_128425_(LAUNCH, 4) ? BlockPos.m_122022_(data.m_128454_(LAUNCH))
                : BlockPos.m_274561_(rocket.m_20185_(), rocket.m_20186_(), rocket.m_20189_());
    }

    private static MutableComponent back(String id, MutableComponent partial, MutableComponent place, Why why) {
        return partial != null ? partial.m_130946_(" ").m_7220_(CargoNotices.notice("rest_back", place))
                : CargoNotices.notice("returning", id, place, why.text == null ? Component.m_237113_("") : why.text);
    }

    /** A lander with what is left in load, from at, onto pad (null: the ground there). */
    private static boolean fly(Rocket rocket, CargoLedger ledger, ServerLevel from, ServerLevel to, Vec3 at, BlockPos pad, boolean returning,
                               SimpleContainer load, Why why, Component notice, int stacks, String target, CargoCommit commit) {
        MinecraftServer server = from.m_7654_();
        Lander lander = ModEntityTypes.LANDER.get().m_20615_(to);
        if (lander == null) {
            return dropInstead(rocket, ledger, from, load, "no lander entity", commit);
        }
        double y = Math.min(at.f_82480_, to.m_151558_() - 4);
        lander.m_7678_(at.f_82479_, y, at.f_82481_, rocket.m_146908_(), 0.0F);
        VehicleContainer hold = lander.inventory();
        for (int i = 0; i < SLOTS && i < hold.m_6643_(); i++) {
            hold.m_6836_(i, load.m_8020_(i));
            load.m_6836_(i, ItemStack.f_41583_);
        }
        CompoundTag tag = new CompoundTag();
        tag.m_128359_("From", from.m_46472_().m_135782_().toString());
        tag.m_128356_("Launched", to.m_46467_());
        if (pad != null) {
            tag.m_128356_(CargoLanders.PAD, pad.m_121878_());
        }
        tag.m_128362_(CargoLanders.ROCKET, rocket.m_20148_());   // 2.6.0: its chunk ticket is released when this lander is done
        java.util.UUID sender = ledger.owner(CargoLedger.id(rocket));
        if (sender != null) {
            tag.m_128362_(CargoLedger.OWNER, sender);   // 2.6.12 (LG4): a row adopted later (CargoLanders.adopt) keeps its sender
        }
        lander.getPersistentData().m_128365_(CargoLanders.KEY, tag);
        CargoTickets.force(to, lander.m_20148_(), new ChunkPos(BlockPos.m_274561_(at.f_82479_, y, at.f_82481_)), SpaceConfig.cargoForcedTicks());
        if (!to.m_7967_(lander)) {
            CargoTickets.release(server, lander.m_20148_());
            for (int i = 0; i < SLOTS && i < hold.m_6643_(); i++) {
                load.m_6836_(i, hold.m_8020_(i));
                hold.m_6836_(i, ItemStack.f_41583_);
            }
            return dropInstead(rocket, ledger, from, load, "the lander could not be added to " + to.m_46472_().m_135782_(), commit);
        }
        ledger.handoff(rocket, lander, returning, why.log == null ? "" : why.log, notice);
        clear(rocket.inventory());
        // 2.6.0 (space sweep 4 R2): the rocket's chunk ticket stays until the lander is done (CargoLanders.done). Released
        // here, that chunk could unload and be saved without the rocket before the next autosave wrote the lander's chunk
        // and the ledger: a hard crash in between lost the cargo. Kept forced, the three are saved together.
        rocket.m_146870_();
        // 2.6.12 (space sweep 6 LG1): and written together now: the rocket's chunk without it, the lander's chunk with the
        // load, any pad a partial docking filled, the ledger's hand-off
        commit.entity(rocket).entity(lander).write(server);
        Logistics.LOG.info("Bons Space Program [logistics]: cargo rocket (tier {}) from {} {} {} {} -> {} {} {} {}: {}{}{} ({} cargo stacks + rocket item)",
                rocket.tier(), from.m_46472_().m_135782_(), (int) rocket.m_20185_(), (int) rocket.m_20186_(), (int) rocket.m_20189_(),
                to.m_46472_().m_135782_(), (int) at.f_82479_, (int) y, (int) at.f_82481_, returning ? "coming back to " : "onto ", target,
                why.log == null ? "" : " (" + why.log + ")", stacks);
        return true;
    }

    /** Everything went into a pad without a lander. */
    private static boolean docked(Rocket rocket, CargoLedger ledger, Stop stop, boolean returning, String why, Component notice, int stacks,
                                  CargoCommit commit) {
        clear(rocket.inventory());
        bons.spaceprogram.sound.PadSounds.in(stop.level(), stop.pos());   // 2.12.0 (N1)
        ledger.update(rocket, returning ? "recovered" : "delivered", "docked into " + stop.log() + (why == null || why.isEmpty() ? "" : " (" + why + ")"),
                true, notice);
        CargoTickets.release(rocket.m_9236_().m_7654_(), rocket.m_20148_());
        rocket.m_146870_();
        commit.entity(rocket).write(rocket.m_9236_().m_7654_());   // 2.6.12 (LG1): the pad(s), the launch chunk without the rocket, the ledger
        Logistics.LOG.info("Bons Space Program [logistics]: cargo rocket (tier {}) at {} {} {} docked its cargo straight into the {}{} ({} cargo stacks + rocket item)",
                rocket.tier(), (int) rocket.m_20185_(), (int) rocket.m_20186_(), (int) rocket.m_20189_(), stop.log(),
                why == null || why.isEmpty() ? "" : " (" + why + ")", stacks);
        return true;
    }

    /** Nothing under the launch site any more (the void): the cargo waits in a chest at the launch spot itself. */
    private static boolean chestAtSite(Rocket rocket, CargoLedger ledger, ServerLevel from, BlockPos site, SimpleContainer load, Why why,
                                       String id, int stacks, CargoCommit commit) {
        BlockPos spot = CargoLanders.chestSpot(from, site.m_7494_());
        Boolean empty = spot == null ? null : CargoLanders.fillChest(from, spot, load);
        if (spot != null && empty != null) {
            commit.block(from, spot);   // 2.6.12 (LG1): what went into the chest (all of it, or the part a full chest took)
        }
        if (empty == null || !empty) {
            return dropInstead(rocket, ledger, from, load, "no ground and no room for a chest at the launch site", commit);
        }
        clear(rocket.inventory());
        ledger.update(rocket, "recovered", "chest " + spot.m_123341_() + " " + spot.m_123342_() + " " + spot.m_123343_() + " at the launch site (no ground)",
                true, CargoNotices.notice("recovered", id, CargoNotices.chest(from.m_46472_(), spot)));
        CargoTickets.release(from.m_7654_(), rocket.m_20148_());
        rocket.m_146870_();
        commit.entity(rocket).write(from.m_7654_());   // 2.6.12 (LG1): the chest, the launch chunk without the rocket, the ledger
        Logistics.LOG.info("Bons Space Program [logistics]: cargo rocket at {} {} {}: no ground under the launch site, {} cargo stacks + rocket item in a chest at {} {} {}{}",
                (int) rocket.m_20185_(), (int) rocket.m_20186_(), (int) rocket.m_20189_(), stacks, spot.m_123341_(), spot.m_123342_(),
                spot.m_123343_(), why.log == null ? "" : " (" + why.log + ")");
        return true;
    }

    /** return_without_card off: Ad Astra's explosion takes the rocket and what is still aboard (as before 2.0.0's returns). */
    private static boolean lost(Rocket rocket, CargoLedger ledger, String id, Why why, MutableComponent partial) {
        String reason = why.log == null ? "no destination" : why.log;
        ledger.update(rocket, "lost", reason + "; returns are off (cargo.return_without_card)", true, partial != null
                ? partial.m_130946_(" ").m_7220_(CargoNotices.notice("lost_rest"))
                : CargoNotices.notice("lost", id, why.text == null ? Component.m_237113_(reason) : why.text));
        CargoTickets.release(rocket.m_9236_().m_7654_(), rocket.m_20148_());
        Logistics.LOG.info("Bons Space Program [logistics]: cargo rocket at {} {} {} explodes with its cargo: {} and return_without_card is off",
                (int) rocket.m_20185_(), (int) rocket.m_20186_(), (int) rocket.m_20189_(), reason);
        return false;
    }

    /**
     * 2.6.0 (space sweep 4 R2): return_without_card off and the server stopping (CargoLanders.finishBeforeStop): deliver()
     * closed the shipment as lost but no Ad Astra explosion follows outside the rocket's flight, so the rocket and what is
     * still aboard go as the explosion would take them. 2.5.x saved the rocket with its cargo: after the restart it hung at
     * the top of its flight, its load still there to take, beside any stacks it had already docked.
     */
    static void lostAtStop(Rocket rocket) {
        clear(rocket.inventory());
        CargoTickets.release(rocket.m_9236_().m_7654_(), rocket.m_20148_());
        Logistics.LOG.info("Bons Space Program [logistics]: server stopping: cargo rocket at {} {} {} is lost with its cargo (return_without_card is off)",
                (int) rocket.m_20185_(), (int) rocket.m_20186_(), (int) rocket.m_20189_());
        rocket.m_146870_();
    }

    /** Last resort, never expected: the stacks drop as items where the rocket is (they fall to the ground below it). */
    private static boolean dropInstead(Rocket rocket, CargoLedger ledger, ServerLevel from, Container load, String why, CargoCommit commit) {
        Logistics.LOG.warn("Bons Space Program [logistics]: cargo rocket at {} {} {} dropped its cargo ({})", (int) rocket.m_20185_(), (int) rocket.m_20186_(),
                (int) rocket.m_20189_(), why);
        Containers.m_19002_(from, rocket.m_20183_(), load);
        clear(rocket.inventory());
        ledger.update(rocket, "dropped", why + "; items dropped at last known position", true,
                CargoNotices.notice("dropped", CargoNotices.shortId(CargoLedger.id(rocket)), CargoNotices.place(from.m_46472_(), rocket.m_20183_()),
                        CargoNotices.why("lander")));
        CargoTickets.release(from.m_7654_(), rocket.m_20148_());
        rocket.m_146870_();
        commit.entity(rocket).write(from.m_7654_());   // 2.6.12 (LG1): the dropped items' chunk without the rocket, the ledger
        return true;
    }

    /** 2.6.12 (space sweep 6 LG5): rocket persistent data, the name of a player who rode this unmanned cargo rocket. */
    private static final String BOARDED = "BspBoardedBy";

    /**
     * 2.6.12 (space sweep 6 LG5), EntityMountEvent (Logistics): a player who gets into an unmanned cargo rocket while its
     * shipment is under way is noted on the rocket, and forgotten again when they get out before lift-off. Ad Astra lets
     * anyone ride a rocket during its countdown and then takes the cargo into that player's own lander at the top
     * (ModUtils.land: the player gets out first, then the rocket is discarded), which CargoLanders.removed used to record as
     * "destroyed, items dropped". Boarding itself is not refused here (whether it should be is the owner's call).
     */
    public static void boarding(Entity rider, Entity vehicle, boolean mounting) {
        if (!(vehicle instanceof Rocket rocket) || !(rider instanceof ServerPlayer player) || CargoLedger.id(rocket) == null
                || player.m_20194_() == null) {
            return;
        }
        CompoundTag data = rocket.getPersistentData();
        if (mounting) {
            if (CargoLedger.get(player.m_20194_()).canOperate(rocket)) {
                data.m_128359_(BOARDED, player.m_7755_().getString());
            }
        } else if (!rocket.hasLaunched()) {
            data.m_128473_(BOARDED);
        }
    }

    /** 2.6.12 (LG5): the player who rode this rocket away, or null. */
    static String boardedBy(Rocket rocket) {
        CompoundTag data = rocket.getPersistentData();
        return data.m_128425_(BOARDED, 8) ? data.m_128461_(BOARDED) : null;
    }

    /** The landing point over the highest motion-blocking block of the column, or null when the column is empty (the void). */
    private static Vec3 ground(ServerLevel level, double x, double z, int drop) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        level.m_6325_(bx >> 4, bz >> 4);
        int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, bx, bz);
        if (top <= level.m_141937_()) {
            return null;
        }
        return new Vec3(x, top + drop, z);
    }

    private static int occupied(Container c) {
        int n = 0;
        for (int i = 0; i < c.m_6643_(); i++) {
            if (!c.m_8020_(i).m_41619_()) {
                n++;
            }
        }
        return n;
    }

    private static void clear(Container c) {
        for (int i = 0; i < c.m_6643_(); i++) {
            c.m_6836_(i, ItemStack.f_41583_);
        }
    }

    private static boolean disabled(ResourceKey<Level> dimension) {
        String id = dimension.m_135782_().toString();
        for (String s : AdAstraConfig.disabledPlanets.split(",")) {
            if (s.trim().equals(id)) {
                return true;
            }
        }
        return false;
    }
}
