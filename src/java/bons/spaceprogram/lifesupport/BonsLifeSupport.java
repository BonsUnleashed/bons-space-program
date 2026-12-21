package bons.spaceprogram.lifesupport;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import org.apache.logging.log4j.Logger;

/**
 * The life support part of Bons Space Program (was Bons Space Life Support 1.1.0).
 * Ad Astra's life support (oxygen, temperature, suits with oxygen tanks, the Oxygen Loader, oxygen distributor bubbles)
 * in Cosmic Horizons' worlds, without giving those worlds Ad Astra planet records (its rocket menu stays Earth-only):
 * <ul>
 * <li>Ad Astra's oxygen and temperature lookups answer from this mod's atmosphere table for listed dimensions;</li>
 * <li>Cosmic Horizons' suits get Ad Astra-compatible oxygen tanks (filled by the Oxygen Loader) and count as Ad Astra
 * space suits (cold protection; the nickel suit also resists heat);</li>
 * <li>Ad Astra's suits give Cosmic Horizons' zero-gravity thrust in its space worlds;</li>
 * <li>an oxygen distributor's bubble on a Valkyrien Skies ship (built in ship coordinates) reaches the players on it.</li>
 * </ul>
 * 2.1.0: the respawn grace (Grace), Europa's liquid ocean (OceanWater, LIFE-05), the air report behind /spaceprogram air
 * (AirReport) and the suit HUD line (ClientHooks); per tick the entity-check context is reset (ShipSpace) and at server
 * stop the per-level caches are dropped (LIFE-04).
 * 2.6.4: the arrival shield (ArrivalShield): nothing hurts or targets a player who arrives in a world until their game is
 * back in play there.
 */
public final class BonsLifeSupport {
    public static final String MODID = bons.spaceprogram.BonsSpaceProgram.MOD_ID;
    public static final Logger LOG = bons.spaceprogram.BonsSpaceProgram.LOG;

    private BonsLifeSupport() {
    }

    public static void init(IEventBus mod) {
        mod.addListener(LifeConfig::onConfig);
        mod.addListener(BonsLifeSupport::loadComplete);
        MinecraftForge.EVENT_BUS.addGenericListener(ItemStack.class, SuitTanks::attach);
        MinecraftForge.EVENT_BUS.addListener(SuitTanks::playerTick);
        MinecraftForge.EVENT_BUS.addListener(BonsLifeSupport::serverTick);
        MinecraftForge.EVENT_BUS.addListener(BonsLifeSupport::stopped);
        MinecraftForge.EVENT_BUS.addListener(Grace::loggedIn);
        MinecraftForge.EVENT_BUS.addListener(Grace::respawn);
        MinecraftForge.EVENT_BUS.addListener(Grace::loggedOut);
        // 2.6.4: nothing hurts or targets an arriving player until their game is back in play (ArrivalShield)
        MinecraftForge.EVENT_BUS.addListener(ArrivalShield::loggedIn);
        MinecraftForge.EVENT_BUS.addListener(ArrivalShield::respawn);
        MinecraftForge.EVENT_BUS.addListener(ArrivalShield::changedDimension);
        MinecraftForge.EVENT_BUS.addListener(ArrivalShield::loggedOut);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ArrivalShield::attack);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ArrivalShield::hurt);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ArrivalShield::damage);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ArrivalShield::target);
        MinecraftForge.EVENT_BUS.addListener(ArrivalShield::tick);
        if (ModList.get().isLoaded("ad_astra")) {
            // 2.4.0 (JOURNEY): a jumping ship's cabin air goes with it (CabinAir, ArrivalMap)
            MinecraftForge.EVENT_BUS.addListener(CabinAir::travel);
        }
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientHooks::register);
    }

    /** After every mod's setup (as compat's fast paths): Ad Astra's event lists get the grace and the liquid oceans. */
    private static void loadComplete(FMLLoadCompleteEvent event) {
        if (!ModList.get().isLoaded("ad_astra")) {
            return;
        }
        event.enqueueWork(() -> {
            try {
                earth.terrarium.adastra.api.events.AdAstraEvents.OxygenTickEvent.register(Grace::tick);
                earth.terrarium.adastra.api.events.AdAstraEvents.TemperatureTickEvent.register(Grace::tick);
                earth.terrarium.adastra.api.events.AdAstraEvents.EnvironmentTickEvent.register(OceanWater::tick);
                LOG.info("Bons Space Program [life support]: respawn grace and liquid oceans registered with Ad Astra");
            } catch (LinkageError | RuntimeException e) {
                LOG.warn("Bons Space Program [life support]: Ad Astra's events not reachable ({}); respawn grace and liquid oceans are off",
                        e.toString());
            }
        });
    }

    private static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            ShipSpace.reset();
        } else if (ModList.get().isLoaded("ad_astra")) {
            CabinAir.tick(event.getServer());
            ArrivalMap.tick(event.getServer());
            SuitCheck.tick(event.getServer());   // 2.6.8 (space sweep 5 C1)
        }
    }

    private static void stopped(ServerStoppedEvent event) {
        Underground.clear();
        Grace.clear();
        ArrivalShield.clear();
        ShipSpace.reset();
        if (ModList.get().isLoaded("ad_astra")) {
            CabinAir.clear();
        }
    }
}
