package bons.spaceprogram.logistics.cargo;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.SpaceConfig;
import bons.spaceprogram.logistics.compat.VsBridge;
import earth.terrarium.adastra.common.container.VehicleContainer;
import earth.terrarium.adastra.common.entities.vehicles.Lander;
import earth.terrarium.adastra.common.entities.vehicles.Rocket;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

/**
 * Cargo landers (sweep P8), marked by CargoRockets with the persistent tag below. Unmanned, so the server moves them:
 * on the way down they hold a suicide-burn speed (never faster than sqrt(height / 50) blocks per tick, at least 0.12)
 * and their fall distance stays 0, so Ad Astra's crash never fires; on the ground they empty into the cargo pad they
 * were sent to (or one right below them), else into a chest placed where they stand. A lander that cannot be emptied
 * (pad full, no room for a chest) keeps its cargo and tries again every 10 ticks; it is only removed once empty. The
 * sender is told where the cargo ended (CargoLedger).
 *
 * <p>2.1.0: a lander does not have to reach the ground to deliver. In water or just above it (Ad Astra's flight code
 * lifts a lander that touches water, LOGISTICS-05), and whenever it has come no lower for STUCK_TICKS while airborne,
 * it is settled: unloaded as if it stood on the first solid block below it (its pad, if that is where it hangs). A
 * clean server stop settles every airborne cargo lander and sends every climbing cargo rocket (finishBeforeStop), so a
 * restart never leaves cargo in the sky; the kept chunk tickets (CargoTickets) still cover a hard stop.
 *
 * <p>A hovering lander is often held by Valkyrien Skies: it stops every entity near a ship whose shipyard chunks are not
 * loaded (EntityShipCollisionUtils.isCollidingWithUnloadedShips; the area is the ship's whole chunks, 16 blocks above and
 * below its blocks), and a ship's shipyard loads only around players, so with nobody near, a lander that appears beside a
 * parked ship never moves. The settle reach therefore covers the whole drop height (settleReach), and the delivery note
 * says when a ship held the lander.
 */
public final class CargoLanders {
    public static final String KEY = "bons_space_program:cargo";
    public static final String PAD = "Pad";
    /** 2.6.0: in the cargo tag, the rocket that handed this lander its load (its chunk ticket lasts until the lander is done). */
    public static final String ROCKET = "Rocket";
    /** Sinking speed in water, blocks per tick (Ad Astra's gravity adds its own 0.05 each tick). */
    private static final double SINK = 0.12;
    /** An airborne cargo lander that has come no 0.5 blocks lower in this many ticks is settled where it hangs. */
    static final int STUCK_TICKS = 100;
    /** How far below a settling lander the ground is looked for (blocks), at least; see settleReach. */
    static final int SETTLE_REACH = 64;
    private static final boolean VS = ModList.get().isLoaded("valkyrienskies");
    /** In the cargo tag: the lowest y the lander reached and the game time it got there (the stuck test). */
    private static final String LOW_Y = "LowY";
    private static final String LOW_AT = "LowAt";

    private CargoLanders() {
    }

    public static boolean isCargo(Lander lander) {
        return lander.getPersistentData().m_128425_(KEY, 10);
    }

