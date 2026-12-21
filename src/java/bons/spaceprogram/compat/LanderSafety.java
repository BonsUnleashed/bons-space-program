package bons.spaceprogram.compat;

import earth.terrarium.adastra.common.entities.vehicles.Lander;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Ad Astra landers (sweep items F12 + P7). A lander that hits the ground faster than its crash threshold explodes and
 * Ad Astra deletes its 11 slots (the rocket item and the cargo). Here: the explosion leaves a chest with those stacks
 * in the crater, and landers brake by themselves near the ground (a suicide-burn: start braking when the height left
 * is under the stopping distance 50 v^2 + 8 blocks), the same rule on the client (which moves a ridden lander) and the
 * server. The server only explodes a lander when it really came down fast (|v| > 0.6 b/t), so a client/server mismatch
 * cannot blow up a lander the player's client slowed. Since 2.1.0 (COMPAT-08) lander_auto_brake lives in the server
 * config, which Forge sends to every client at login: both sides always use the server's value.
 */
public final class LanderSafety {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");

    private LanderSafety() {
    }

    /** Called where Ad Astra reads the space bar inside the lander's flight tick (both sides). */
    public static boolean autoBrake(Lander lander) {
        if (!CompatConfig.landerAutoBrake()) {
            return false;
        }
        double v = lander.m_20184_().f_82480_;
        if (v >= -0.1) {
            return false;
        }
        Level level = lander.m_9236_();
        double x = lander.m_20185_(), y = lander.m_20186_(), z = lander.m_20189_();
        double ground = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
        // a ship deck or an overhang the heightmap does not see (Valkyrien Skies routes Level.clip through its ships)
        double reach = Math.min(400, 50 * v * v + 16);
        BlockHitResult hit = level.m_45547_(new ClipContext(new Vec3(x, y, z), new Vec3(x, y - reach, z), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, lander));
        if (hit.m_6662_() != HitResult.Type.MISS) {
            ground = Math.max(ground < y ? ground : -1e9, hit.m_82450_().f_82480_);
        }
        double height = y - ground;
        return height >= 0 && height <= 50 * v * v + 8;
    }

    /** Server, from the lander's fall-damage hook: true = soft touchdown, no explosion. */
    public static boolean softTouchdown(Lander lander) {
        return CompatConfig.landerAutoBrake() && Math.abs(lander.m_20184_().f_82480_) <= 0.6;
    }

    /** Server, after Ad Astra's crash explosion and before the lander is discarded: put its stacks in a chest. */
    public static void keepCargo(Lander lander) {
        Level level = lander.m_9236_();
        if (level.m_5776_() || !CompatConfig.landerCrashKeepsCargo()) {
            return;
        }
        Container inv = lander.inventory();
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < inv.m_6643_(); i++) {
            ItemStack s = inv.m_8020_(i);
            if (!s.m_41619_()) {
                stacks.add(s.m_41777_());
                inv.m_6836_(i, ItemStack.f_41583_);
            }
        }
        if (stacks.isEmpty()) {
            return;
        }
        BlockPos pos = chestSpot(level, BlockPos.m_274561_(lander.m_20185_(), lander.m_20186_(), lander.m_20189_()));
        int kept = 0;
        if (pos != null && level.m_46597_(pos, Blocks.f_50087_.m_49966_())) {
            BlockEntity be = level.m_7702_(pos);
            if (be instanceof Container chest) {
                for (int i = 0; i < chest.m_6643_() && kept < stacks.size(); i++) {
                    chest.m_6836_(i, stacks.get(kept++));
                }
            }
        }
        for (int i = kept; i < stacks.size(); i++) {
            level.m_7967_(new ItemEntity(level, lander.m_20185_(), lander.m_20186_() + 1, lander.m_20189_(), stacks.get(i)));
        }
        String where = pos == null ? "(no room for a chest; dropped on the ground)" : pos.m_123341_() + " " + pos.m_123342_() + " " + pos.m_123343_();
        LOG.info("Bons Space Program [compat]: lander crashed in {} at {} {} {}; {} stacks kept in a chest at {}", level.m_46472_().m_135782_(),
                (int) lander.m_20185_(), (int) lander.m_20186_(), (int) lander.m_20189_(), stacks.size(), where);
        for (Entity p : lander.m_20197_()) {
            if (p instanceof ServerPlayer sp) {
                sp.m_213846_(Component.m_237113_("Your lander crashed. Its rocket and cargo are in a chest at " + where + "."));
            }
        }
    }

    /**
     * Lowest free, replaceable spot at or below the crash point, standing on something solid (the crater floor, or the
     * ground under a ship deck or sky platform the explosion blew away; one column, so one loaded chunk). Void all the
     * way down (star systems, the End): the crash point itself.
     */
    private static BlockPos chestSpot(Level level, BlockPos start) {
        BlockPos p = start;
        int minY = level.m_141937_();
        boolean ground = false;
        while (p.m_123342_() > minY) {
            BlockState below = level.m_8055_(p.m_7495_());
            if (!below.m_60795_() && below.m_60819_().m_76178_() && below.m_280555_()) {
                ground = true;
                break;
            }
            p = p.m_7495_();
        }
        if (!ground) {
            p = start;
        }
        for (int i = 0; i < 8; i++) {
            BlockState here = level.m_8055_(p);
            if (here.m_60795_() || here.m_247087_()) {
                return p;
            }
            p = p.m_7494_();
        }
        return null;
    }
}
