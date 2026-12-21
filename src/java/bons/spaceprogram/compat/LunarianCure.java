package bons.spaceprogram.compat;

import earth.terrarium.adastra.common.registry.ModEntityTypes;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * L12 (spec 4.3): curing corrupted Lunarians, as vanilla cures zombie villagers. A golden apple fed to a corrupted Lunarian
 * under Weakness (they are undead: a splash potion of Weakness works) starts 3600-6000 ticks of curing (Strength, never
 * despawns, the zombie-villager cure sound); then it becomes an Ad Astra Lunarian with the vanilla cure gossip for its
 * healer (major positive 20 + minor positive 25 = the discount a cured villager gives) and 10 s of nausea. The countdown
 * lives in the entity's Forge data (bons_cure_ticks, bons_cure_by) and survives saving. Forge's LivingConversionEvent
 * Pre/Post fire as for vanilla conversions.
 */
public final class LunarianCure {
    static final String TICKS = "bons_cure_ticks";
    static final String BY = "bons_cure_by";
    /** Corrupted Lunarians curing in loaded chunks (server thread only), so the per-entity tick hook costs nothing otherwise. */
    private static final Set<LivingEntity> CURING = Collections.newSetFromMap(new WeakHashMap<>());

    private LunarianCure() {
    }

    static void interact(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (target.m_6095_() != ModEntityTypes.CORRUPTED_LUNARIAN.get() || !CompatConfig.lunarianCure()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!stack.m_150930_(Items.f_42436_) || !(target instanceof Mob mob)) {
            return;
        }
        // as vanilla's zombie villager: a golden apple held at one is never eaten (the client cannot see Weakness on it)
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        if (target.m_9236_().f_46443_) {
            return;
        }
        CompoundTag data = mob.getPersistentData();
        if (!mob.m_21023_(MobEffects.f_19613_) || data.m_128451_(TICKS) > 0) {
            return;
        }
        Player player = event.getEntity();
        if (!player.m_150110_().f_35937_) {
            stack.m_41774_(1);
        }
        int ticks = 3600 + mob.m_217043_().m_188503_(2401);
        data.m_128405_(TICKS, ticks);
        data.m_128362_(BY, player.m_20148_());
        mob.m_21195_(MobEffects.f_19613_);
        mob.m_7292_(new MobEffectInstance(MobEffects.f_19600_, ticks, mob.m_9236_().m_46791_() == Difficulty.HARD ? 1 : 0));
        mob.m_21530_();
        mob.m_9236_().m_6263_(null, mob.m_20185_(), mob.m_20188_(), mob.m_20189_(), SoundEvents.f_12644_, mob.m_5720_(),
                1.0F + mob.m_217043_().m_188501_(), mob.m_217043_().m_188501_() * 0.7F + 0.3F);
        CURING.add(mob);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** A corrupted Lunarian loaded with a cure in progress (AdAstraHooks.join, server side). */
    static void onJoin(LivingEntity living) {
        if (living.m_6095_() == ModEntityTypes.CORRUPTED_LUNARIAN.get() && living.getPersistentData().m_128451_(TICKS) > 0) {
            CURING.add(living);
        }
    }

    static void tick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living.m_9236_().f_46443_ || CURING.isEmpty() || !CURING.contains(living)) {
            return;
        }
        CompoundTag data = living.getPersistentData();
        int left = data.m_128451_(TICKS) - 1;
        if (left > 0) {
            data.m_128405_(TICKS, left);
            return;
        }
        if (living instanceof Mob mob && living.m_9236_() instanceof ServerLevel level
                && ForgeEventFactory.canLivingConvert(mob, ModEntityTypes.LUNARIAN.get(), timer -> data.m_128405_(TICKS, Math.max(1, timer)))) {
            CURING.remove(living);
            data.m_128473_(TICKS);
            finish(mob, level, data.m_128403_(BY) ? data.m_128342_(BY) : null);
        } else {
            data.m_128405_(TICKS, Math.max(1, data.m_128451_(TICKS)));
        }
    }

    @SuppressWarnings("deprecation")   // Mob.finalizeSpawn: Forge's own ZombieVillager.finishConversion calls it the same way
    private static void finish(Mob mob, ServerLevel level, UUID healer) {
        EntityType<? extends Mob> type = ModEntityTypes.LUNARIAN.get();
        boolean silent = mob.m_20067_();
        Mob lunarian = mob.m_21406_(type, false);
        if (lunarian == null) {
            return;
        }
        lunarian.m_6518_(level, level.m_6436_(lunarian.m_20183_()), MobSpawnType.CONVERSION, null, null);
        if (healer != null && lunarian instanceof Villager villager) {
            villager.m_35517_().m_26191_(healer, GossipType.MAJOR_POSITIVE, 20);
            villager.m_35517_().m_26191_(healer, GossipType.MINOR_POSITIVE, 25);
        }
        lunarian.m_7292_(new MobEffectInstance(MobEffects.f_19604_, 200, 0));
        if (!silent) {
            level.m_5898_(null, 1027, lunarian.m_20183_(), 0);
        }
        ForgeEventFactory.onLivingConvert(mob, lunarian);
    }
}