    /** Server, end of the lander's tick. Returns the lander's new flight speed (Ad Astra's private field). */
    public static float tick(Lander lander, float speed) {
        if (!(lander.m_9236_() instanceof ServerLevel level)) {
            return speed;
        }
        CargoLedger ledger = CargoLedger.get(level.m_7654_());
        adopt(ledger, lander);
        if (!ledger.canOperate(lander)) return speed;
        if (lander.m_20096_()) {
            if (lander.f_19797_ % 10 == 0) {
                unload(level, lander);
            }
            return speed;
        }
        if (lander.f_19797_ % 100 == 0) {
            ledger.update(lander, lander.getPersistentData().m_128471_("BspReturning") ? "returning" : "in_flight", null, false);
        }
        boolean wet = lander.m_20069_() || overFluid(level, lander);
        boolean stuck = stuck(level, lander);
        if ((wet || stuck) && lander.f_19797_ % 10 == 0) {
            settle(level, lander, wet ? "on water" : VS && VsBridge.heldByUnloadedShip(lander) ? "held by an unloaded ship" : "hovering");
            if (lander.m_213877_()) {
                return speed;   // delivered and removed
            }
        }
        if (wet) {
            // Lander.flightTick sets the vertical speed to min(0.06, v + 0.15) in water: the lander would bob at the
            // surface. Sink it (it is settled above anyway; this only keeps a waiting lander going down).
            Vec3 d = lander.m_20184_();
            lander.m_20334_(d.f_82479_, -SINK, d.f_82481_);
            lander.f_19789_ = 0.0F;
            return (float) -SINK;
        }
        if (SpaceConfig.cargoSoftLanding()) {
            Vec3 d = lander.m_20184_();
            double floor = -Math.max(0.12, Math.sqrt(Math.max(0.0, height(lander) - 1.0) / 50.0));
            if (d.f_82480_ < floor) {
                lander.m_20334_(d.f_82479_, floor, d.f_82481_);
                speed = (float) floor;
            }
            lander.f_19789_ = 0.0F;
        }
        return speed;
    }

    /** Just above water or another fluid: the fluid is in the block of the lander's feet or right below it. */
    private static boolean overFluid(ServerLevel level, Lander lander) {
        BlockPos feet = lander.m_20183_();
        return !level.m_6425_(feet).m_76178_() || !level.m_6425_(feet.m_7495_()).m_76178_();
    }

    /** True once the lander has come no 0.5 blocks lower than its lowest point for STUCK_TICKS (the record lives in its tag). */
    private static boolean stuck(ServerLevel level, Lander lander) {
        CompoundTag tag = lander.getPersistentData().m_128469_(KEY);
        long now = level.m_46467_();
        double y = lander.m_20186_();
        if (!tag.m_128425_(LOW_Y, 99) || y < tag.m_128459_(LOW_Y) - 0.5) {
            tag.m_128347_(LOW_Y, y);
            tag.m_128356_(LOW_AT, now);
            return false;
        }
        return now - tag.m_128454_(LOW_AT) > STUCK_TICKS;
    }

