package bons.spaceprogram.ships.block;

import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.ship.ForceSource;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Starlance's gravity inducer, as it behaved: every server tick, while it is on a ship, every entity in the ship's world
 * box that has physics (flying players excluded) is pushed toward world-down by min(D^2 / d^2 x 0.01, max) blocks/tick^2,
 * d = distance to the first block below within D = gravity_gen_distance (a miss counts as D), max = gravity_gen_max_force.
 * A server-side push does not move players (their movement is client-side), only mobs, items and other entities; 2.14.0 leaves
 * players out.
 *
 * <p>Item frames, paintings and leash knots (HangingEntity) are left alone (SHIPS-07): HangingEntity.push kills and drops
 * the entity on any non-zero push, and Valkyrien Skies returns the ship's own hanging entities for a world-box query, so
 * one inducer used to pop every frame and painting on its ship.
 */
public class GravityInducerBlockEntity extends ShipBlockEntity {
    /**
     * 2.6.12 (space sweep 6 B6): what a ship's inducers pull this tick, worked out by the first of them to tick and used by
     * the others. Every inducer still gives its pull (two inducers pull twice, as before: the pull depends only on the
     * entity, never on which inducer gives it), but each inducer also searched the ship's whole box for entities and cast
     * a ray under every one of them. Ids and numbers only, so nothing here keeps an entity or a level alive; server thread
     * only (block entity ticks).
     */
    private static final Map<Long, Pass> PASSES = new HashMap<>();
    private static long passesAt = Long.MIN_VALUE;

    private record Pass(ResourceKey<Level> dim, int[] ids, double[] pulls) {
    }

    public GravityInducerBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.GRAVITY_INDUCER_BE.get(), pos, state);
    }

    @Override
    protected ForceSource source() {
        return null;
    }

    void serverTick(ServerLevel level) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, f_58858_);
        if (ship == null) {
            return;
        }
        Pass pass = pass(level, ship);
        int[] ids = pass.ids();
        double[] pulls = pass.pulls();
        for (int i = 0; i < ids.length; i++) {
            Entity e = level.m_6815_(ids[i]);
            // 2.14.0 (bug sweep T3): not whom the deck of a ship under way holds already
            if (e != null && !e.m_213877_() && !(e instanceof net.minecraft.world.entity.LivingEntity l && bons.spaceprogram.ships.item.DeckHold.has(l))) {
                e.m_5997_(0.0, -pulls[i], 0.0);
            }
        }
    }

    /** This tick's entities of the ship and the pull of each (B6: once per ship and tick). */
    private static Pass pass(ServerLevel level, LoadedServerShip ship) {
        long now = level.m_46467_();
        if (now != passesAt) {
            PASSES.clear();
            passesAt = now;
        }
        Pass p = PASSES.get(ship.getId());
        if (p != null && p.dim().equals(level.m_46472_())) {
            return p;
        }
        AABBdc b = ship.getWorldAABB();
        double d = ShipsConfig.get(ShipsConfig.GRAVITY_GEN_DISTANCE);
        double max = ShipsConfig.get(ShipsConfig.GRAVITY_GEN_MAX_FORCE);
        List<Entity> found = level.m_45933_(null, new AABB(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()));
        int[] ids = new int[found.size()];
        double[] pulls = new double[found.size()];
        int n = 0;
        for (Entity e : found) {
            // 2.14.0 (bug sweep O1-2): nor what nothing pushes (piston reaction IGNORE): Create's super glue takes any push as its end,
            // and one inducer removed all glue of its ship in its first tick
            if (e.f_19794_ || e.m_5833_() || e instanceof HangingEntity || e.m_7752_() == net.minecraft.world.level.material.PushReaction.IGNORE
                    || e instanceof ServerPlayer) {
                continue;
            }
            // 2.14.0 (bug sweep T27): nor whom the game does not tick. A ship runs up to 196 blocks from the nearest player, bodies only within the
            // simulation distance; every pull was kept meanwhile, 96 blocks a tick after a minute, and let go in the tick somebody came nearer.
            // Players: nothing moves them here either, and the pulls of a long flight aboard went to their game with the next blow they took.
            if (!level.m_143340_(e.m_20183_())) {
                continue;
            }
            bons.spaceprogram.ships.item.DeckHold.lands(e);   // 2.14.0 (bug sweep T7): or the pull adds up on a tilted ship
            Vec3 start = e.m_20182_();
            Vec3 end = start.m_82520_(0.0, -d, 0.0);
            HitResult hit = level.m_45547_(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            double d2 = start.m_82557_(hit.m_82450_());
            ids[n] = e.m_19879_();
            pulls[n] = d2 <= 0.0 ? max : Math.min(d * d / d2 * 0.01, max);
            n++;
        }
        p = new Pass(level.m_46472_(), Arrays.copyOf(ids, n), Arrays.copyOf(pulls, n));
        PASSES.put(ship.getId(), p);
        return p;
    }
}
