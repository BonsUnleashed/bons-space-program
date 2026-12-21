package bons.spaceprogram.compat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;

/**
 * Forge events of the Ad Astra fixes (1.1.0): star crawler pounce (L3), planet variants (L13), boss bars (S7) and the
 * fast paths' bookkeeping (T13); 1.4.0: Lunarian trades (S5, L12), launch-pad trader and curing (L12); 2.1.0: the acid
 * rain shelter of ship roofs (AcidShelter, HULL). Registered only when Ad Astra is installed (this class names Ad Astra
 * types).
 */
public final class AdAstraHooks {
    private AdAstraHooks() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(AdAstraHooks::loadComplete);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, NightPost::use);
        LunarianTrades.register(modBus);   // 1.4.0 S5 + L12 trades
        LaunchPadTrader.register(modBus);   // 1.4.0 L12: launch pads as a point of interest for the Lunarian trader
        MinecraftForge.EVENT_BUS.addListener(LunarianCure::interact);   // 1.4.0 L12 curing
        MinecraftForge.EVENT_BUS.addListener(LunarianCure::tick);
        // last, and only joins no other listener cancelled
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, AdAstraHooks::join);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::leave);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::death);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlanetVariants::onHurt);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::serverTick);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::loggedIn);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::loggedOut);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::respawn);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::changedDimension);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::started);
        MinecraftForge.EVENT_BUS.addListener(AdAstraHooks::stopped);
    }

    private static void loadComplete(FMLLoadCompleteEvent event) {
        event.enqueueWork(() -> guarded("fast paths", AdAstraFastPaths::registerTickListeners));
        // 1.4.0 T3/T4: after every mod's setup, so Giselle's own gravity listener (Ad Astra's planets) still comes first
        event.enqueueWork(() -> guarded("gravity bubbles",
                () -> earth.terrarium.adastra.api.events.AdAstraEvents.EntityGravityEvent.register(GravityBubbles::adAstraGravity)));
        // 2.1.0 HULL (COMPAT-01): ship roofs shelter from acid rain
        event.enqueueWork(() -> guarded("acid rain ship shelter", () -> {
            earth.terrarium.adastra.api.events.AdAstraEvents.AcidRainTickEvent.register(AcidShelter::tick);
            org.apache.logging.log4j.LogManager.getLogger("Bons Space Program")
                    .info("Bons Space Program [compat]: ship roofs shelter from Ad Astra's acid rain (acid_rain_ship_shelter)");
        }));
    }

    /** 2.1.0 (COMPAT-03): a changed Ad Astra API switches that part off with a WARN instead of stopping the game. */
    private static void guarded(String what, Runnable work) {
        try {
            work.run();
        } catch (LinkageError | RuntimeException e) {
            org.apache.logging.log4j.LogManager.getLogger("Bons Space Program")
                    .warn("Bons Space Program [compat]: Ad Astra {} not registered ({}); that part is off", what, e.toString());
        }
    }

    private static void join(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof LivingEntity living) {
            PlanetVariants.onJoin(living, level);
            LunarianCure.onJoin(living);
            if (living instanceof Mob mob) {
                StarCrawlerPounce.onJoin(mob);
                BossBars.onJoin(mob);
            }
        }
    }

    private static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().f_46443_) {
            BossBars.onGone(event.getEntity());
        }
    }

    private static void death(LivingDeathEvent event) {
        if (!event.getEntity().m_9236_().f_46443_) {
            BossBars.onGone(event.getEntity());
        }
    }

    private static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            BossBars.tick(event.getServer().m_129921_());
        }
    }

    private static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        AdAstraFastPaths.forget(event.getEntity().m_20148_());
    }

    private static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        AdAstraFastPaths.forget(event.getEntity().m_20148_());
        if (event.getEntity() instanceof ServerPlayer player) {
            BossBars.forget(player);
        }
    }

    private static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        AdAstraFastPaths.forget(event.getEntity().m_20148_());
    }

    private static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        AdAstraFastPaths.forget(event.getEntity().m_20148_());
        Entity entity = event.getEntity();
        if (entity instanceof ServerPlayer player) {
            BossBars.forget(player);
        }
    }

    private static void started(ServerStartedEvent event) {
        AdAstraFastPaths.checkListeners();
    }

    private static void stopped(ServerStoppedEvent event) {
        AdAstraFastPaths.clear();
        BossBars.clear();
        AcidShelter.clear();
    }
}
