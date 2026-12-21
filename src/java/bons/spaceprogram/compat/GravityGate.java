package bons.spaceprogram.compat;

import net.lointain.cosmos.network.CosmosModVariables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * 1.3.0 (perf review, an earlier pass, 2026-10-13): Cosmic Horizons' gravity procedures (LivingEntityProcedure,
 * TNTITEMMINECARTProcedure, AbstractArrowProcedure, BoatProcedure, ThrowableProjectileProcedure, FishingHookProcedure,
 * ThrownPotionProcedure, ThrownExperienceBottleProcedure) run after every tick of every such entity in EVERY dimension,
 * on both sides. Each builds the entity's dimension name, reads Cosmic Horizons' world data twice and does nothing
 * unless {@code ApplyGravityLogicProcedure} says the dimension has gravity and friction data (only its 17 dimensions do);
 * the arrow and TNT/item ones even save the whole entity to NBT first. This answers the same question (same data, same
 * dimension name, same two contains checks) from a cache keyed by the identity of the world-data object, of its two
 * tags and of the dimension key. Cosmic Horizons only ever REPLACES those tags (InitialiseregistryProcedure,
 * SetDefaultProcedure and its loader assign new ones) and its client sync replaces the whole object, so a changed
 * answer is always a new key. False = run the procedure as shipped.
 */
public final class GravityGate {
    private record Entry(Object vars, CompoundTag gravity, CompoundTag friction, ResourceKey<Level> dim, boolean applies) {
    }

    private static final int SIZE = 8;
    private static volatile Entry[] cache = new Entry[0];

    private GravityGate() {
    }

    /** 2.1.0 (COMPAT-03): Cosmic Horizons' world data was not readable once; every procedure then runs as shipped. */
    private static volatile boolean broken;

    /** True when Cosmic Horizons' gravity logic applies to this entity (the procedure must run as shipped). */
    public static boolean applies(LevelAccessor world, Entity entity) {
        if (entity == null) {
            return false;                                   // the procedures do nothing for a null entity
        }
        if (broken) {
            return true;
        }
        CosmosModVariables.WorldVariables vars;
        CompoundTag gravity;
        CompoundTag friction;
        try {
            vars = CosmosModVariables.WorldVariables.get(world);
            gravity = vars.gravity_data;
            friction = vars.friction_data;
        } catch (LinkageError | RuntimeException e) {
            broken = true;
            org.apache.logging.log4j.LogManager.getLogger("Bons Space Program").warn(
                    "Bons Space Program [compat]: Cosmic Horizons' world data is not readable ({}); its gravity code runs ungated", e.toString());
            return true;
        }
        if (gravity == null || friction == null) {
            return true;                                    // never seen; leave it to Cosmic Horizons
        }
        ResourceKey<Level> dim = entity.m_9236_().m_46472_();
        Entry[] c = cache;
        for (Entry e : c) {
            if (e.vars == vars && e.dim == dim && e.gravity == gravity && e.friction == friction) {
                return e.applies;
            }
        }
        String name = dim.m_135782_().toString();          // exactly the string the procedures build
        boolean applies = gravity.m_128441_(name) && friction.m_128441_(name);
        Entry[] next = new Entry[Math.min(c.length + 1, SIZE)];
        next[0] = new Entry(vars, gravity, friction, dim, applies);
        System.arraycopy(c, 0, next, 1, next.length - 1);
        cache = next;
        return applies;
    }
}