    private static double height(Lander lander) {
        double x = lander.m_20185_(), y = lander.m_20186_(), z = lander.m_20189_();
        double ground = lander.m_9236_().m_6924_(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
        // a ship deck, a roof or a station spoke the heightmap does not see (Valkyrien Skies routes Level.clip through ships)
        BlockHitResult hit = lander.m_9236_().m_45547_(new ClipContext(new Vec3(x, y, z), new Vec3(x, y - 128, z), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, lander));
        if (hit.m_6662_() != HitResult.Type.MISS) {
            ground = ground <= y ? Math.max(ground, hit.m_82450_().f_82480_) : hit.m_82450_().f_82480_;
        }
        return Math.max(0.0, y - ground);
    }

    /**
     * Unloads an airborne cargo lander as if it stood on the first solid block below it (water, a hover, a server
     * stop): into its pad when that is the block below, else a chest on top of that block. Nothing within settleReach()
     * below (the void): the lander is left as it is. A full pad keeps the rest aboard, as on the ground.
     */
    public static void settle(ServerLevel level, Lander lander, String how) {
        BlockPos feet = landing(level, lander.m_20183_());
        if (feet != null) {
            unloadAt(level, lander, lander.m_20185_(), feet.m_123342_(), lander.m_20189_(), feet, how);
        }
    }

    /**
     * How far below a settling lander the ground is looked for: SETTLE_REACH, and never less than the drop height plus the
     * lander, so a lander held where it appeared (drop_height above its pad, 96 by default) still reaches the pad.
     */
    static int settleReach() {
        return Math.max(SETTLE_REACH, SpaceConfig.cargoDropHeight() + 8);
    }

    /** The cell on top of the first block with a collision shape at or below from, at most settleReach() down, or null. */
    static BlockPos landing(ServerLevel level, BlockPos from) {
        BlockPos.MutableBlockPos p = from.m_122032_();
        int bottom = Math.max(level.m_141937_(), from.m_123342_() - settleReach());
        for (int y = from.m_123342_(); y >= bottom; y--) {
            p.m_142448_(y);
            if (!level.m_8055_(p).m_60812_(level, p).m_83281_()) {
                return new BlockPos(from.m_123341_(), y + 1, from.m_123343_());
            }
        }
        return null;
    }

    /**
     * Server stop (Logistics, ServerStoppingEvent): every unmanned cargo rocket still climbing is sent now (CargoRockets
     * routes it as at the top of its flight) and every airborne cargo lander, those included, is settled. Returns how
     * many shipments were finished.
     */
    public static int finishBeforeStop(MinecraftServer server) {
        int finished = 0;
        List<Rocket> rockets = new ArrayList<>();
        for (ServerLevel level : server.m_129785_()) {
            for (Entity e : level.m_8583_()) {
                if (e instanceof Rocket r && r.hasLaunched() && r.m_20197_().isEmpty() && CargoLedger.id(r) != null) {
                    rockets.add(r);
                }
            }
        }
        CargoLedger ledger = CargoLedger.get(server);
        for (Rocket r : rockets) {
            if (r.m_213877_()) {
                continue;
            }
            if (CargoRockets.deliver(r)) {
                if (r.m_213877_()) {
                    finished++;
                }
            } else if (!r.m_213877_() && !ledger.canOperate(r)) {
                CargoRockets.lostAtStop(r);   // 2.6.0 (R2): lost with returns off: gone as the explosion would take it
                finished++;
            }
        }
        for (ServerLevel level : server.m_129785_()) {
            List<Lander> landers = new ArrayList<>();
            for (Entity e : level.m_8583_()) {
                if (e instanceof Lander l && isCargo(l) && !l.m_20096_() && !l.m_213877_()) {
                    landers.add(l);
                }
            }
            for (Lander l : landers) {
                settle(level, l, "server stopping");
                if (l.m_213877_()) {
                    finished++;
                }
            }
        }
        if (finished > 0) {
            Logistics.LOG.info("Bons Space Program [logistics]: server stopping: {} cargo shipment(s) in the sky finished before the save", finished);
        }
        return finished;
    }

    private static void unload(ServerLevel level, Lander lander) {
        unloadAt(level, lander, lander.m_20185_(), lander.m_20186_(), lander.m_20189_(), lander.m_20183_(), null);
    }

    /**
     * 2.6.12 (space sweep 6 LG4): begin() for every cargo lander the ledger does not know, not only for one without a
     * shipment id. A lander whose row is missing (the ledger file restored on its own, or a hard crash after the lander's
     * chunk was written at unload but before an autosave wrote the row) was never adopted, so canOperate() stayed false
     * and it never unloaded. begin() still refuses a pruned id (a closed shipment stays closed). The sender kept in the
     * lander's tag at the hand-off (2.6.12) becomes the new row's owner, so the notices reach them.
     */
    private static void adopt(CargoLedger ledger, Lander lander) {
        if (ledger.knows(CargoLedger.id(lander))) {
            return;
        }
        CompoundTag tag = lander.getPersistentData().m_128469_(KEY);
        CompoundTag card = null;
        if (tag.m_128403_(CargoLedger.OWNER)) {
            card = new CompoundTag();
            card.m_128362_(CargoLedger.OWNER, tag.m_128342_(CargoLedger.OWNER));
        }
        ledger.begin(lander, card);
    }

    /** Unloads the lander as if it stood at x y z (feet = that block): into the pad there, else a chest. how != null: settled. */
    private static void unloadAt(ServerLevel level, Lander lander, double x, double y, double z, BlockPos feet, String how) {
        CargoLedger ledger = CargoLedger.get(level.m_7654_());
        adopt(ledger, lander);
        if (!ledger.canOperate(lander)) return;
        CompoundTag tag = lander.getPersistentData().m_128469_(KEY);
        boolean returning = lander.getPersistentData().m_128471_("BspReturning");
        String id = CargoNotices.shortId(CargoLedger.id(lander));
        String settled = how == null ? "" : " (settled " + how + ")";
        VehicleContainer hold = lander.inventory();
        CargoPadBlockEntity pad = findPad(level, x, y, z, feet, tag);
        // 2.6.12 (space sweep 6 LG1): what this unload changed is written at once (CargoCommit)
        CargoCommit commit = new CargoCommit();
        int before = items(hold);
        boolean empty;
        String where;
        Component at;
        if (pad != null) {
            empty = pad.receive(hold);
            BlockPos p = pad.m_58899_();
            commit.block(level, p);
            if (items(hold) != before) {
                bons.spaceprogram.sound.PadSounds.in(level, p);   // 2.12.0 (N1)
            }
            where = "cargo pad " + p.m_123341_() + " " + p.m_123342_() + " " + p.m_123343_();
            at = CargoNotices.pad(level.m_46472_(), p, pad.padName());
        } else {
            BlockPos chest = chestSpot(level, feet);
            if (chest == null) {
                ledger.update(lander, "blocked", "no safe room for recovery chest; cargo remains aboard" + settled, false,
                        CargoNotices.notice("blocked", id, CargoNotices.place(level.m_46472_(), feet), CargoNotices.why("no_room")));
                return; // no room yet: keep the cargo aboard, try again
            }
            Boolean filled = fillChest(level, chest, hold);
            if (filled == null) {
                return;
            }
            empty = filled;
            commit.block(level, chest);
            where = "chest " + chest.m_123341_() + " " + chest.m_123342_() + " " + chest.m_123343_();
            at = CargoNotices.chest(level.m_46472_(), chest);
        }
        if (empty) {
            ledger.update(lander, returning ? "recovered" : "delivered", where + settled, true,
                    CargoNotices.notice(returning ? "recovered" : "delivered", id, at));
            Logistics.LOG.info("Bons Space Program [logistics]: cargo lander landed in {} at {} {} {}{}; cargo now in {}", level.m_46472_().m_135782_(),
                    (int) lander.m_20185_(), (int) lander.m_20186_(), (int) lander.m_20189_(), settled, where);
            lander.m_146870_();
            // 2.6.12 (LG1): the pad or chest, the lander's chunk without it, the rocket's launch chunk (its ticket still
            // holds it) and the ledger on disk now, then the tickets end
            commit.entity(lander);
            if (tag.m_128403_(ROCKET)) {
                CargoTickets.note(commit, level.m_7654_(), tag.m_128342_(ROCKET));
            }
            done(level.m_7654_(), lander, true, commit.write(level.m_7654_()));
        } else {
            ledger.update(lander, "blocked", "destination storage full; remaining cargo aboard" + settled, false,
                    CargoNotices.notice("blocked", id, at, CargoNotices.why("pad_full")));
            if (items(hold) != before) {
                commit.entity(lander).write(level.m_7654_());   // 2.6.12 (LG1): the stacks that did go in, and what is left aboard
            }
        }
    }

    /** 2.6.12: items aboard, counted (LG1: did an unload move anything). */
    private static int items(Container c) {
        int n = 0;
        for (int i = 0; i < c.m_6643_(); i++) {
            n += c.m_8020_(i).m_41613_();
        }
        return n;
    }

    /**
     * The lander's shipment is over: its chunk ticket and (2.6.0) that of the rocket that handed it the load end. 2.6.8
     * (space sweep 5 review W3): after a DELIVERY they ended at their level's next save, assuming the chunks were written
     * by then. 2.6.12 (space sweep 6 LG1): a delivery is now written at once (CargoCommit), so its tickets end at once;
     * only when a save hook was missing (written false) do they still wait for the next save.
     */
    private static void done(MinecraftServer server, Lander lander, boolean delivered, boolean written) {
        CompoundTag tag = lander.getPersistentData().m_128469_(KEY);
        java.util.UUID rocket = tag.m_128403_(ROCKET) ? tag.m_128342_(ROCKET) : null;
        if (delivered && !written) {
            CargoTickets.releaseAfterSave(server, lander.m_20148_());
            if (rocket != null) {
                CargoTickets.releaseAfterSave(server, rocket);
            }
            return;
        }
        CargoTickets.release(server, lander.m_20148_());
        if (rocket != null) {
            CargoTickets.release(server, rocket);
        }
    }

    /**
     * 2.6.0 (space sweep 4 R2), EntityLeaveLevelEvent: a cargo rocket or lander that was destroyed (broken, killed,
     * discarded), not unloaded or moved to another world, closes its shipment if it was still the carrier
     * (CargoLedger.destroyed) and then gives up its chunk tickets. Our own discards (a rocket after its hand-off, whose
     * ticket must stay: CargoRockets.fly; a lander after its delivery) change nothing here.
     */
    public static void removed(Entity entity) {
        Entity.RemovalReason reason = entity.m_146911_();
        if (reason == null || !reason.m_146965_() || !(entity.m_9236_() instanceof ServerLevel level)) {
            return;
        }
        if (entity instanceof Rocket rocket) {
            // 2.6.12 (space sweep 6 LG5): a rocket a player rode away (CargoRockets.boarding; Ad Astra discards it after
            // lift-off when it moves the load into that player's lander) is "boarded by", not destroyed. A rocket broken
            // or killed is still destroyed, rider or not.
            String by = reason == Entity.RemovalReason.DISCARDED && rocket.hasLaunched() ? CargoRockets.boardedBy(rocket) : null;
            CargoLedger ledger = CargoLedger.get(level.m_7654_());
            if (CargoLedger.id(rocket) != null && (by != null ? ledger.boarded(rocket, by) : ledger.destroyed(rocket, "rocket", reason))) {
                CargoTickets.release(level.m_7654_(), rocket.m_20148_());
            }
        } else if (entity instanceof Lander lander && isCargo(lander)) {
            if (CargoLedger.get(level.m_7654_()).destroyed(lander, "lander", reason)) {
                done(level.m_7654_(), lander, false, true);
            }
        }
    }

    /** The pad the lander was sent to if it stands (at x y z) on it, else any cargo pad in the 3x3 just below feet. */
    private static CargoPadBlockEntity findPad(ServerLevel level, double x, double y, double z, BlockPos feet, CompoundTag tag) {
        if (tag.m_128425_(PAD, 4)) {
            BlockPos target = BlockPos.m_122022_(tag.m_128454_(PAD));
            if (Math.abs(x - (target.m_123341_() + 0.5)) <= 1.6 && Math.abs(z - (target.m_123343_() + 0.5)) <= 1.6
                    && y - (target.m_123342_() + 1) > -0.6 && y - (target.m_123342_() + 1) < 2.5) {
                CargoPadBlockEntity pad = CargoPadBlockEntity.at(level, target);
                if (pad != null) {
                    return pad;
                }
            }
        }
        for (int dy = 1; dy <= 2; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    CargoPadBlockEntity pad = CargoPadBlockEntity.at(level, feet.m_7918_(dx, -dy, dz));
                    if (pad != null) {
                        return pad;
                    }
                }
            }
        }
        return null;
    }

    /** Where the lander stands if that block is free, else above it, else beside it (feet level, then one up). */
    static BlockPos chestSpot(ServerLevel level, BlockPos feet) {
        BlockPos[] tries = {feet, feet.m_7494_(), feet.m_122012_(), feet.m_122019_(), feet.m_122024_(), feet.m_122029_(),
                feet.m_7494_().m_122012_(), feet.m_7494_().m_122019_(), feet.m_7494_().m_122024_(), feet.m_7494_().m_122029_()};
        for (BlockPos p : tries) {
            if (level.m_151570_(p)) {
                continue;
            }
            BlockState s = level.m_8055_(p);
            if (s.m_60795_() || s.m_247087_()) {
                return p;
            }
        }
        return null;
    }

    /** Sets a chest at pos and moves every stack of from into it: true = from is empty, false = the chest is full, null = no chest. */
    static Boolean fillChest(ServerLevel level, BlockPos pos, Container from) {
        level.m_7731_(pos, Blocks.f_50087_.m_49966_(), 3);
        BlockEntity be = level.m_7702_(pos);
        if (!(be instanceof Container box)) {
            return null;
        }
        boolean empty = true;
        int slot = 0;
        for (int i = 0; i < from.m_6643_(); i++) {
            ItemStack s = from.m_8020_(i);
            if (s.m_41619_()) {
                continue;
            }
            while (slot < box.m_6643_() && !box.m_8020_(slot).m_41619_()) {
                slot++;
            }
            if (slot >= box.m_6643_()) {
                empty = false;
                break;
            }
            box.m_6836_(slot, s);
            from.m_6836_(i, ItemStack.f_41583_);
        }
        box.m_6596_();
        return empty;
    }
}
